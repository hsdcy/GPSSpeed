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
    int speed_compensation; /* 固定偏移校准：-5..+5 km/h（默认 0） */
    int speed_scale_permille; /* 比例校准千分比 900..1100（默认 1000=100.0%） */
    int stats_clear_on_boot; /* 旧选项：1 = 设备重启/重新上电后首次启动清零全部统计（默认 0；累计跨重启保留，本次行程自动归档） */
    int auto_archive;       /* F2：停车 10 分钟自动归档本次行程（默认 0 关闭） */
    int skin;               /* 1..10 */
    int theme_effect;       /* 主题效果：0 标准玻璃 / 1 霓虹辉光 / 2 极简哑光 */
    int timezone;           /* 时区偏移（小时），默认 8 */
    int splash_ms;          /* 开机画面停留毫秒 */
    int sim;                /* 1 = 模拟数据（演示/测试） */
    int nmea_log;           /* 1 = 将原始 NMEA 语句记录到 nmea.log */
    int screen_margin;      /* 屏幕安全边距（设计像素 0..60，适配大 R 角/过扫描屏） */
    int speed_limit_kmh;    /* 超速提醒阈值 km/h，0=关闭 */
    int alarm_sound;        /* 超速报警音：0=蜂鸣脉冲（默认） / 1=语音播报 / 2=关闭 */
    int filter_mode;        /* 速度滤波：0 标准 / 1 平稳 / 2 灵敏 */
    int stats_flush_ms;     /* 统计落盘间隔毫秒（默认 5000，静止时 x3；1000~60000） */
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
    double hdop;        /* GGA 水平精度因子（0=未知） */
    int over_speed;     /* 超速状态（±2 滞回 + 1 秒去抖） */
    double speed_kmh;   /* 原始 GPS 速度（未补偿） */
    double speed_disp;  /* 平滑并补偿后的显示速度 km/h */
    double course;      /* 航向 0..360 */
    int has_time;
    long utc_epoch;     /* GPS UTC 时间（1970 起整秒） */
    double utc_epoch_f; /* GPS UTC 时间（含小数秒，避免整秒显示延迟） */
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
    float max_speed;            /* 本次最高时速 km/h（含补偿，与显示一致） */
    double trip_m;              /* 本次里程（米） */
    double moving_s;            /* 本次行驶时间（秒，速度>=1km/h） */
    double total_m;             /* 累计总里程（米，跨重启保留） */
    double total_moving_s;      /* 累计总行驶时间（秒） */
    double gps_gap_s;           /* 本次 GPS 丢失累计秒数 */
    double trip_wall_s;         /* 本次有定位总历时（秒） */
    float last_trip_max_speed;  /* 上次行程最高时速 */
    double last_trip_m;         /* 上次行程里程 */
    double last_trip_moving_s;  /* 上次行程行驶时间 */
    double last_trip_wall_s;    /* 上次行程总历时 */
    double last_trip_gap_s;     /* 上次行程 GPS 丢失秒数 */
    unsigned int trip_count;    /* 已归档行程次数 */
    unsigned int gap_count;     /* 本次 GPS 丢失次数 */
    unsigned int seq;           /* 每次落盘递增序号，启动取最新有效 */
    unsigned int last_trip_epoch; /* 上次行程归档时间戳（UTC 秒，可 0） */
    unsigned long last_save_tick; /* 上次落盘时的 GetTickCount，用于检测重启 */
    unsigned int checksum;      /* FNV-1a 校验（跳过本字段） */
    unsigned int reserved[2];
} TripStats;

/* 最近行程历史（history.dat，最近 5 条，最新在前；双端同格式） */
#define HIST_MAX 5
typedef struct {
    double max_speed;   /* km/h */
    double trip_m;      /* 米 */
    double moving_s;    /* 秒 */
    double epoch;       /* UTC 秒（0 表示未知） */
} HistTrip;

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
int App_NormalizeSkin(int id);
void App_LoadConfig(void);

/* gps.c */
void Gps_Init(void);
void Gps_Start(void);
void Gps_Stop(void);
void Gps_ResetStats(void);      /* 清零全部统计（旧接口，保留兼容） */
void Gps_ResetTrip(void);       /* 只清零本次行程，保留累计 */
void Gps_ResetTotal(void);      /* 只清零累计里程/时间/行程次数/上次行程，保留本次 */
void Gps_ArchiveTrip(void);     /* 归档本次行程为“上次行程”并开始新行程 */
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