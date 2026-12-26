/* gps.c - WinCE 串口 GPS(NMEA0183)读取、解析、统计与模拟数据源 */
#include <windows.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include <math.h>
#include "gpsspeed.h"

GpsState g_gps;
TripStats g_stats;

#define STATS_MAGIC 0x54524950u

static CRITICAL_SECTION s_lock;
static int s_lock_init = 0;
static HANDLE s_thread = NULL;
static volatile int s_stop = 0;
static volatile int s_port_open = 0;

static char s_line[256];
static int s_line_len = 0;

/* NMEA 原始日志：仅在收到完整 NMEA 语句时追加，1KB 缓冲 + 每秒落盘 + 1MB 自动轮换 */
#define NMEA_LOG_MAX (1024u * 1024u)
static HANDLE s_nmeaFile = INVALID_HANDLE_VALUE;
static char s_nmeaBuf[1024];
static int s_nmeaBufLen = 0;
static int s_nmeaLogOn = 0;
static DWORD s_nmeaFlushTick = 0;
static DWORD s_nmeaRotateTick = 0;

/* 统计相关 */
static DWORD s_last_stat_tick = 0;
static int s_stat_valid = 0;
static int s_ema_valid = 0;
static double s_speed_ema = 0.0;
static DWORD s_last_speed_tick = 0;
static DWORD s_last_rmc_speed_tick = 0;
static DWORD s_last_stats_save_tick = 0;
static int s_gap_active = 0;
static DWORD s_gap_tick = 0;
static DWORD s_over_pending_tick = 0;
static DWORD s_parked_tick = 0;

/* F6：最近 5 次行程历史（独立 history.dat，不改变 stats.dat v3 结构） */
#define HIST_MAGIC 0x54534948u
#define HIST_VER 1u
#define HIST_LEN 176
static HistTrip s_hist[HIST_MAX];
static int s_histN = 0;

/* 落盘间隔：行驶用配置值（默认 5 秒），静止放宽 3 倍（默认 15 秒）；数据无变化时实际不写 */
static DWORD StatsFlushInterval(int moving)
{
    int ms = g_cfg.stats_flush_ms;
    if (ms < 1000) ms = 5000;
    if (ms > 60000) ms = 60000;
    return (DWORD)(moving ? ms : ms * 3);
}

/* 时间小数秒锚点：用 GPS 小数秒 + GetTickCount 毫秒差显示，避免整秒取整延迟（存于 GpsState.utc_epoch_f） */

/* 自动波特率回退：配置波特率优先，3.2 秒无有效 NMEA 自动尝试下一档 */
static volatile DWORD s_valid_nmea_total = 0;
static const DWORD s_stdBauds[5] = { 9600, 4800, 19200, 38400, 115200 };
static DWORD s_baudList[5];
static int s_baudCount = 0;
static int s_baudIdx = 0;

static void Lock(void)   { if (s_lock_init) EnterCriticalSection(&s_lock); }
static void Unlock(void) { if (s_lock_init) LeaveCriticalSection(&s_lock); }

/* ---------- 小工具：定点格式化（不依赖 CRT 浮点 printf） ---------- */
static void fmt_fixed(char *out, double v, int dec)
{
    char tmp[48];
    int neg = 0, i, len;
    long scale = 1, n, ip, fp;
    for (i = 0; i < dec; i++) scale *= 10;
    if (v < 0) { neg = 1; v = -v; }
    n = (long)(v * (double)scale + 0.5);
    ip = n / scale;
    fp = n % scale;
    if (dec > 0)
        sprintf(tmp, "%s%ld.%0*ld", neg ? "-" : "", ip, dec, fp);
    else
        sprintf(tmp, "%s%ld", neg ? "-" : "", ip);
    len = (int)strlen(tmp);
    if (len > 47) len = 47;
    memcpy(out, tmp, len);
    out[len] = 0;
}

/* 十进制度 -> NMEA ddmm.mmmm / dddmm.mmmm */
static void fmt_nmea_coord(char *out, double v, int degDigits)
{
    int d;
    double m;
    char mm[24];
    if (v < 0) v = -v;
    d = (int)v;
    m = (v - (double)d) * 60.0;
    fmt_fixed(mm, m, 4);
    if (m < 10.0) {
        if (degDigits == 2) sprintf(out, "%02d0%s", d, mm);
        else sprintf(out, "%03d0%s", d, mm);
    } else {
        if (degDigits == 2) sprintf(out, "%02d%s", d, mm);
        else sprintf(out, "%03d%s", d, mm);
    }
}

/* ---------- 统计持久化（v3：本次行程 + 累计 + 上次行程，双备份 + 校验 + 序号） ---------- */
#define STATS_VERSION 3u
typedef struct {
    unsigned int magic;
    unsigned int version;
    float max_speed;
    double trip_m;
    double moving_s;
    unsigned int reserved[4];
} TripStatsLegacy;

static unsigned int HistFnv(const unsigned char *p, int n)
{
    unsigned int h = 2166136261u;
    int i;
    for (i = 0; i < n; i++) { h ^= p[i]; h *= 16777619u; }
    return h;
}

static void HistLoad(void)
{
    WCHAR path[MAX_PATH];
    HANDLE h;
    DWORD n = 0;
    unsigned char buf[HIST_LEN];
    int i, cnt = 0;
    s_histN = 0;
    App_MakePath(path, MAX_PATH, L"history.dat");
    h = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ, NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h != INVALID_HANDLE_VALUE) {
        if (ReadFile(h, buf, HIST_LEN, &n, NULL) && n == HIST_LEN) {
            unsigned int magic = 0, ver = 0, sum = 0;
            memcpy(&magic, buf, 4); memcpy(&ver, buf + 4, 4); memcpy(&cnt, buf + 8, 4); memcpy(&sum, buf + 172, 4);
            if (magic == HIST_MAGIC && ver == HIST_VER && cnt >= 0 && cnt <= HIST_MAX && sum == HistFnv(buf, 172)) {
                for (i = 0; i < cnt; i++) {
                    HistTrip t;
                    int off = 12 + i * 32;
                    memcpy(&t.max_speed, buf + off, 8); memcpy(&t.trip_m, buf + off + 8, 8);
                    memcpy(&t.moving_s, buf + off + 16, 8); memcpy(&t.epoch, buf + off + 24, 8);
                    if (!(t.max_speed >= 0.0 && t.max_speed <= 400.0) || !(t.trip_m >= 0.0 && t.trip_m <= 1e12) ||
                        !(t.moving_s >= 0.0 && t.moving_s <= 1e12) || !(t.epoch >= 0.0 && t.epoch <= 4e9)) break;
                    s_hist[s_histN++] = t;
                }
                cnt = s_histN;
            }
        }
        CloseHandle(h);
    }
    /* 升级兼容：已有上次行程但没有 history.dat 时补一条 */
    if (s_histN == 0 && (g_stats.last_trip_m > 0.5 || g_stats.last_trip_moving_s > 0.5 || g_stats.last_trip_max_speed > 0.5f)) {
        s_hist[0].max_speed = (double)g_stats.last_trip_max_speed;
        s_hist[0].trip_m = g_stats.last_trip_m;
        s_hist[0].moving_s = g_stats.last_trip_moving_s;
        s_hist[0].epoch = (double)g_stats.last_trip_epoch;
        s_histN = 1;
    }
}

static void HistSave(void)
{
    WCHAR path[MAX_PATH];
    unsigned char buf[HIST_LEN];
    unsigned int magic = HIST_MAGIC, ver = HIST_VER, sum;
    HANDLE h;
    DWORD wr = 0;
    int i;
    memset(buf, 0, sizeof(buf));
    memcpy(buf, &magic, 4); memcpy(buf + 4, &ver, 4); memcpy(buf + 8, &s_histN, 4);
    for (i = 0; i < s_histN && i < HIST_MAX; i++) {
        int off = 12 + i * 32;
        memcpy(buf + off, &s_hist[i].max_speed, 8); memcpy(buf + off + 8, &s_hist[i].trip_m, 8);
        memcpy(buf + off + 16, &s_hist[i].moving_s, 8); memcpy(buf + off + 24, &s_hist[i].epoch, 8);
    }
    sum = HistFnv(buf, 172); memcpy(buf + 172, &sum, 4);
    App_MakePath(path, MAX_PATH, L"history.dat");
    h = CreateFileW(path, GENERIC_WRITE, 0, NULL, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h != INVALID_HANDLE_VALUE) {
        WriteFile(h, buf, HIST_LEN, &wr, NULL);
        FlushFileBuffers(h);
        CloseHandle(h);
    }
}

static void HistPush(double maxSpeed, double tripM, double movingS, double epoch)
{
    int i;
    for (i = HIST_MAX - 1; i > 0; i--) s_hist[i] = s_hist[i - 1];
    s_hist[0].max_speed = maxSpeed; s_hist[0].trip_m = tripM; s_hist[0].moving_s = movingS; s_hist[0].epoch = epoch;
    if (s_histN < HIST_MAX) s_histN++;
    HistSave();
}

static void ResetRuntimeLocked(void)
{
    s_over_pending_tick = 0;
    s_parked_tick = 0;
    g_gps.over_speed = 0;
    s_ema_valid = 0;
    s_last_speed_tick = 0;
    s_last_rmc_speed_tick = 0;
    s_last_stat_tick = 0;
    s_stat_valid = 0;
    s_gap_active = 0;
    g_gps.speed_disp = 0.0;
    g_gps.speed_kmh = 0.0;
}

static void ResetTripFieldsLocked(TripStats *t)
{
    t->max_speed = 0.0f;
    t->trip_m = 0.0;
    t->moving_s = 0.0;
    t->gps_gap_s = 0.0;
    t->trip_wall_s = 0.0;
    t->gap_count = 0;
}

static void ArchiveTripLocked(TripStats *t)
{
    int meaningful = (t->trip_m > 5.0 || t->moving_s > 2.0 || t->max_speed > 1.0f);
    if (meaningful) {
        t->last_trip_m = t->trip_m;
        t->last_trip_moving_s = t->moving_s;
        t->last_trip_max_speed = t->max_speed;
        t->last_trip_gap_s = t->gps_gap_s;
        t->last_trip_wall_s = t->trip_wall_s;
        t->last_trip_epoch = g_gps.has_time ? (unsigned int)g_gps.utc_epoch : 0u;
        t->trip_count++;
        HistPush((double)t->max_speed, t->trip_m, t->moving_s, (double)t->last_trip_epoch);
    }
    ResetTripFieldsLocked(t);
}

static void ResetAllFieldsLocked(TripStats *t)
{
    memset(t, 0, sizeof(*t));
    t->magic = STATS_MAGIC;
    t->version = STATS_VERSION;
    s_histN = 0;
    ResetRuntimeLocked();
}

void Gps_ResetStats(void)
{
    Lock();
    ResetAllFieldsLocked(&g_stats);
    HistSave();
    Unlock();
    Gps_SaveStats();
}

void Gps_ResetTrip(void)
{
    Lock();
    ResetTripFieldsLocked(&g_stats);
    ResetRuntimeLocked();
    Unlock();
    Gps_SaveStats();
}

void Gps_ResetTotal(void)
{
    Lock();
    g_stats.total_m = 0.0;
    g_stats.total_moving_s = 0.0;
    g_stats.trip_count = 0;
    g_stats.last_trip_m = 0.0;
    g_stats.last_trip_moving_s = 0.0;
    g_stats.last_trip_max_speed = 0.0f;
    g_stats.last_trip_gap_s = 0.0;
    g_stats.last_trip_wall_s = 0.0;
    g_stats.last_trip_epoch = 0;
    s_histN = 0;
    HistSave();
    Unlock();
    Gps_SaveStats();
}

void Gps_ArchiveTrip(void)
{
    Lock();
    ArchiveTripLocked(&g_stats);
    ResetRuntimeLocked();
    Unlock();
    Gps_SaveStats();
}

static void GetStatsPath(WCHAR *out, int outChars)
{
    App_MakePath(out, outChars, L"stats.dat");
}

/* v3 校验：跳过 checksum 字段本身；reserved 写入前清零 */
static unsigned int StatsChecksum(const TripStats *s)
{
    const unsigned char *p = (const unsigned char *)s;
    size_t i, skip0 = (size_t)((const unsigned char *)&s->checksum - p);
    size_t skip1 = skip0 + sizeof(s->checksum);
    unsigned int h = 2166136261u;
    for (i = 0; i < sizeof(TripStats); i++) {
        if (i >= skip0 && i < skip1) continue;
        h ^= (unsigned int)p[i];
        h *= 16777619u;
    }
    return h ? h : 1u;
}

static unsigned int StatsChecksumLegacy(const TripStatsLegacy *s)
{
    const unsigned char *p = (const unsigned char *)s;
    size_t i, skip0 = (size_t)((const unsigned char *)&s->reserved[0] - p);
    size_t skip1 = skip0 + sizeof(s->reserved[0]);
    unsigned int h = 2166136261u;
    for (i = 0; i < sizeof(TripStatsLegacy); i++) {
        if (i >= skip0 && i < skip1) continue;
        h ^= (unsigned int)p[i];
        h *= 16777619u;
    }
    return h ? h : 1u;
}

static int StatsValidV3(const TripStats *t)
{
    if (t->magic != STATS_MAGIC || t->version != STATS_VERSION) return 0;
    if (t->checksum != StatsChecksum(t)) return 0;
    if (!(t->max_speed >= 0.0f && t->max_speed <= 1.0e6f)) return 0;
    if (!(t->last_trip_max_speed >= 0.0f && t->last_trip_max_speed <= 1.0e6f)) return 0;
    if (!(t->trip_m >= 0.0 && t->trip_m <= 1.0e12)) return 0;
    if (!(t->moving_s >= 0.0 && t->moving_s <= 1.0e12)) return 0;
    if (!(t->total_m >= 0.0 && t->total_m <= 1.0e15)) return 0;
    if (!(t->total_moving_s >= 0.0 && t->total_moving_s <= 1.0e15)) return 0;
    if (!(t->gps_gap_s >= 0.0 && t->gps_gap_s <= 1.0e12)) return 0;
    if (!(t->trip_wall_s >= 0.0 && t->trip_wall_s <= 1.0e12)) return 0;
    if (!(t->last_trip_m >= 0.0 && t->last_trip_m <= 1.0e12)) return 0;
    if (!(t->last_trip_moving_s >= 0.0 && t->last_trip_moving_s <= 1.0e12)) return 0;
    if (!(t->last_trip_wall_s >= 0.0 && t->last_trip_wall_s <= 1.0e12)) return 0;
    if (!(t->last_trip_gap_s >= 0.0 && t->last_trip_gap_s <= 1.0e12)) return 0;
    return 1;
}

static int TryLoadStatsFile(const WCHAR *path, TripStats *out, int *legacy)
{
    HANDLE h;
    DWORD n = 0;
    unsigned char buf[sizeof(TripStats)];
    TripStats t;
    TripStatsLegacy old;
    *legacy = 0;
    h = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ, NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE) return 0;
    memset(buf, 0, sizeof(buf));
    if (!ReadFile(h, buf, sizeof(buf), &n, NULL)) { CloseHandle(h); return 0; }
    CloseHandle(h);
    if (n == sizeof(TripStats)) {
        memcpy(&t, buf, sizeof(t));
        if (!StatsValidV3(&t)) return 0;
        *out = t;
        return 1;
    }
    if (n == sizeof(TripStatsLegacy)) {
        memcpy(&old, buf, sizeof(old));
        if (old.magic != STATS_MAGIC) return 0;
        if (old.version == 2) { if (old.reserved[0] != StatsChecksumLegacy(&old)) return 0; }
        else if (old.version != 1) return 0;
        if (!(old.max_speed >= 0.0f && old.max_speed <= 1.0e6f)) return 0;
        if (!(old.trip_m >= 0.0 && old.trip_m <= 1.0e12)) return 0;
        if (!(old.moving_s >= 0.0 && old.moving_s <= 1.0e12)) return 0;
        memset(&t, 0, sizeof(t));
        t.magic = STATS_MAGIC; t.version = STATS_VERSION;
        t.max_speed = old.max_speed; t.trip_m = old.trip_m; t.moving_s = old.moving_s;
        t.total_m = old.trip_m; t.total_moving_s = old.moving_s;
        t.seq = 0; t.last_save_tick = 0;
        *out = t; *legacy = 1;
        return 1;
    }
    return 0;
}

/* 双槽交替：0 = stats.dat，1 = stats.bak；只在另一槽原地覆写，避免删除+改名的多次目录项改动 */
static int s_stats_slot = 0;
static TripStats s_stats_saved;
static int s_stats_saved_valid = 0;

/* 两份数据除序号/tick/校验外是否一致（一致即无需落盘，怠速时写入量归零） */
static int StatsSameData(const TripStats *a, const TripStats *b)
{
    TripStats x = *a, y = *b;
    x.seq = 0; x.last_save_tick = 0; x.checksum = 0; x.reserved[0] = x.reserved[1] = 0;
    y.seq = 0; y.last_save_tick = 0; y.checksum = 0; y.reserved[0] = y.reserved[1] = 0;
    return memcmp(&x, &y, sizeof(TripStats)) == 0;
}

/* 原地覆写：打开(不存在则创建) → 移到 0 → 写满 → 截断 → flush，单簇内完成，不产生删除/改名 */
static int WriteStatsInPlace(const WCHAR *path, const TripStats *st)
{
    HANDLE h;
    DWORD n = 0;
    int ok = 0;
    h = CreateFileW(path, GENERIC_WRITE, 0, NULL, OPEN_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE) return 0;
    if (SetFilePointer(h, 0, NULL, FILE_BEGIN) == 0) {
        if (WriteFile(h, st, sizeof(*st), &n, NULL) && n == sizeof(*st)) {
            SetEndOfFile(h);
            ok = FlushFileBuffers(h) ? 1 : 0;
        }
    }
    CloseHandle(h);
    return ok;
}

static void SaveStatsLocked(DWORD tick)
{
    WCHAR path[MAX_PATH];
    TripStats tmp;
    int slot;
    g_stats.magic = STATS_MAGIC;
    g_stats.version = STATS_VERSION;
    g_stats.seq++;
    g_stats.last_save_tick = tick;
    g_stats.reserved[0] = g_stats.reserved[1] = 0;
    g_stats.checksum = 0;
    g_stats.checksum = StatsChecksum(&g_stats);
    tmp = g_stats;

    /* 行驶/静止但数据没变（怠速、停车等待）→ 不落盘 */
    if (s_stats_saved_valid && StatsSameData(&tmp, &s_stats_saved)) {
        g_stats.seq--;
        g_stats.last_save_tick = s_stats_saved.last_save_tick;
        s_last_stats_save_tick = tick;
        return;
    }

    slot = (s_stats_slot == 0) ? 1 : 0;
    if (slot == 0) GetStatsPath(path, MAX_PATH);
    else App_MakePath(path, MAX_PATH, L"stats.bak");
    if (!WriteStatsInPlace(path, &tmp)) { g_stats.seq--; return; }
    s_stats_slot = slot;
    s_stats_saved = tmp;
    s_stats_saved_valid = 1;
    s_last_stats_save_tick = tick;
}

void Gps_LoadStats(void)
{
    WCHAR dat[MAX_PATH], bak[MAX_PATH], tmpPath[MAX_PATH];
    TripStats cand, best;
    int have = 0, fromMain = 0, anyLegacy = 0, leg = 0;
    unsigned int bestSeq = 0;
    memset(&best, 0, sizeof(best));
    DWORD now = GetTickCount();
    int booted = 0;

    GetStatsPath(dat, MAX_PATH);
    App_MakePath(bak, MAX_PATH, L"stats.bak");
    App_MakePath(tmpPath, MAX_PATH, L"stats.tmp");
    if (TryLoadStatsFile(dat, &cand, &leg)) { best = cand; bestSeq = cand.seq; have = 1; fromMain = 1; anyLegacy |= leg; }
    if (TryLoadStatsFile(bak, &cand, &leg)) {
        anyLegacy |= leg;
        if (!have || cand.seq > bestSeq) { best = cand; bestSeq = cand.seq; have = 1; fromMain = 0; }
    }
    if (TryLoadStatsFile(tmpPath, &cand, &leg)) {
        anyLegacy |= leg;
        if (!have || cand.seq > bestSeq) { best = cand; bestSeq = cand.seq; have = 1; fromMain = 0; }
    }
    Lock();
    if (have) g_stats = best;
    else ResetAllFieldsLocked(&g_stats);
    HistLoad();

    /* 重启检测：上次落盘 tick 远大于本次开机 tick（说明系统重启过），且不是旧版无 tick 数据 */
    if (have && best.last_save_tick > 5000UL && (now + 5000UL) < best.last_save_tick) booted = 1;

    if (have) { s_stats_saved = best; s_stats_saved_valid = 1; s_stats_slot = fromMain ? 0 : 1; }
    else { s_stats_saved_valid = 0; s_stats_slot = 0; }
    if (booted) {
        if (g_cfg.stats_clear_on_boot) {
            ResetAllFieldsLocked(&g_stats);        /* 旧选项：全部清零 */
            HistSave();
        } else {
            ArchiveTripLocked(&g_stats);           /* 默认：上次行程归档，累计保留，开始新行程 */
        }
        g_stats.last_save_tick = 0;
        s_stats_saved_valid = 0;                   /* 归档后数据已变，强制落盘 */
    }
    if (booted || !have || !fromMain || anyLegacy) {
        SaveStatsLocked(now);                      /* 首次运行 / 回退重建 / 旧版迁移 */
    } else {
        s_last_stats_save_tick = now;
    }
    Unlock();
}

void Gps_SaveStats(void)
{
    Lock();
    SaveStatsLocked(GetTickCount());
    Unlock();
}

/* ---------- NMEA 解析 ---------- */
static double nmea_coord(const char *s, const char *hemi)
{
    double v, deg, minutes, res;
    int d;
    if (!s || !s[0]) return 0.0;
    v = atof(s);
    d = (int)(v / 100.0);
    deg = (double)d;
    minutes = v - deg * 100.0;
    res = deg + minutes / 60.0;
    if (hemi && (hemi[0] == 'S' || hemi[0] == 'W')) res = -res;
    return res;
}

static double nmea_time_fraction(const char *s)
{
    double frac = 0.0, base = 0.1;
    int i;
    if (!s || strlen(s) < 8 || s[6] != '.') return 0.0;
    for (i = 7; i < 14 && s[i] >= '0' && s[i] <= '9'; i++) {
        frac += (s[i] - '0') * base;
        base *= 0.1;
    }
    return frac;
}

/* 解析 hhmmss[.ss]：要求前 6 位为数字，空串/非法返回 0 */
static int nmea_hms(const char *s, int *hh, int *mi, int *ss)
{
    int i;
    if (!s || strlen(s) < 6) return 0;
    for (i = 0; i < 6; i++) if (s[i] < '0' || s[i] > '9') return 0;
    if (s[6] != 0 && s[6] != '.') return 0;
    *hh = (s[0] - '0') * 10 + (s[1] - '0');
    *mi = (s[2] - '0') * 10 + (s[3] - '0');
    *ss = (s[4] - '0') * 10 + (s[5] - '0');
    return (*hh < 24 && *mi < 60 && *ss <= 60);
}

/* GGA 只有时间没有日期：沿用最近一次 RMC/ZDA 的 UTC 日，并处理跨零点 */
static long nmea_epoch_with_known_date(int hh, int mi, int ss)
{
    long base, day, old_tod, new_tod;
    if (!g_gps.has_time || g_gps.utc_epoch <= 0) return 0;
    base = g_gps.utc_epoch;
    day = base / 86400L;
    old_tod = base % 86400L;
    new_tod = (long)hh * 3600 + mi * 60 + ss;
    if (old_tod - new_tod > 43200L) day += 1;
    else if (new_tod - old_tod > 43200L) day -= 1;
    return day * 86400L + new_tod;
}

static int nmea_tok(char *buf, char **tok, int maxTok)
{
    int n = 0;
    char *p = buf;
    tok[n++] = p;
    while (*p && n < maxTok) {
        if (*p == ',' || *p == '*') {
            if (*p == '*') { *p = 0; break; }
            *p = 0;
            tok[n++] = p + 1;
        }
        p++;
    }
    return n;
}

static void UpdateSpeedStats(double kmh, DWORD now)
{
    double disp, alpha, dt, diff;
    /* 合理性过滤：NaN / 负值 / 明显不可能的跳点（>400 km/h）丢弃，避免脏数据把速度拉偏 */
    if (!(kmh >= 0.0 && kmh <= 400.0)) return;
    if (!s_ema_valid) { s_speed_ema = kmh; s_ema_valid = 1; }
    else if (g_cfg.filter_mode == 2) {
        s_speed_ema = kmh;   /* 灵敏：直接使用最新样本 */
    } else {
        dt = s_last_speed_tick ? (double)(DWORD)(now - s_last_speed_tick) / 1000.0 : 1.0;
        if (dt < 0.05) dt = 0.05;
        if (dt > 1.5) dt = 1.5;
        if (g_cfg.filter_mode != 1 && dt >= 0.45) {
            /* 1Hz 等低采样率：标准模式直接采用最新速度，不额外叠加约 1 秒的滤波迟滞 */
            s_speed_ema = kmh;
        } else {
            /* 标准：极轻滤波（约 0.05s 时间常数，10Hz 下抑制毛刺且几乎无感）；平稳：0.35s */
            double tau = (g_cfg.filter_mode == 1) ? 0.35 : 0.05;
            double snap = (g_cfg.filter_mode == 1) ? 8.0 : 4.0;
            alpha = dt / (dt + tau);
            diff = kmh - s_speed_ema;
            if (diff >= snap || diff <= -snap) alpha = (g_cfg.filter_mode == 1) ? 0.92 : 1.0;
            s_speed_ema += diff * alpha;
        }
    }
    s_last_speed_tick = now;

    /* 显示/最高/里程/均速统一采用同一补偿口径，避免最高时速与平均时速不一致 */
    disp = (s_speed_ema >= 1.0) ? (s_speed_ema * (g_cfg.speed_scale_permille / 1000.0) + (double)g_cfg.speed_compensation) : 0.0;
    if (disp < 0) disp = 0;
    if (disp > 400.0) disp = 400.0;

    /* F1：超速持续超过限速+2 至少 1 秒才触发；低于限速-2 才解除（±2 滞回 + 1 秒去抖） */
    if (g_cfg.speed_limit_kmh > 0) {
        if (disp > (double)g_cfg.speed_limit_kmh + 2.0) {
            if (!g_gps.over_speed) {
                if (s_over_pending_tick == 0) s_over_pending_tick = now ? now : 1;
                else if ((DWORD)(now - s_over_pending_tick) >= 1000UL) g_gps.over_speed = 1;
            }
        } else if (disp < (double)g_cfg.speed_limit_kmh - 2.0) {
            g_gps.over_speed = 0;
            s_over_pending_tick = 0;
        } else if (!g_gps.over_speed) {
            s_over_pending_tick = 0;
        }
    } else {
        g_gps.over_speed = 0;
        s_over_pending_tick = 0;
    }

    if (s_stat_valid) {
        double dt = (double)(DWORD)(now - s_last_stat_tick) / 1000.0;
        if (dt > 0.05 && dt < 5.0) {
            double dm = disp * dt / 3.6;
            g_stats.trip_m += dm;
            g_stats.total_m += dm;
            g_stats.trip_wall_s += dt;
            if (disp >= 1.0) {
                g_stats.moving_s += dt;
                g_stats.total_moving_s += dt;
            }
        }
    }
    s_last_stat_tick = now;
    s_stat_valid = 1;

    if (disp > g_stats.max_speed) g_stats.max_speed = (float)disp;
    g_gps.speed_kmh = kmh;
    g_gps.speed_disp = disp;
    g_gps.last_fix_tick = now;
    g_gps.fix = 1;
    /* 运动时每 2 秒、静止时每 10 秒落盘，掉电最多丢最近 1~2 秒 */
    if (s_last_stats_save_tick == 0 || (DWORD)(now - s_last_stats_save_tick) >= StatsFlushInterval(disp >= 1.0)) {
        SaveStatsLocked(now);
    }
}

#define SAT_RAW 48
static SatItem s_satRaw[SAT_RAW];
static int s_satRawN = 0;
/* 各卫星系统 GSV 报出的可见星数（G/B/R/E/Q），按 8 秒有效期求总和，避免多系 talker 互相覆盖 */
static int s_gsvView[5];
static DWORD s_gsvViewTick[5];
static int GsvSysIndex(char sys)
{
    if (sys == 'B') return 1;
    if (sys == 'R') return 2;
    if (sys == 'E') return 3;
    if (sys == 'Q') return 4;
    return 0;
}

/* 各系统可见星数按 8 秒有效期求和；全部过期后归零（调用者需持有 s_lock 或在单线程解析中） */
static void GsvRefreshTotal(DWORD now)
{
    int k, total = 0, any = 0;
    for (k = 0; k < 5; k++) {
        if (s_gsvView[k] > 0 && (DWORD)(now - s_gsvViewTick[k]) > 8000) s_gsvView[k] = 0;
        if (s_gsvView[k] > 0) { total += s_gsvView[k]; any = 1; }
    }
    if (!any) total = 0;
    if (total > 999) total = 999;
    g_gps.sats_view = total;
}

static void SatUpdate(char sys, int prn, int snr, DWORD now)
{
    int i;
    if (prn <= 0) return;
    if (snr < 0) snr = 0;
    if (snr > 99) snr = 99;
    for (i = 0; i < s_satRawN; i++) {
        if (s_satRaw[i].sys == sys && s_satRaw[i].prn == (unsigned char)prn) {
            s_satRaw[i].snr = (unsigned char)snr;
            s_satRaw[i].tick = now;
            return;
        }
    }
    if (s_satRawN >= SAT_RAW) return;
    s_satRaw[s_satRawN].sys = sys;
    s_satRaw[s_satRawN].prn = (unsigned char)prn;
    s_satRaw[s_satRawN].snr = (unsigned char)snr;
    s_satRaw[s_satRawN].reserved = 0;
    s_satRaw[s_satRawN].tick = now;
    s_satRawN++;
}

static void ParseLine(char *line)
{
    char *tok[28];
    int nt, i;
    DWORD now = GetTickCount();
    int isRmc = 0, isGga = 0, isVtg = 0, isGsv = 0, isGsa = 0, isZda = 0, crcOk = 0;

    if (line[0] != '$') return;
    /* 校验和（存在 * 时校验） */
    {
        char *star = strchr(line, '*');
        if (star) {
            unsigned char cs = 0;
            char *p;
            for (p = line + 1; p < star; p++) cs ^= (unsigned char)*p;
            { unsigned int got = 0;
              if (sscanf(star + 1, "%2X", &got) != 1 || ((unsigned int)cs != got))
                  return;   /* 校验和非合法十六进制或校验失败都丢弃 */
            }
            *star = 0;
            crcOk = 1;
        }
    }
    nt = nmea_tok(line, tok, 28);
    if (nt < 2) return;
    if (strlen(tok[0]) < 6) return;
    {
        const char *t = tok[0] + 3; /* $GP / $GN / $BD 之后的语句类型 */
        /* 不用 strcmp：个别 WinCE CRT 的 strcmp 行为异常，这里直接逐字符判断 */
        if (t[0] == 'R' && t[1] == 'M' && t[2] == 'C' && t[3] == 0) isRmc = 1;
        else if (t[0] == 'G' && t[1] == 'G' && t[2] == 'A' && t[3] == 0) isGga = 1;
        else if (t[0] == 'V' && t[1] == 'T' && t[2] == 'G' && t[3] == 0) isVtg = 1;
        else if (t[0] == 'G' && t[1] == 'S' && t[2] == 'V' && t[3] == 0) isGsv = 1;
        else if (t[0] == 'G' && t[1] == 'S' && t[2] == 'A' && t[3] == 0) isGsa = 1;
        else if (t[0] == 'Z' && t[1] == 'D' && t[2] == 'A' && t[3] == 0) isZda = 1;
    }

    if (crcOk && (isRmc || isGga || isVtg || isGsv || isGsa || isZda)) s_valid_nmea_total++;
    Lock();
    g_gps.last_nmea_tick = now;
    g_gps.data_ok = 1;
    if (isRmc && nt >= 10) {
        /* $--RMC,time,status,lat,N/S,lon,E/W,speed(knots),track,date,...
           tok: 0=id 1=time 2=status 3=lat 4=NS 5=lon 6=EW 7=spd 8=crs 9=date */
        if (tok[2][0] == 'A') {
            double lat = nmea_coord(tok[3], tok[4]);
            double lon = nmea_coord(tok[5], tok[6]);
            int hasSpd = tok[7][0] ? 1 : 0;
            double kmh = hasSpd ? atof(tok[7]) * 1.852 : 0.0;
            if (tok[3][0] && tok[5][0]) {
                g_gps.lat = lat;
                g_gps.lon = lon;
            }
            if (tok[8][0]) g_gps.course = atof(tok[8]);
            /* 日期时间 */
            if (strlen(tok[9]) >= 6) {
                int hh, mi, ss;
                int dd = (tok[9][0]-'0')*10 + (tok[9][1]-'0');
                int mo = (tok[9][2]-'0')*10 + (tok[9][3]-'0');
                int yy = (tok[9][4]-'0')*10 + (tok[9][5]-'0');
                int year = (yy >= 80) ? (1900 + yy) : (2000 + yy);
                if (nmea_hms(tok[1], &hh, &mi, &ss) && mo>=1&&mo<=12&&dd>=1&&dd<=31) {
                    long ep = Astro_EpochFromCivil(year, mo, dd, hh, mi, ss);
                    g_gps.utc_epoch = ep;
                    g_gps.utc_epoch_f = (double)ep + nmea_time_fraction(tok[1]);
                    g_gps.time_tick = now;
                    g_gps.has_time = 1;
                }
            }
            if (hasSpd) {
                UpdateSpeedStats(kmh, now);
                s_last_rmc_speed_tick = now;
            } else {
                g_gps.fix = 1;
                g_gps.last_fix_tick = now;
            }
        } else {
            /* 无效定位：只结束当前定位显示，保留 EMA 避免下一帧从 0 重新爬升造成迟滞 */
            g_gps.fix = 0;
            g_gps.speed_disp = 0.0;
            g_gps.speed_kmh = 0.0;
            s_last_speed_tick = 0;
            s_last_rmc_speed_tick = 0;
            s_stat_valid = 0;
        }
    }
    if (isGga && nt >= 10) {
        /* $--GGA,time,lat,NS,lon,EW,quality,nsat,hdop,alt,M,... */
        int q = atoi(tok[6]);
        if (q > 0) {
            if (tok[2][0] && tok[4][0]) {
                g_gps.lat = nmea_coord(tok[2], tok[3]);
                g_gps.lon = nmea_coord(tok[4], tok[5]);
            }
            g_gps.sats_used = atoi(tok[7]);
            if (tok[9][0]) g_gps.alt_m = atof(tok[9]);
            g_gps.hdop = atof(tok[8]);
            g_gps.last_fix_tick = now;
            g_gps.fix = 1;
        } else {
            /* 无定位时不立即清 EMA：避免多 GGA/瞬断导致速度归零后重新爬升 */
            g_gps.fix = 0;
            g_gps.speed_disp = 0.0;
            g_gps.speed_kmh = 0.0;
            g_gps.hdop = 0.0;
            g_gps.over_speed = 0;
            s_over_pending_tick = 0;
            s_last_speed_tick = 0;
            s_last_rmc_speed_tick = 0;
            s_stat_valid = 0;
        }
        /* GGA 时间兜底：只要已有过日期（RMC/ZDA），即使 RMC 缺失或延迟也用 GGA 每秒刷新 GPS 时间 */
        {
            int gh, gm, gs;
            if (nmea_hms(tok[1], &gh, &gm, &gs)) {
                long gep = nmea_epoch_with_known_date(gh, gm, gs);
                if (gep > 0) {
                    g_gps.utc_epoch = gep;
                    g_gps.utc_epoch_f = (double)gep + nmea_time_fraction(tok[1]);
                    g_gps.time_tick = now;
                    g_gps.has_time = 1;
                }
            }
        }
    }
    if (isVtg && nt >= 8) {
        /* $--VTG,course,T,speed_knots,N,speed_kmh,K,... */
        if (g_gps.fix) {
            double kmh = 0;
            int hasSpd = 0;
            if (tok[5][0]) { kmh = atof(tok[5]); hasSpd = 1; }
            else if (tok[3][0]) { kmh = atof(tok[3]) * 1.852; hasSpd = 1; }
            if (tok[1][0]) g_gps.course = atof(tok[1]);
            /* RMC 刚更新速度时跳过重复样本，RMC 缺速度或更新慢时由 VTG 驱动显示/统计 */
            if (hasSpd && kmh >= 0.0 && kmh <= 400.0) {
                if (s_last_rmc_speed_tick == 0 || (DWORD)(now - s_last_rmc_speed_tick) > 300) {
                    UpdateSpeedStats(kmh, now);
                } else {
                    /* 同一 burst 内 VTG 的 km/h 精度高于 RMC 的 knots 两位小数：只刷新显示，不重复累计里程 */
                    g_gps.speed_kmh = kmh;
                    g_gps.speed_disp = (kmh >= 1.0) ? (kmh * (g_cfg.speed_scale_permille / 1000.0) + (double)g_cfg.speed_compensation) : 0.0;
                    if (g_gps.speed_disp < 0) g_gps.speed_disp = 0;
                    if (g_gps.speed_disp > 400.0) g_gps.speed_disp = 400.0;
                }
            }
        }
    }
    if (isGsv && nt >= 4) {
        int view = atoi(tok[3]);
        char sys = 'G';
        const char *tk = tok[0] + 1;   /* 去掉 $ 的 talker，如 GPGSV / BDGSV / GLGSV / GAGSV / GBGSV / GQGSV */
        if (tk[0] == 'B' || (tk[0] == 'G' && tk[1] == 'B')) sys = 'B';
        else if (tk[0] == 'G' && tk[1] == 'L') sys = 'R';
        else if (tk[0] == 'G' && tk[1] == 'A') sys = 'E';
        else if (tk[0] == 'G' && tk[1] == 'Q') sys = 'Q';
        else sys = 'G';
        if (view > 0) {
            int si = GsvSysIndex(sys);
            s_gsvView[si] = view;
            s_gsvViewTick[si] = now;
            GsvRefreshTotal(now);
        }
        {
            int k;
            for (k = 0; k < 4; k++) {
                int idx = 4 + k * 4;
                if (idx + 3 < nt && tok[idx][0]) {
                    int prn = atoi(tok[idx]);
                    int snr = atoi(tok[idx + 3]);
                    if (prn > 0) SatUpdate(sys, prn, snr, now);
                }
            }
        }
    }
    if (isGsa && nt >= 3) {
        /* GSA 每条只描述单一星座：多系统接收机可能对每个系统各发一条 GSA，
           其中一条模式为 1 时不能清空全局 fix/速度（否则会周期性把有效车速清零）；
           定位失效统一由 RMC 状态 V、GGA 质量 0 以及 Gps_Tick 3 秒超时处理。 */
        (void)i;
    }
    if (isZda && nt >= 5) {
        /* $--ZDA,hhmmss.ss,dd,mm,yyyy,ll,ll*hh */
        {
            int hh, mi, ss;
            int dd = atoi(tok[2]);
            int mo = atoi(tok[3]);
            int yy = atoi(tok[4]);
            if (nmea_hms(tok[1], &hh, &mi, &ss) &&
                yy > 1900 && yy < 2200 && mo >= 1 && mo <= 12 && dd >= 1 && dd <= 31) {
                long ep = Astro_EpochFromCivil(yy, mo, dd, hh, mi, ss);
                g_gps.utc_epoch = ep;
                g_gps.utc_epoch_f = (double)ep + nmea_time_fraction(tok[1]);
                g_gps.time_tick = now;
                g_gps.has_time = 1;
            }
        }
    }
    Unlock();
}

int Gps_GetSats(SatItem *out, int max)
{
    int i, j, n = 0;
    DWORD now = GetTickCount();
    Lock();
    for (i = 0; i < s_satRawN; ) {
        if ((DWORD)(now - s_satRaw[i].tick) > 8000) { s_satRaw[i] = s_satRaw[--s_satRawN]; }
        else i++;
    }
    for (i = 0; i < s_satRawN && n < max; i++) out[n++] = s_satRaw[i];
    Unlock();
    for (i = 1; i < n; i++) {
        SatItem key = out[i];
        j = i - 1;
        while (j >= 0 && out[j].snr < key.snr) { out[j + 1] = out[j]; j--; }
        out[j + 1] = key;
    }
    return n;
}

/* ---------- 串口读取线程 ---------- */
static void NmeaLogFlush(int force);
static void NmeaLogClose(void)
{
    if (s_nmeaFile != INVALID_HANDLE_VALUE) {
        if (s_nmeaBufLen > 0) {
            DWORD wr = 0;
            WriteFile(s_nmeaFile, s_nmeaBuf, (DWORD)s_nmeaBufLen, &wr, NULL);
        }
        s_nmeaBufLen = 0;
        FlushFileBuffers(s_nmeaFile);
        CloseHandle(s_nmeaFile);
        s_nmeaFile = INVALID_HANDLE_VALUE;
    }
    s_nmeaLogOn = 0;
    s_nmeaBufLen = 0;
}

static void NmeaLogOpen(void)
{
    WCHAR path[MAX_PATH], oldPath[MAX_PATH];
    HANDLE h;
    DWORD sz;
    NmeaLogClose();
    App_MakePath(path, MAX_PATH, L"nmea.log");
    App_MakePath(oldPath, MAX_PATH, L"nmea.old.log");
    h = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ | FILE_SHARE_WRITE, NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h != INVALID_HANDLE_VALUE) {
        sz = GetFileSize(h, NULL);
        CloseHandle(h);
        if (sz != 0xFFFFFFFF && sz >= NMEA_LOG_MAX) {
            DeleteFileW(oldPath);
            MoveFileW(path, oldPath);
        }
    }
    h = CreateFileW(path, GENERIC_WRITE, FILE_SHARE_READ | FILE_SHARE_WRITE, NULL, OPEN_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE) return;
    SetFilePointer(h, 0, NULL, FILE_END);
    s_nmeaFile = h;
    s_nmeaBufLen = 0;
    s_nmeaLogOn = 1;
    s_nmeaFlushTick = GetTickCount();
    s_nmeaRotateTick = s_nmeaFlushTick;
}

static void NmeaLogFlush(int force)
{
    DWORD now;
    if (s_nmeaFile == INVALID_HANDLE_VALUE) return;
    now = GetTickCount();
    if (s_nmeaBufLen > 0 &&
        (force || s_nmeaBufLen >= (int)sizeof(s_nmeaBuf) - 192 || (DWORD)(now - s_nmeaFlushTick) >= 1000)) {
        DWORD wr = 0;
        if (WriteFile(s_nmeaFile, s_nmeaBuf, (DWORD)s_nmeaBufLen, &wr, NULL) && wr == (DWORD)s_nmeaBufLen)
            s_nmeaBufLen = 0;
        else
            s_nmeaBufLen = 0;   /* 写入失败丢弃本批数据，避免缓冲区无限增长 */
        s_nmeaFlushTick = now;
    }
    if (s_nmeaFile != INVALID_HANDLE_VALUE && (DWORD)(now - s_nmeaRotateTick) >= 30000) {
        DWORD sz;
        s_nmeaRotateTick = now;
        NmeaLogFlush(1);
        sz = GetFileSize(s_nmeaFile, NULL);
        if (sz != 0xFFFFFFFF && sz >= NMEA_LOG_MAX) {
            WCHAR path[MAX_PATH], oldPath[MAX_PATH];
            CloseHandle(s_nmeaFile);
            s_nmeaFile = INVALID_HANDLE_VALUE;
            App_MakePath(path, MAX_PATH, L"nmea.log");
            App_MakePath(oldPath, MAX_PATH, L"nmea.old.log");
            DeleteFileW(oldPath);
            MoveFileW(path, oldPath);
            NmeaLogOpen();
        }
    }
}

static void NmeaLogLine(const char *line)
{
    int n;
    if (!s_nmeaLogOn || s_nmeaFile == INVALID_HANDLE_VALUE || !line) return;
    n = (int)strlen(line);
    if (n <= 6) return;
    if (s_nmeaBufLen + n + 2 > (int)sizeof(s_nmeaBuf)) NmeaLogFlush(1);
    if (n > (int)sizeof(s_nmeaBuf) - 2) n = (int)sizeof(s_nmeaBuf) - 2;
    memcpy(s_nmeaBuf + s_nmeaBufLen, line, n);
    s_nmeaBufLen += n;
    s_nmeaBuf[s_nmeaBufLen++] = '\r';
    s_nmeaBuf[s_nmeaBufLen++] = '\n';
}

static void HandleLine(char *line)
{
    NmeaLogLine(line);
    ParseLine(line);
}

static void FeedBytes(const BYTE *buf, DWORD n)
{
    DWORD i;
    for (i = 0; i < n; i++) {
        char c = (char)buf[i];
        if (c == '$') { s_line_len = 0; s_line[s_line_len++] = c; continue; }
        if (s_line_len == 0) continue;
        if (c == '\r' || c == '\n') {
            if (s_line_len > 6) {
                s_line[s_line_len] = 0;
                HandleLine(s_line);
            }
            s_line_len = 0;
            continue;
        }
        if (s_line_len < (int)sizeof(s_line) - 2)
            s_line[s_line_len++] = c;
        else
            s_line_len = 0;
    }
}

static HANDLE OpenPort(void)
{
    WCHAR name[24];
    HANDLE h;
    DCB dcb;
    COMMTIMEOUTS to;
    DWORD baud = (s_baudCount > 0) ? s_baudList[s_baudIdx] : (DWORD)g_cfg.baudrate;
    wsprintfW(name, L"COM%d:", g_cfg.comport);
    h = CreateFileW(name, GENERIC_READ | GENERIC_WRITE, 0, NULL, OPEN_EXISTING, 0, NULL);
    if (h == INVALID_HANDLE_VALUE) return INVALID_HANDLE_VALUE;
    memset(&dcb, 0, sizeof(dcb));
    dcb.DCBlength = sizeof(dcb);
    if (GetCommState(h, &dcb)) {
        dcb.BaudRate = baud;
        dcb.ByteSize = 8;
        dcb.Parity = NOPARITY;
        dcb.StopBits = ONESTOPBIT;
        dcb.fBinary = TRUE;
        dcb.fParity = FALSE;
        dcb.fOutxCtsFlow = FALSE;
        dcb.fOutxDsrFlow = FALSE;
        dcb.fDtrControl = DTR_CONTROL_ENABLE;
        dcb.fRtsControl = RTS_CONTROL_ENABLE;
        dcb.fOutX = FALSE;
        dcb.fInX = FALSE;
        dcb.fNull = FALSE;
        dcb.fAbortOnError = FALSE;
        SetCommState(h, &dcb);
    }
    memset(&to, 0, sizeof(to));
    to.ReadIntervalTimeout = 10;
    to.ReadTotalTimeoutMultiplier = 0;
    to.ReadTotalTimeoutConstant = 25;
    to.WriteTotalTimeoutMultiplier = 0;
    to.WriteTotalTimeoutConstant = 100;
    SetCommTimeouts(h, &to);
    PurgeComm(h, PURGE_RXCLEAR | PURGE_TXCLEAR);
    return h;
}

/* ---------- 模拟数据模式 ---------- */
static void SimEmit(void)
{
    SYSTEMTIME st;
    char body[200], line[256];
    unsigned char cs;
    char *p;
    const char *q;
    int i;
    double spd, knots, course, alt, lat, lon;

    /* 用系统时间生成 UTC 时间戳（与显示时区配合后正好等于系统本地时间） */
    {
        SYSTEMTIME loc;
        int days, yy, mm, dd;
        long e, sec;
        GetLocalTime(&loc);
        /* UTC = 本地 - timezone */
        e = Astro_EpochFromCivil(loc.wYear, loc.wMonth, loc.wDay, loc.wHour, loc.wMinute, loc.wSecond)
            - (long)g_cfg.timezone * 3600;
        days = (int)(e / 86400);
        sec = e - (long)days * 86400;
        if (sec < 0) { sec += 86400; days--; }
        Astro_CivilFromDays(days, &yy, &mm, &dd);
        st.wYear = (WORD)yy; st.wMonth = (WORD)mm; st.wDay = (WORD)dd;
        st.wHour = (WORD)(sec / 3600); st.wMinute = (WORD)((sec % 3600) / 60); st.wSecond = (WORD)(sec % 60);
    }

    {
        static double t = 0.0;
        t += 0.5;
        if (t >= 60.0) t -= 60.0;
        if (t < 6.0) spd = 0.0;
        else spd = 46.0 + 27.0 * sin(t / 8.5) + 5.0 * sin(t / 2.1);
        if (spd < 0) spd = 0;
        if (spd > 99) spd = 99;
        course = t * 5.6;
        if (course >= 360.0) course -= 360.0;
        alt = 126.0 + 6.0 * sin(t / 19.0);
        lat = 30.123456 + 0.00035 * sin(t / 240.0);
        lon = 120.512346 + 0.00042 * cos(t / 240.0);
        knots = spd / 1.852;

        /* GPRMC */
        {
            char latf[24], lonf[24], kf[16], cf[16];
            fmt_nmea_coord(latf, lat, 2);
            fmt_nmea_coord(lonf, lon, 3);
            fmt_fixed(kf, knots, 2);
            fmt_fixed(cf, course, 1);
            sprintf(body, "GPRMC,%02d%02d%02d,A,%s,N,%s,E,%s,%s,%02d%02d%02d,,",
                    st.wHour, st.wMinute, st.wSecond, latf, lonf, kf, cf,
                    st.wDay, st.wMonth, st.wYear % 100);
            cs = 0; for (p = body; *p; p++) cs ^= (unsigned char)*p;
            sprintf(line, "$%s*%02X", body, cs);
            HandleLine(line);
        }
        /* GPGGA */
        {
            char latn[24], lonn[24], af[16];
            fmt_nmea_coord(latn, lat, 2);
            fmt_nmea_coord(lonn, lon, 3);
            fmt_fixed(af, alt, 1);
            sprintf(body, "GPGGA,%02d%02d%02d,%s,N,%s,E,1,09,0.9,%s,M,0.0,M,,",
                    st.wHour, st.wMinute, st.wSecond, latn, lonn, af);
            cs = 0; for (p = body; *p; p++) cs ^= (unsigned char)*p;
            sprintf(line, "$%s*%02X", body, cs);
            HandleLine(line);
        }
        /* GPGSV x2（8 颗 GPS）+ BDGSV x1（4 颗北斗）：模拟共 12 颗可见星 */
        {
            static const char *const gsv[3] = {
                "GPGSV,2,1,8,01,40,083,45,03,25,120,38,04,30,300,41,06,18,050,35",
                "GPGSV,2,2,8,09,35,210,42,17,28,150,32,19,50,090,48,22,22,060,29",
                "BDGSV,1,1,4,01,45,160,44,07,33,220,39,10,26,300,33,14,20,045,28"
            };
            for (i = 0; i < 3; i++) {
                cs = 0; for (q = gsv[i]; *q; q++) cs ^= (unsigned char)*q;
                sprintf(line, "$%s*%02X", gsv[i], cs);
                HandleLine(line);
            }
        }
        (void)i;
    }
}

static void BuildBaudList(void)
{
    int i, n = 0;
    DWORD cfg = g_cfg.baudrate > 0 ? (DWORD)g_cfg.baudrate : 9600;
    s_baudList[n++] = cfg;
    for (i = 0; i < 5 && n < 5; i++) {
        if (s_stdBauds[i] != cfg) s_baudList[n++] = s_stdBauds[i];
    }
    s_baudCount = n;
    s_baudIdx = 0;
}

static DWORD WINAPI GpsThreadProc(LPVOID lp)
{
    HANDLE h = INVALID_HANDLE_VALUE;
    DWORD lastTry = 0, baudTryTick = 0, validSeen = 0;
    (void)lp;
    SetThreadPriority(GetCurrentThread(), THREAD_PRIORITY_HIGHEST);
    s_line_len = 0;
    if (g_cfg.sim) {
        while (!s_stop) {
            SimEmit();
            NmeaLogFlush(0);
            Sleep(500);
        }
        return 0;
    }
    while (!s_stop) {
        BYTE buf[512];
        DWORD n = 0;
        if (h == INVALID_HANDLE_VALUE) {
            DWORD now = GetTickCount();
            if (lastTry == 0 || (DWORD)(now - lastTry) > 3000) {
                lastTry = now ? now : 1;
                h = OpenPort();
                s_port_open = (h != INVALID_HANDLE_VALUE);
                if (h == INVALID_HANDLE_VALUE) {
                    Lock(); g_gps.port_ok = 0; g_gps.data_ok = 0; Unlock();
                } else {
                    baudTryTick = now ? now : 1;
                    validSeen = s_valid_nmea_total;
                    Lock();
                    g_gps.port_ok = 1;
                    g_gps.data_ok = 1;
                    g_gps.last_nmea_tick = 0;
                    g_gps.port_open_tick = now ? now : 1;
                    Unlock();
                }
            }
            if (h == INVALID_HANDLE_VALUE) { Sleep(150); continue; }
        }
        if (ReadFile(h, buf, sizeof(buf), &n, NULL)) {
            if (n > 0) FeedBytes(buf, n);
            NmeaLogFlush(0);
            /* 自动波特率回退：当前档位 3.2 秒无校验有效的 NMEA，自动切下一档重试 */
            if (s_baudCount > 1) {
                DWORD now = GetTickCount();
                if ((DWORD)(now - baudTryTick) > 3200 && s_valid_nmea_total == validSeen) {
                    CloseHandle(h);
                    h = INVALID_HANDLE_VALUE;
                    s_port_open = 0;
                    s_line_len = 0;
                    Lock(); g_gps.port_ok = 0; g_gps.data_ok = 0; g_gps.last_nmea_tick = 0; Unlock();
                    s_baudIdx = (s_baudIdx + 1) % s_baudCount;
                    lastTry = 0;
                    continue;
                }
            }
        } else {
            /* 串口异常：关闭后重开 */
            s_port_open = 0;
            Lock(); g_gps.port_ok = 0; g_gps.data_ok = 0; g_gps.fix = 0; g_gps.speed_disp = 0; g_gps.speed_kmh = 0;
            s_ema_valid = 0; s_last_speed_tick = 0; s_last_rmc_speed_tick = 0; s_stat_valid = 0; Unlock();
            CloseHandle(h);
            h = INVALID_HANDLE_VALUE;
            Sleep(300);
        }
    }
    if (h != INVALID_HANDLE_VALUE) CloseHandle(h);
    return 0;
}

void Gps_Init(void)
{
    if (!s_lock_init) {
        InitializeCriticalSection(&s_lock);
        s_lock_init = 1;
    }
    memset(&g_gps, 0, sizeof(g_gps));
    s_histN = 0;
    s_parked_tick = 0;
    s_over_pending_tick = 0;
    g_stats.magic = STATS_MAGIC;
    g_stats.version = 1;
    memset(s_gsvView, 0, sizeof(s_gsvView));
    memset(s_gsvViewTick, 0, sizeof(s_gsvViewTick));
    s_satRawN = 0;
    s_ema_valid = 0;
    s_last_speed_tick = 0;
    s_last_rmc_speed_tick = 0;
    s_valid_nmea_total = 0;
    s_stat_valid = 0;
    s_last_stat_tick = 0;
    NmeaLogClose();
}

void Gps_Start(void)
{
    DWORD tid = 0;
    /* 若旧线程已自然退出，先回收其句柄再重新启动 */
    if (s_thread && WaitForSingleObject(s_thread, 0) == WAIT_OBJECT_0) {
        CloseHandle(s_thread);
        s_thread = NULL;
    }
    if (s_thread) return;               /* 已启动则不重复创建线程 */
    s_stop = 0;
    s_port_open = 0;
    Lock();
    g_gps.port_ok = g_cfg.sim ? 1 : 0;
    g_gps.data_ok = g_cfg.sim ? 1 : 0;
    g_gps.last_nmea_tick = 0;
    g_gps.port_open_tick = GetTickCount();
    s_ema_valid = 0;
    s_last_speed_tick = 0;
    s_last_rmc_speed_tick = 0;
    s_stat_valid = 0;
    s_last_stat_tick = 0;
    s_over_pending_tick = 0;
    s_parked_tick = 0;
    g_gps.over_speed = 0;
    BuildBaudList();
    Unlock();
    if (g_cfg.nmea_log) NmeaLogOpen(); else NmeaLogClose();
    s_thread = CreateThread(NULL, 0, GpsThreadProc, NULL, 0, &tid);
    if (!s_thread) {
        Lock(); g_gps.port_ok = 0; Unlock();
        NmeaLogClose();
    }
}

void Gps_Stop(void)
{
    s_stop = 1;
    if (s_thread) {
        DWORD wr = WaitForSingleObject(s_thread, 5000);
        if (wr == WAIT_OBJECT_0) {
            CloseHandle(s_thread);
            s_thread = NULL;
        } else {
            /* 极端情况下线程未在超时内退出：不关闭/不清空句柄，避免重复线程并发访问串口 */
        }
    }
    if (s_thread == NULL) NmeaLogClose();
    s_port_open = 0;
    Lock();
    g_gps.port_ok = 0;
    g_gps.data_ok = 0;
    g_gps.last_nmea_tick = 0;
    g_gps.port_open_tick = 0;
    g_gps.fix = 0;
    g_gps.speed_disp = 0.0;
    g_gps.speed_kmh = 0.0;
    g_gps.sats_used = 0;
    s_ema_valid = 0;
    s_last_speed_tick = 0;
    s_last_rmc_speed_tick = 0;
    s_stat_valid = 0;
    s_gap_active = 0;
    s_baudIdx = 0;
    Unlock();
}

void Gps_Tick(void)
{
    DWORD now = GetTickCount();
    Lock();
    if (!g_cfg.sim && !s_port_open) g_gps.port_ok = 0;
    if (g_cfg.sim) {
        g_gps.data_ok = 1;
    } else if (!g_gps.port_ok) {
        g_gps.data_ok = 0;
    } else if (g_gps.last_nmea_tick == 0) {
        /* 串口已打开但尚未收到第一条 NMEA：6 秒内按搜索中处理，超时判为无数据 */
        g_gps.data_ok = ((DWORD)(now - g_gps.port_open_tick) <= 6000) ? 1 : 0;
    } else {
        g_gps.data_ok = ((DWORD)(now - g_gps.last_nmea_tick) <= 5000) ? 1 : 0;
    }
    if (g_gps.fix && (DWORD)(now - g_gps.last_fix_tick) > 3000) {
        g_gps.fix = 0;
        g_gps.speed_disp = 0.0;
        g_gps.speed_kmh = 0.0;
        g_gps.over_speed = 0;
        s_over_pending_tick = 0;
        s_ema_valid = 0;
        s_last_speed_tick = 0;
        s_last_rmc_speed_tick = 0;
        s_stat_valid = 0;
    }
    /* GPS 丢失：冻结里程/移动时间，单独累计丢失次数与秒数 */
    if (g_gps.last_fix_tick != 0 && !g_gps.fix && (g_stats.trip_m > 1.0 || g_stats.moving_s > 0.5)) {
        if ((DWORD)(now - g_gps.last_fix_tick) > 3000) {
            if (!s_gap_active) {
                s_gap_active = 1;
                g_stats.gap_count++;
                s_gap_tick = now;
            } else {
                double dg = (double)(DWORD)(now - s_gap_tick) / 1000.0;
                if (dg > 0.0 && dg < 2.0) g_stats.gps_gap_s += dg;
                s_gap_tick = now;
            }
        }
    } else if (g_gps.fix) {
        s_gap_active = 0;
    }
    /* F2：可选“停车 10 分钟自动归档本次行程”（默认关闭） */
    if (g_cfg.auto_archive && (g_stats.trip_m > 5.0 || g_stats.moving_s > 2.0 || g_stats.max_speed > 1.0f)) {
        if (g_gps.fix && g_gps.speed_disp >= 1.0) {
            s_parked_tick = 0;
        } else if (s_parked_tick == 0) {
            s_parked_tick = now ? now : 1;
        } else if ((DWORD)(now - s_parked_tick) >= 600000UL) {
            ArchiveTripLocked(&g_stats);
            ResetRuntimeLocked();
            s_stats_saved_valid = 0;
            SaveStatsLocked(now);
            s_parked_tick = 0;
        }
    } else {
        s_parked_tick = 0;
    }
    if (s_last_stats_save_tick == 0 || (DWORD)(now - s_last_stats_save_tick) >= StatsFlushInterval(g_gps.fix && g_gps.speed_disp >= 1.0)) {
        SaveStatsLocked(now);
    }
    GsvRefreshTotal(now);
    Unlock();
}

void Gps_Snapshot(GpsState *g, TripStats *s)
{
    Lock();
    *g = g_gps;
    if (s) *s = g_stats;
    Unlock();
}

double Gps_DisplaySpeed(void)
{
    double v;
    Lock(); v = g_gps.speed_disp; Unlock();
    return v;
}

void Gps_DisplayTime(SYSTEMTIME *st)
{
    GpsState g;
    Lock(); g = g_gps; Unlock();
    if (g.has_time && g.utc_epoch > 0) {
        /* 小数秒 + GetTickCount 毫秒差：秒位向下取整与真实整秒对齐；不再依赖 fix，
           避免定位瞬间抖动时回退到不准的车机系统时钟；即便 RMC 缺失也可由 GGA 时间持续刷新 */
        DWORD nowt = GetTickCount();
        double base = (g.utc_epoch_f > 0.0) ? g.utc_epoch_f : (double)g.utc_epoch;
        double elapsed = (double)(DWORD)(nowt - g.time_tick) / 1000.0;
        double e = base + elapsed + (double)g_cfg.timezone * 3600.0;
        long total = (long)e;
        int days = (int)(total / 86400);
        long sec = total - (long)days * 86400;
        int yy, mm, dd;
        if (sec < 0) { sec += 86400; days--; }
        Astro_CivilFromDays(days, &yy, &mm, &dd);
        st->wYear = (WORD)yy; st->wMonth = (WORD)mm; st->wDay = (WORD)dd;
        st->wDayOfWeek = (WORD)Astro_Weekday(yy, mm, dd);
        st->wHour = (WORD)(sec / 3600); st->wMinute = (WORD)((sec % 3600) / 60); st->wSecond = (WORD)(sec % 60);
        st->wMilliseconds = 0;
    } else {
        GetLocalTime(st);
    }
}