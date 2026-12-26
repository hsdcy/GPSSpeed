/* main.c - 程序入口、配置读取与路径工具 */
#include <windows.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include "gpsspeed.h"

AppConfig g_cfg;
static WCHAR s_dir[MAX_PATH];

static void App_InitDir(void)
{
    WCHAR buf[MAX_PATH];
    DWORD n = GetModuleFileNameW(NULL, buf, MAX_PATH);
    int i;
    if (n <= 0 || n >= MAX_PATH) { buf[0] = 0; n = 0; }
    for (i = (int)n - 1; i >= 0; i--) {
        if (buf[i] == L'\\' || buf[i] == L'/') { buf[i + 1] = 0; break; }
    }
    if (i < 0) { buf[0] = 0; }
    w_copy(s_dir, MAX_PATH, buf);
}

void App_MakePath(WCHAR *out, int outChars, const WCHAR *name)
{
    w_copy(out, outChars, s_dir);
    w_cat(out, outChars, name);
}

static int ReadFileText(const WCHAR *fileName, char *buf, int maxLen)
{
    WCHAR path[MAX_PATH];
    HANDLE h;
    DWORD n = 0;
    int total = 0;
    App_MakePath(path, MAX_PATH, fileName);
    h = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ | FILE_SHARE_WRITE, NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE) return -1;
    n = 0;
    if (!ReadFile(h, buf, maxLen - 1, &n, NULL)) n = 0;
    total = (int)n;
    buf[total] = 0;
    CloseHandle(h);
    return total;
}

/* 解析 "key=value" 文本中某个键的整数值；返回 1 表示找到 */
static int GetIniInt(const char *text, const char *key, int *out)
{
    const char *p = text;
    size_t klen = strlen(key);
    while (*p) {
        const char *lineEnd = strchr(p, '\n');
        const char *q;
        int len;
        if (!lineEnd) lineEnd = p + strlen(p);
        /* 跳过行首空白 */
        q = p;
        while (q < lineEnd && (*q == ' ' || *q == '\t')) q++;
        if ((size_t)(lineEnd - q) > klen && strncmp(q, key, klen) == 0) {
            const char *v = q + klen;
            while (v < lineEnd && (*v == ' ' || *v == '\t')) v++;
            if (v < lineEnd && *v == '=') {
                int val = 0, neg = 0, any = 0;
                v++;
                while (v < lineEnd && (*v == ' ' || *v == '\t')) v++;
                if (v < lineEnd && (*v == '-' || *v == '+')) { neg = (*v == '-'); v++; }
                /* 允许 "COM3" 这种写法：取其中的数字 */
                while (v < lineEnd && (*v < '0' || *v > '9')) v++;
                while (v < lineEnd && *v >= '0' && *v <= '9') { val = val * 10 + (*v - '0'); v++; any = 1; }
                if (any) {
                    *out = neg ? -val : val;
                    return 1;
                }
            }
        }
        (void)len;
        p = lineEnd;
        if (*p == '\n') p++;
    }
    return 0;
}

static void LoadConfigFile(const WCHAR *name, int isLegacyPort)
{
    char buf[4096];
    int v;
    if (ReadFileText(name, buf, sizeof(buf)) < 0) return;
    if (isLegacyPort) {
        /* 兼容 PortConfig.txt：comport=1 / baundrate=9600 */
        if (GetIniInt(buf, "comport", &v) && v >= 0 && v <= 9) g_cfg.comport = v;
        if (GetIniInt(buf, "baundrate", &v) && v > 0) g_cfg.baudrate = v;
        if (GetIniInt(buf, "baudrate", &v) && v > 0) g_cfg.baudrate = v;
        return;
    }
    if (GetIniInt(buf, "comport", &v) && v >= 0 && v <= 9) g_cfg.comport = v;
    if (GetIniInt(buf, "port", &v) && v >= 0 && v <= 9) g_cfg.comport = v;
    if (GetIniInt(buf, "baudrate", &v) && v > 0) g_cfg.baudrate = v;
    if (GetIniInt(buf, "speed_compensation", &v)) {
        if (v < -5) v = -5;
        if (v > 5) v = 5;
        g_cfg.speed_compensation = v;
    }
    if (GetIniInt(buf, "speed_scale_permille", &v)) {
        if (v < 900) v = 900;
        if (v > 1100) v = 1100;
        g_cfg.speed_scale_permille = v;
    }
    if (GetIniInt(buf, "stats_clear_on_boot", &v)) g_cfg.stats_clear_on_boot = (v != 0);
    if (GetIniInt(buf, "skin", &v)) g_cfg.skin = App_NormalizeSkin(v);
    if (GetIniInt(buf, "theme_effect", &v) && v >= 0 && v <= 2) g_cfg.theme_effect = v;
    if (GetIniInt(buf, "timezone", &v) && v >= -12 && v <= 14) g_cfg.timezone = v;
    if (GetIniInt(buf, "splash_ms", &v) && v >= 0 && v <= 20000) g_cfg.splash_ms = v;
    if (GetIniInt(buf, "sim", &v)) g_cfg.sim = (v != 0);
    if (GetIniInt(buf, "nmea_log", &v)) g_cfg.nmea_log = (v != 0);
    if (GetIniInt(buf, "screen_margin", &v) && v >= 0 && v <= 60) g_cfg.screen_margin = v;
    if (GetIniInt(buf, "speed_limit_kmh", &v) && v >= 0 && v <= 200) g_cfg.speed_limit_kmh = v;
    if (GetIniInt(buf, "alarm_sound", &v) && v >= 0 && v <= 2) g_cfg.alarm_sound = v;
    if (GetIniInt(buf, "filter_mode", &v) && v >= 0 && v <= 2) g_cfg.filter_mode = v;
    if (GetIniInt(buf, "stats_flush_ms", &v) && v >= 1000 && v <= 60000) g_cfg.stats_flush_ms = v;
    if (GetIniInt(buf, "auto_archive", &v)) g_cfg.auto_archive = (v != 0);
}

void App_LoadConfig(void)
{
    g_cfg.comport = 1;
    g_cfg.baudrate = 9600;
    g_cfg.speed_compensation = 0;
    g_cfg.speed_scale_permille = 1000;  /* 默认 100.0% 不缩放；与固定偏移一起组成 显示速度 = GPS × 比例 + 偏移 */
    g_cfg.stats_clear_on_boot = 0;   /* 默认：累计跨重启保留、本次行程自动归档；旧行为可设 1 全部清零 */
    g_cfg.skin = 1;
    g_cfg.theme_effect = 0;         /* 主题效果：0 标准玻璃（默认）/ 1 霓虹辉光 / 2 极简哑光 */
    g_cfg.timezone = 8;
    g_cfg.splash_ms = 2200;
    g_cfg.sim = 0;
    g_cfg.nmea_log = 0;
    g_cfg.screen_margin = 0;
    g_cfg.speed_limit_kmh = 0;
    g_cfg.alarm_sound = 0;          /* 默认：蜂鸣脉冲音；1=语音播报，2=关闭音频 */
    g_cfg.filter_mode = 0;
    g_cfg.stats_flush_ms = 5000;   /* 行驶时 5 秒、静止时 15 秒落盘一次，配合"无变化不写"降低闪存写入量 */
    g_cfg.auto_archive = 0;        /* 默认关闭：停车 10 分钟自动归档本次行程（F2 可选） */
    LoadConfigFile(L"PortConfig.txt", 1);   /* 兼容 PortConfig.txt 串口配置（config.ini 优先） */
    LoadConfigFile(L"config.ini", 0);
    LoadConfigFile(L"user.ini", 0);         /* 保存的皮肤等用户选择 */
}

int WINAPI WinMain(HINSTANCE hInst, HINSTANCE hPrev, LPWSTR cmdLine, int showCmd)
{
    (void)hPrev; (void)cmdLine; (void)showCmd;
    App_InitDir();
    App_LoadConfig();
    Gps_Init();
    Gps_LoadStats();
    return Ui_Run(hInst);
}

void App_SaveUserConfig(void)
{
    WCHAR path[MAX_PATH];
    HANDLE h;
    char buf[64];
    DWORD n = 0;
    int len;
    sprintf(buf, "[user]\r\nskin=%d\r\n", g_cfg.skin);
    len = (int)strlen(buf);
    App_MakePath(path, MAX_PATH, L"user.ini");
    h = CreateFileW(path, GENERIC_WRITE, 0, NULL, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h != INVALID_HANDLE_VALUE) {
        WriteFile(h, buf, (DWORD)len, &n, NULL);
        CloseHandle(h);
    }
}
