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

/* ---------- 配置默认值（也供 main.c 调用） ---------- */
void Gps_ResetStats(void)
{
    Lock();
    memset(&g_stats, 0, sizeof(g_stats));
    g_stats.magic = STATS_MAGIC;
    g_stats.version = 1;
    s_ema_valid = 0;
    s_last_stat_tick = 0;
    s_stat_valid = 0;
    g_gps.speed_disp = 0.0;
    g_gps.speed_kmh = 0.0;
    Unlock();
    Gps_SaveStats();
}

static void GetStatsPath(WCHAR *out, int outChars)
{
    App_MakePath(out, outChars, L"stats.dat");
}

/* 统计数据完整性校验（version 2 带 FNV-1a 校验和；version 1 旧文件兼容） */
static unsigned int StatsChecksum(const TripStats *s)
{
    const unsigned char *p = (const unsigned char *)s;
    size_t i, skip0 = (size_t)((const unsigned char *)&s->reserved[0] - p);
    size_t skip1 = skip0 + sizeof(s->reserved[0]);
    unsigned int h = 2166136261u;
    for (i = 0; i < sizeof(TripStats); i++) {
        if (i >= skip0 && i < skip1) continue;
        h ^= (unsigned int)p[i];
        h *= 16777619u;
    }
    return h ? h : 1u;
}
static int StatsValid(const TripStats *t)
{
    if (t->magic != STATS_MAGIC) return 0;
    if (t->version == 2) {
        if (t->reserved[0] != StatsChecksum(t)) return 0;
    } else if (t->version != 1) {
        return 0;
    }
    if (!(t->max_speed >= 0.0f && t->max_speed <= 1.0e6f)) return 0;
    if (!(t->trip_m >= 0.0 && t->trip_m <= 1.0e12)) return 0;
    if (!(t->moving_s >= 0.0 && t->moving_s <= 1.0e12)) return 0;
    return 1;
}
static int TryLoadStatsFile(const WCHAR *path, TripStats *out)
{
    HANDLE h;
    DWORD n = 0;
    TripStats t;
    h = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ, NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE) return 0;
    if (!ReadFile(h, &t, sizeof(t), &n, NULL) || n != sizeof(t) || !StatsValid(&t)) {
        CloseHandle(h);
        return 0;
    }
    CloseHandle(h);
    *out = t;
    return 1;
}

void Gps_LoadStats(void)
{
    WCHAR dat[MAX_PATH], bak[MAX_PATH];
    TripStats tmp;
    int fromBak = 0;
    /* 断电/重启后清零：设备启动 5 分钟内首次启动测速程序时，不加载旧统计并写回全 0 */
    if (g_cfg.stats_clear_on_boot && GetTickCount() < 300000UL) {
        Gps_ResetStats();
        return;
    }
    GetStatsPath(dat, MAX_PATH);
    App_MakePath(bak, MAX_PATH, L"stats.bak");
    if (TryLoadStatsFile(dat, &tmp)) {
        /* 主文件有效 */
    } else if (TryLoadStatsFile(bak, &tmp)) {
        fromBak = 1;                /* 主文件缺失/损坏：回退到上一份备份 */
    } else {
        Gps_ResetStats();           /* 首次运行或双份均损坏 */
        return;
    }
    Lock();
    g_stats = tmp;
    if (g_stats.max_speed < 0 || g_stats.max_speed > 400) g_stats.max_speed = 0;
    if (g_stats.trip_m < 0 || g_stats.trip_m > 1e9) g_stats.trip_m = 0;
    if (g_stats.moving_s < 0 || g_stats.moving_s > 1e9) g_stats.moving_s = 0;
    Unlock();
    if (fromBak) {
        DeleteFileW(dat);           /* 丢弃损坏主文件并立即用恢复数据重建 */
        Gps_SaveStats();
    }
}

/* 原子式保存：先写 stats.tmp 并刷盘，再轮换为 stats.dat / stats.bak 双备份；
   任一步骤断电，至少保留上一份完整数据，启动时主文件坏则自动回退 stats.bak */
void Gps_SaveStats(void)
{
    WCHAR path[MAX_PATH], tmpPath[MAX_PATH], bakPath[MAX_PATH];
    HANDLE h;
    DWORD n = 0;
    TripStats tmp;
    int ok = 0;
    Lock();
    tmp = g_stats;
    tmp.magic = STATS_MAGIC;
    tmp.version = 2;
    tmp.reserved[1] = tmp.reserved[2] = tmp.reserved[3] = 0;
    tmp.reserved[0] = 0;
    tmp.reserved[0] = StatsChecksum(&tmp);
    Unlock();
    GetStatsPath(path, MAX_PATH);
    App_MakePath(tmpPath, MAX_PATH, L"stats.tmp");
    App_MakePath(bakPath, MAX_PATH, L"stats.bak");

    h = CreateFileW(tmpPath, GENERIC_WRITE, 0, NULL, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE) return;
    if (WriteFile(h, &tmp, sizeof(tmp), &n, NULL) && n == sizeof(tmp)) ok = 1;
    if (ok) FlushFileBuffers(h);
    CloseHandle(h);
    if (!ok) { DeleteFileW(tmpPath); return; }

    /* 轮换：旧主文件→备份，临时文件→主文件 */
    DeleteFileW(bakPath);
    MoveFileW(path, bakPath);
    if (!MoveFileW(tmpPath, path)) {
        if (CopyFileW(tmpPath, path, FALSE)) DeleteFileW(tmpPath);
    }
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
    double disp;
    if (kmh < 0) kmh = 0;
    if (!s_ema_valid) { s_speed_ema = kmh; s_ema_valid = 1; }
    else s_speed_ema = s_speed_ema * 0.55 + kmh * 0.45;

    /* 显示/最高/里程/均速统一采用同一补偿口径，避免最高时速与平均时速不一致 */
    disp = (s_speed_ema >= 1.0) ? (s_speed_ema + (double)g_cfg.speed_compensation) : 0.0;
    if (disp < 0) disp = 0;

    if (s_stat_valid) {
        double dt = (double)(DWORD)(now - s_last_stat_tick) / 1000.0;
        if (dt > 0.05 && dt < 5.0) {
            g_stats.trip_m += disp * dt / 3.6;
            if (disp >= 1.0) g_stats.moving_s += dt;
        }
    }
    s_last_stat_tick = now;
    s_stat_valid = 1;

    if (disp > g_stats.max_speed) g_stats.max_speed = (float)disp;
    g_gps.speed_kmh = kmh;
    g_gps.speed_disp = disp;
    g_gps.last_fix_tick = now;
    g_gps.fix = 1;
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
    int isRmc = 0, isGga = 0, isVtg = 0, isGsv = 0, isGsa = 0, isZda = 0;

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

    Lock();
    g_gps.last_nmea_tick = now;
    g_gps.data_ok = 1;
    if (isRmc && nt >= 10) {
        /* $--RMC,time,status,lat,N/S,lon,E/W,speed(knots),track,date,...
           tok: 0=id 1=time 2=status 3=lat 4=NS 5=lon 6=EW 7=spd 8=crs 9=date */
        if (tok[2][0] == 'A') {
            double lat = nmea_coord(tok[3], tok[4]);
            double lon = nmea_coord(tok[5], tok[6]);
            double knots = atof(tok[7]);
            double kmh = knots * 1.852;
            if (tok[3][0] && tok[5][0]) {
                g_gps.lat = lat;
                g_gps.lon = lon;
            }
            if (tok[8][0]) g_gps.course = atof(tok[8]);
            /* 日期时间 */
            if (strlen(tok[1]) >= 6 && strlen(tok[9]) >= 6) {
                int hh = (tok[1][0]-'0')*10 + (tok[1][1]-'0');
                int mi = (tok[1][2]-'0')*10 + (tok[1][3]-'0');
                int ss = (tok[1][4]-'0')*10 + (tok[1][5]-'0');
                int dd = (tok[9][0]-'0')*10 + (tok[9][1]-'0');
                int mo = (tok[9][2]-'0')*10 + (tok[9][3]-'0');
                int yy = (tok[9][4]-'0')*10 + (tok[9][5]-'0');
                int year = (yy >= 80) ? (1900 + yy) : (2000 + yy);
                if (hh>=0&&hh<24&&mi>=0&&mi<60&&ss>=0&&ss<60&&mo>=1&&mo<=12&&dd>=1&&dd<=31) {
                    g_gps.utc_epoch = Astro_EpochFromCivil(year, mo, dd, hh, mi, ss);
                    g_gps.time_tick = now;
                    g_gps.has_time = 1;
                }
            }
            UpdateSpeedStats(kmh, now);
        } else {
            g_gps.fix = 0;
            g_gps.speed_disp = 0.0;
            g_gps.speed_kmh = 0.0;
            s_ema_valid = 0;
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
            if (!g_gps.fix) { g_gps.last_fix_tick = now; g_gps.fix = 1; }
            /* GGA 也有时间（无日期），若尚无日期则只更新时间 */
            if (strlen(tok[1]) >= 6 && !g_gps.has_time) {
                /* 没有日期时不用 GGA 时间做绝对时间 */
            }
        } else {
            g_gps.fix = 0;
            g_gps.speed_disp = 0.0;
            g_gps.speed_kmh = 0.0;
            s_ema_valid = 0;
            s_stat_valid = 0;
        }
    }
    if (isVtg && nt >= 8) {
        /* $--VTG,course,T,speed_knots,N,speed_kmh,K,... */
        if (g_gps.fix) {
            double kmh = 0;
            if (tok[5][0]) kmh = atof(tok[5]);
            else if (tok[3][0]) kmh = atof(tok[3]) * 1.852;
            if (tok[1][0]) g_gps.course = atof(tok[1]);
            if (kmh > 0 || (tok[3][0] || tok[5][0])) {
                /* 仅当 RMC 没给到速度时用 VTG 也可，这里用 VTG 更新速度平滑 */
                g_gps.speed_kmh = kmh;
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
        (void)i;
        if (tok[2][0] == '1') g_gps.fix = 0;
    }
    if (isZda && nt >= 5) {
        /* $--ZDA,hhmmss.ss,dd,mm,yyyy,ll,ll*hh */
        if (strlen(tok[1]) >= 6) {
            int hh = (tok[1][0] - '0') * 10 + (tok[1][1] - '0');
            int mi = (tok[1][2] - '0') * 10 + (tok[1][3] - '0');
            int ss = (tok[1][4] - '0') * 10 + (tok[1][5] - '0');
            int dd = atoi(tok[2]);
            int mo = atoi(tok[3]);
            int yy = atoi(tok[4]);
            if (yy > 1900 && yy < 2200 && mo >= 1 && mo <= 12 && dd >= 1 && dd <= 31 &&
                hh >= 0 && hh < 24 && mi >= 0 && mi < 60 && ss >= 0 && ss < 60) {
                g_gps.utc_epoch = Astro_EpochFromCivil(yy, mo, dd, hh, mi, ss);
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
    wsprintfW(name, L"COM%d:", g_cfg.comport);
    h = CreateFileW(name, GENERIC_READ | GENERIC_WRITE, 0, NULL, OPEN_EXISTING, 0, NULL);
    if (h == INVALID_HANDLE_VALUE) return INVALID_HANDLE_VALUE;
    memset(&dcb, 0, sizeof(dcb));
    dcb.DCBlength = sizeof(dcb);
    if (GetCommState(h, &dcb)) {
        dcb.BaudRate = (DWORD)g_cfg.baudrate;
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
    to.ReadIntervalTimeout = 60;
    to.ReadTotalTimeoutMultiplier = 0;
    to.ReadTotalTimeoutConstant = 250;
    to.WriteTotalTimeoutMultiplier = 0;
    to.WriteTotalTimeoutConstant = 250;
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

static DWORD WINAPI GpsThreadProc(LPVOID lp)
{
    HANDLE h = INVALID_HANDLE_VALUE;
    DWORD lastTry = 0;
    (void)lp;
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
                    Lock();
                    g_gps.port_ok = 1;
                    g_gps.data_ok = 1;
                    g_gps.last_nmea_tick = 0;
                    g_gps.port_open_tick = now ? now : 1;
                    Unlock();
                }
            }
            if (h == INVALID_HANDLE_VALUE) { Sleep(300); continue; }
        }
        if (ReadFile(h, buf, sizeof(buf), &n, NULL)) {
            if (n > 0) FeedBytes(buf, n);
            NmeaLogFlush(0);
        } else {
            /* 串口异常：关闭后重开 */
            s_port_open = 0;
            Lock(); g_gps.port_ok = 0; g_gps.data_ok = 0; g_gps.fix = 0; g_gps.speed_disp = 0; g_gps.speed_kmh = 0; Unlock();
            CloseHandle(h);
            h = INVALID_HANDLE_VALUE;
            Sleep(500);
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
    g_stats.magic = STATS_MAGIC;
    g_stats.version = 1;
    memset(s_gsvView, 0, sizeof(s_gsvView));
    memset(s_gsvViewTick, 0, sizeof(s_gsvViewTick));
    s_satRawN = 0;
    s_ema_valid = 0;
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
    s_stat_valid = 0;
    s_last_stat_tick = 0;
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
    s_stat_valid = 0;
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
    if (g_gps.fix && (DWORD)(now - g_gps.last_fix_tick) > 4000) {
        g_gps.fix = 0;
        g_gps.speed_disp = 0.0;
        g_gps.speed_kmh = 0.0;
        s_ema_valid = 0;
        s_stat_valid = 0;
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
    if (g.fix && g.has_time) {
        DWORD elapsed = (GetTickCount() - g.time_tick) / 1000;
        long e = g.utc_epoch + (long)elapsed + (long)g_cfg.timezone * 3600;
        int days = (int)(e / 86400);
        long sec = e - (long)days * 86400;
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