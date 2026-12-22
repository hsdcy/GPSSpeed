/* gpsspeed.h - GPS 测速（WinCE 6.0 重制版）公共定义 */
#ifndef GPSSPEED_H
#define GPSSPEED_H

#include <windows.h>

#define APP_W 800
#define APP_H 480

/* ---------- 配置 ---------- */
typedef struct {
    int comport;            /* COM1 -> 1 */
    int baudrate;           /* 9600 */
    int speed_compensation; /* km/h 校准偏移（默认 0，不补偿） */
    int stats_clear_on_boot; /* 1 = 设备重启/重新上电后首次启动清零统计（默认 1，可在 config.ini 设为 0 保留） */
    int skin;               /* 1..8 */
    int timezone;           /* 时区偏移（小时），默认 8 */
    int splash_ms;          /* 开机画面停留毫秒 */
    int sim;                /* 1 = 模拟数据（演示/测试） */
    int nmea_log;           /* 1 = 将原始 NMEA 语句记录到 nmea.log */
    int screen_margin;      /* 屏幕安全边距（设计像素 0..60，适配大 R 角/过扫描屏） */
} AppConfig;

/* ---------- GPS 状态 ---------- */
typedef struct {
    int port_ok;        /* 串口已打开 */
    int data_ok;        /* 串口打开后 5 秒内收到过有效 NMEA 语句 */
    int fix;            /* 最近 4 秒内有有效定位 */
    int sats_view;      /* 可见卫星数 */
    int sats_used;      /* 参与定位卫星数 */
    double lat;         /* 度，北正南负 */
    double lon;         /* 度，东正西负 */
    double alt_m;       /* 海拔（米） */
    double speed_kmh;   /* 原始 GPS 速度（未补偿） */
    double speed_disp;  /* 平滑并补偿后的显示速度 km/h */
    double course;      /* 航向 0..360 */
    int has_time;
    long utc_epoch;     /* GPS UTC 时间（1970 起秒） */
    DWORD time_tick;    /* 收到该时间的 GetTickCount */
    DWORD last_fix_tick;
    DWORD last_nmea_tick;  /* 最近一次解析到有效 NMEA 语句的 GetTickCount */
    DWORD port_open_tick;  /* 最近一次打开串口成功的 GetTickCount */
} GpsState;

/* ---------- 卫星列表（GSV 解析，供“在轨卫星/搜星”页读取） ---------- */
#define SAT_MAX 32
typedef struct {
    char sys;              /* 'G' GPS / 'B' 北斗 / 'R' GLONASS / 'E' Galileo / 'Q' QZSS */
    unsigned char prn;
    unsigned char snr;
    unsigned char reserved;
    unsigned long tick;
} SatItem;
int Gps_GetSats(SatItem *out, int max);   /* 返回按信噪比降序、8 秒内有效的卫星 */

/* ---------- 统计 ---------- */
typedef struct {
    unsigned int magic;
    unsigned int version;
    float max_speed;        /* km/h（含补偿，与显示一致） */
    double trip_m;          /* 累计里程（米） */
    double moving_s;        /* 行驶时间（秒） */
    unsigned int reserved[4];
} TripStats;

extern AppConfig g_cfg;
extern GpsState g_gps;
extern TripStats g_stats;


/* 轻量宽字符工具（不依赖 coredll 的 lstrcpynW/lstrlenW 等导出） */
static int w_len(const wchar_t *s) { int n = 0; while (s && s[n]) n++; return n; }
static void w_copy(wchar_t *d, int cap, const wchar_t *s)
{
    int i = 0;
    if (!d || cap <= 0) return;
    if (s) { for (; i < cap - 1 && s[i]; i++) d[i] = s[i]; }
    d[i] = 0;
}
static void w_cat(wchar_t *d, int cap, const wchar_t *s)
{
    int n = w_len(d), i = 0;
    if (!d || cap <= 0) return;
    for (; n < cap - 1 && s && s[i]; i++) d[n++] = s[i];
    if (n < cap) d[n] = 0;
}

/* main.c: 拼接 exe 所在目录下的文件完整路径 */
void App_MakePath(WCHAR *out, int outChars, const WCHAR *name);
void App_SaveUserConfig(void);
void App_LoadConfig(void);

/* gps.c */
void Gps_Init(void);
void Gps_Start(void);
void Gps_Stop(void);
void Gps_ResetStats(void);
void Gps_SaveStats(void);
void Gps_LoadStats(void);
void Gps_Tick(void);            /* 由 UI 定时器调用：维护 fix 超时等 */
void Gps_Snapshot(GpsState *g, TripStats *s);
double Gps_DisplaySpeed(void);  /* 已补偿并平滑后的显示速度 km/h */
void Gps_DisplayTime(SYSTEMTIME *st);

/* astro.c */
int  Astro_Weekday(int y, int m, int d);           /* 0=周日 */
int  Astro_DaysFromCivil(int y, int m, int d);
void Astro_CivilFromDays(int z, int *y, int *m, int *d);
long Astro_EpochFromCivil(int y, int m, int d, int hh, int mm, int ss);
int  Astro_SolarToLunar(int y, int m, int d, int *ly, int *lm, int *ld, int *leap);
const wchar_t *Astro_SolarTermName(int y, int m, int d);
int  Astro_TermDay(int year, int n); /* n=0..23 小寒..冬至，返回当月公历日 */
const wchar_t *Astro_Constellation(int m, int d);

/* ui.c */
int  Ui_Run(HINSTANCE hInst);
void Ui_RequestExit(void);

#endif