/* main.c - 设置程序 CarEntry（WinCE 6.0 / ARMv4T 基线 / 800x480）
   功能：车机界面入口（首页）、硬件信息检测、内置文件管理器（浏览/运行/查看/删除/复制/粘贴/新建/重命名/属性）、
   GNSS 检测（端口检测 + 卫星状态）、NMEA 日志、启动 GPS 测速。
   抗锯齿点阵文字来自配套 font.dat（与 GPS 测速同一套自渲染字体方案）。 */
#include <windows.h>
#include <stdlib.h>
#include <time.h>
#include <string.h>
#include <stdio.h>
#include <math.h>
#include <mmsystem.h>

#define APP_W 800
#define APP_H 480

/* ---------------- 配色（星夜蓝夜间风格） ---------------- */
#define C_BG       RGB(5, 11, 21)
#define C_PANEL    RGB(10, 22, 38)
#define C_ROW      RGB(9, 19, 33)
#define C_BTN      RGB(13, 27, 44)
#define C_BTNHI    RGB(17, 42, 64)
#define C_FRAME    RGB(42, 84, 120)
#define C_FRAME_D  RGB(26, 48, 70)
#define C_ACCENT   RGB(0, 200, 219)
#define C_ACC_DIM  RGB(0, 118, 134)
#define C_TEXT     RGB(232, 240, 248)
#define C_SUB      RGB(150, 176, 214)
#define C_LABEL    RGB(84, 126, 162)
#define C_YEL      RGB(244, 202, 64)
#define C_GREEN    RGB(72, 208, 128)
#define C_RED      RGB(240, 84, 84)
#define C_LINE     RGB(24, 44, 64)

/* 主题效果：0 标准玻璃 / 1 霓虹辉光 / 2 极简哑光（全局，启动时读 config.ini theme_effect） */
static int s_themeEffect = 0;

/* ---------------- 页面 ---------------- */
#define PAGE_HOME  0
#define PAGE_HW    1
#define PAGE_FILES 2
#define PAGE_TEXT  3
#define PAGE_GPS   4
#define PAGE_SAT   5
#define PAGE_CPU   6
#define PAGE_ABOUT 7
#define PAGE_NMEA  8
#define PAGE_STATS 9
#define PAGE_ADV   10

#define APP_VERSION L"v2.3.4"

#define TIMER_ID   1
#define TIMER_MS   250

/* 轻量宽字符工具 */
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
    if (i < 0) buf[0] = 0;
    w_copy(s_dir, MAX_PATH, buf);
}
static void App_MakePath(WCHAR *out, int outChars, const WCHAR *name)
{
    w_copy(out, outChars, s_dir);
    w_cat(out, outChars, name);
}

static BYTE *ReadWholeFile(const WCHAR *path, DWORD *outSize, DWORD maxBytes)
{
    HANDLE h;
    DWORD size, n = 0;
    BYTE *buf;
    h = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ, NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE) return NULL;
    size = GetFileSize(h, NULL);
    if (size == 0 || size == 0xFFFFFFFF) { CloseHandle(h); return NULL; }
    if (maxBytes && size > maxBytes) size = maxBytes;
    buf = (BYTE *)malloc(size + 1);
    if (!buf) { CloseHandle(h); return NULL; }
    if (!ReadFile(h, buf, size, &n, NULL) || n == 0) {
        free(buf); CloseHandle(h); return NULL;
    }
    buf[n] = 0;
    CloseHandle(h);
    if (outSize) *outSize = n;
    return buf;
}

/* ================ 抗锯齿点阵文字（font.dat） ================ */
#define AA_NFONT 10
typedef struct {
    unsigned short cp;
    short adv8;
    short left, top;
    unsigned char w, h;
    const unsigned char *alpha;
} AAGlyph;
typedef struct {
    int n;
    AAGlyph *g;
    short asc, desc;
} AAFont;
static AAFont s_aaf[AA_NFONT];
static unsigned char *s_aafBuf = 0;
static void *s_backBits = 0;
static int s_aaReady = 0;
static HWND s_hwnd = 0;
static HWND s_taskbar = 0;
static HDC s_dcBack = 0;
static HBITMAP s_bmBack = 0, s_bmBackOld = 0;
static int s_backValid = 0;

static unsigned short aa_rd16(const unsigned char *p) { return (unsigned short)(p[0] | ((unsigned short)p[1] << 8)); }
static short aa_rds16(const unsigned char *p) { return (short)aa_rd16(p); }
static void FreeAAText(void);

/* 严格校验字库文件：任一字体损坏/缺失都整体放弃并回退 GDI，避免部分文字空白 */
static int LoadAAText(void)
{
    WCHAR path[MAX_PATH];
    DWORD sz = 0;
    unsigned char *buf;
    const unsigned char *p, *end;
    int i, nf, fail = 0;
    App_MakePath(path, MAX_PATH, L"entry_font.dat");
    buf = (unsigned char *)ReadWholeFile(path, &sz, 0);
    if (!buf || sz < 10 || memcmp(buf, "AAFN", 4) != 0) { if (buf) free(buf); return 0; }
    nf = aa_rd16(buf + 6);
    p = buf + 8; end = buf + sz;
    if (nf > AA_NFONT || nf < AA_NFONT) { free(buf); return 0; }
    s_aafBuf = buf;
    for (i = 0; i < nf && !fail; i++) {
        AAFont *f = &s_aaf[i];
        int ng, k;
        if (p + 8 > end) { fail = 1; break; }
        f->asc = aa_rds16(p + 2); f->desc = aa_rds16(p + 4); ng = aa_rd16(p + 6); p += 8;
        f->n = 0;
        f->g = (AAGlyph *)malloc(sizeof(AAGlyph) * (ng > 0 ? ng : 1));
        if (!f->g) { fail = 1; break; }
        for (k = 0; k < ng; k++) {
            AAGlyph *g = &f->g[k];
            if (p + 10 > end) { fail = 1; break; }
            g->cp = aa_rd16(p); g->adv8 = aa_rds16(p + 2);
            g->left = aa_rds16(p + 4); g->top = aa_rds16(p + 6);
            g->w = p[8]; g->h = p[9]; p += 10;
            if ((DWORD)g->w * (DWORD)g->h > (DWORD)(end - p)) { fail = 1; break; }
            g->alpha = p; p += (DWORD)g->w * (DWORD)g->h;
            f->n = k + 1;
        }
    }
    if (fail || i < nf) { FreeAAText(); return 0; }
    s_aaReady = 1;
    return 1;
}

static void FreeAAText(void)
{
    int i;
    for (i = 0; i < AA_NFONT; i++) { if (s_aaf[i].g) { free(s_aaf[i].g); s_aaf[i].g = 0; } s_aaf[i].n = 0; }
    if (s_aafBuf) { free(s_aafBuf); s_aafBuf = 0; }
    s_aaReady = 0;
}

static const AAGlyph *AA_Find(int id, unsigned short cp)
{
    int k;
    AAFont *f = &s_aaf[id];
    for (k = 0; k < f->n; k++) if (f->g[k].cp == cp) return &f->g[k];
    return 0;
}

static int AA_Width8(int id, const wchar_t *s)
{
    int w8 = 0;
    while (*s) {
        const AAGlyph *g = AA_Find(id, (unsigned short)*s);
        w8 += g ? g->adv8 : (s_aaf[id].asc * 96);
        s++;
    }
    return w8;
}

static int AA_InkBox(int id, const wchar_t *s, int *outTop, int *outBot)
{
    int top = 32767, bot = -32768, any = 0;
    while (*s) {
        const AAGlyph *g = AA_Find(id, (unsigned short)*s);
        if (g && g->w && g->h) {
            if (g->top < top) top = g->top;
            if (g->top + g->h > bot) bot = g->top + g->h;
            any = 1;
        }
        s++;
    }
    if (!any) return 0;
    *outTop = top; *outBot = bot;
    return 1;
}

static int AA_CenterBase(int id, const wchar_t *s, int cy)
{
    int top, bot;
    AAFont *f = &s_aaf[id];
    if (AA_InkBox(id, s, &top, &bot)) return cy - (top + bot) / 2;
    return cy + (f->asc - f->desc) / 2;
}

static void AA_BlendGlyph(int gx, int gy, const AAGlyph *g, COLORREF col)
{
    int x0, x1, y0, y1, x, y;
    int r = GetRValue(col), gc = GetGValue(col), b = GetBValue(col);
    unsigned char *base;
    if (!s_backBits) return;
    base = (unsigned char *)s_backBits;
    x0 = gx < 0 ? -gx : 0;
    y0 = gy < 0 ? -gy : 0;
    x1 = (gx + (int)g->w > APP_W) ? APP_W - gx : (int)g->w;
    y1 = (gy + (int)g->h > APP_H) ? APP_H - gy : (int)g->h;
    for (y = y0; y < y1; y++) {
        unsigned char *d = base + (DWORD)(gy + y) * (DWORD)(APP_W * 4) + (DWORD)(gx + x0) * 4;
        const unsigned char *a = g->alpha + (DWORD)y * g->w + x0;
        for (x = x0; x < x1; x++) {
            unsigned av = *a++;
            if (av == 255) { d[0] = (unsigned char)b; d[1] = (unsigned char)gc; d[2] = (unsigned char)r; d[3] = 255; }
            else if (av) {
                int ia = 255 - (int)av;
                d[0] = (unsigned char)(((int)d[0] * ia + b * (int)av + 127) / 255);
                d[1] = (unsigned char)(((int)d[1] * ia + gc * (int)av + 127) / 255);
                d[2] = (unsigned char)(((int)d[2] * ia + r * (int)av + 127) / 255);
                d[3] = 255;
            }
            d += 4;
        }
    }
}

static void AA_DrawBase(int id, const wchar_t *s, int x8, int baseY, COLORREF col)
{
    while (*s) {
        const AAGlyph *g = AA_Find(id, (unsigned short)*s);
        if (g) {
            if (g->w && g->h) AA_BlendGlyph(((x8 + 128) >> 8) + g->left, baseY + g->top, g, col);
            x8 += g->adv8;
        } else {
            x8 += 15 * 128;
        }
        s++;
    }
}

/* 文字句柄 -> 字体 id */
static HFONT s_fTitle = 0, s_fBig = 0, s_fHead = 0, s_fBody = 0, s_fSmall = 0;
static HFONT s_fClock = 0, s_fNum24 = 0, s_fNum22 = 0, s_fNum18 = 0, s_fText = 0;

static int FontId(HFONT f)
{
    if (!f) return -1;
    if (f == s_fTitle) return 0;
    if (f == s_fBig) return 1;
    if (f == s_fHead) return 2;
    if (f == s_fBody) return 3;
    if (f == s_fSmall) return 4;
    if (f == s_fClock) return 5;
    if (f == s_fNum24) return 6;
    if (f == s_fNum22) return 7;
    if (f == s_fNum18) return 8;
    if (f == s_fText) return 9;
    return -1;
}

static void DrawCentered(HDC dc, HFONT f, const wchar_t *s, int cx, int cy, COLORREF color)
{
    int id;
    SIZE sz;
    int len;
    HFONT of;
    if (!s || !s[0]) return;
    id = (s_aaReady && dc == s_dcBack && s_backBits) ? FontId(f) : -1;
    if (id >= 0) {
        AA_DrawBase(id, s, cx * 256 - AA_Width8(id, s) / 2, AA_CenterBase(id, s, cy), color);
        return;
    }
    if (!f) return;
    len = w_len(s);
    of = (HFONT)SelectObject(dc, f);
    SetTextColor(dc, color);
    SetBkMode(dc, TRANSPARENT);
    GetTextExtentExPointW(dc, s, len, 0, NULL, NULL, &sz);
    ExtTextOutW(dc, cx - sz.cx / 2, cy - sz.cy / 2, 0, NULL, s, len, NULL);
    SelectObject(dc, of);
}

static void DrawTextLeft(HDC dc, HFONT f, const wchar_t *s, int x, int cy, COLORREF color)
{
    int id;
    SIZE sz;
    int len;
    HFONT of;
    if (!s || !s[0]) return;
    id = (s_aaReady && dc == s_dcBack && s_backBits) ? FontId(f) : -1;
    if (id >= 0) { AA_DrawBase(id, s, x * 256, AA_CenterBase(id, s, cy), color); return; }
    if (!f) return;
    len = w_len(s);
    of = (HFONT)SelectObject(dc, f);
    SetTextColor(dc, color);
    SetBkMode(dc, TRANSPARENT);
    GetTextExtentExPointW(dc, s, len, 0, NULL, NULL, &sz);
    ExtTextOutW(dc, x, cy - sz.cy / 2, 0, NULL, s, len, NULL);
    SelectObject(dc, of);
}

static void DrawTextRight(HDC dc, HFONT f, const wchar_t *s, int xr, int cy, COLORREF color)
{
    int id;
    SIZE sz;
    int len;
    HFONT of;
    if (!s || !s[0]) return;
    id = (s_aaReady && dc == s_dcBack && s_backBits) ? FontId(f) : -1;
    if (id >= 0) { AA_DrawBase(id, s, xr * 256 - AA_Width8(id, s), AA_CenterBase(id, s, cy), color); return; }
    if (!f) return;
    len = w_len(s);
    of = (HFONT)SelectObject(dc, f);
    SetTextColor(dc, color);
    SetBkMode(dc, TRANSPARENT);
    GetTextExtentExPointW(dc, s, len, 0, NULL, NULL, &sz);
    ExtTextOutW(dc, xr - sz.cx, cy - sz.cy / 2, 0, NULL, s, len, NULL);
    SelectObject(dc, of);
}

/* 超宽时截断并追加省略号 */
static void Ellipsize(int id, const WCHAR *s, int maxWpx, WCHAR *out, int cap)
{
    int maxW8 = maxWpx * 256, w8 = 0, n = 0;
    const WCHAR *p = s;
    WCHAR tmp[2];
    out[0] = 0;
    if (!s || !s[0] || cap < 2) return;
    if (id < 0 || id >= AA_NFONT || !s_aaf[id].g) { w_copy(out, cap, s); return; }
    while (*p && n < cap - 2) {
        const AAGlyph *g;
        tmp[0] = *p; tmp[1] = 0;
        g = AA_Find(id, (unsigned short)*p);
        w8 += g ? g->adv8 : (s_aaf[id].asc * 96);
        if (w8 > maxW8 - 256 * 16) break;  /* 预留省略号宽度 */
        out[n++] = *p++;
    }
    out[n] = 0;
    if (*p) { out[n++] = 0x2026; out[n] = 0; }
}
static void DrawTextLeftTrunc(HDC dc, HFONT f, const WCHAR *s, int x, int cy, int maxW, COLORREF color)
{
    WCHAR tmp[192];
    int id = FontId(f);
    if (id < 0 || id >= AA_NFONT || !s_aaf[id].g) { DrawTextLeft(dc, f, s, x, cy, color); return; }
    Ellipsize(id, s, maxW, tmp, 192);
    DrawTextLeft(dc, f, tmp, x, cy, color);
}
static void DrawTextRightTrunc(HDC dc, HFONT f, const WCHAR *s, int xr, int cy, int maxW, COLORREF color)
{
    WCHAR tmp[192];
    int id = FontId(f);
    if (id < 0 || id >= AA_NFONT || !s_aaf[id].g) { DrawTextRight(dc, f, s, xr, cy, color); return; }
    Ellipsize(id, s, maxW, tmp, 192);
    DrawTextRight(dc, f, tmp, xr, cy, color);
}

/* ---------------- GDI 基础绘制（画刷/画笔缓存，避免刷新时反复创建销毁 GDI 对象） ---------------- */
#define GDI_CACHE_N 16
static struct { int used; COLORREF c; HBRUSH h; } s_brCache[GDI_CACHE_N];
static struct { int used; COLORREF c; int w; HPEN h; } s_penCache[GDI_CACHE_N];
static int s_brRR = 0, s_penRR = 0;

static HBRUSH GetBrushC(COLORREF c)
{
    int i, slot = -1;
    for (i = 0; i < GDI_CACHE_N; i++) {
        if (s_brCache[i].used && s_brCache[i].c == c) return s_brCache[i].h;
        if (!s_brCache[i].used && slot < 0) slot = i;
    }
    if (slot < 0) {
        slot = s_brRR; s_brRR = (s_brRR + 1) % GDI_CACHE_N;
        if (s_brCache[slot].used) { DeleteObject(s_brCache[slot].h); s_brCache[slot].used = 0; }
    }
    s_brCache[slot].used = 1; s_brCache[slot].c = c; s_brCache[slot].h = CreateSolidBrush(c);
    return s_brCache[slot].h;
}
static HPEN GetPenC(COLORREF c, int w)
{
    int i, slot = -1;
    for (i = 0; i < GDI_CACHE_N; i++) {
        if (s_penCache[i].used && s_penCache[i].c == c && s_penCache[i].w == w) return s_penCache[i].h;
        if (!s_penCache[i].used && slot < 0) slot = i;
    }
    if (slot < 0) {
        slot = s_penRR; s_penRR = (s_penRR + 1) % GDI_CACHE_N;
        if (s_penCache[slot].used) { DeleteObject(s_penCache[slot].h); s_penCache[slot].used = 0; }
    }
    s_penCache[slot].used = 1; s_penCache[slot].c = c; s_penCache[slot].w = w; s_penCache[slot].h = CreatePen(PS_SOLID, w, c);
    return s_penCache[slot].h;
}
static void ClearGdiCache(void)
{
    int i;
    for (i = 0; i < GDI_CACHE_N; i++) {
        if (s_brCache[i].used) { DeleteObject(s_brCache[i].h); s_brCache[i].used = 0; }
        if (s_penCache[i].used) { DeleteObject(s_penCache[i].h); s_penCache[i].used = 0; }
    }
}

static void FillR(HDC dc, int l, int t, int r, int b, COLORREF c)
{
    RECT rc;
    rc.left = l; rc.top = t; rc.right = r; rc.bottom = b;
    FillRect(dc, &rc, GetBrushC(c));
}
static void RoundBox(HDC dc, int l, int t, int r, int b, int rad, COLORREF fill, COLORREF frame, int fw)
{
    HGDIOBJ ob = SelectObject(dc, GetBrushC(fill)), op = SelectObject(dc, GetPenC(frame, fw));
    RoundRect(dc, l, t, r, b, rad, rad);
    SelectObject(dc, ob); SelectObject(dc, op);
}
static void DrawHLine(HDC dc, int l, int r, int y, COLORREF c)
{
    FillR(dc, l, y, r, y + 1, c);
}
static void DrawLineC(HDC dc, int x1, int y1, int x2, int y2, int w, COLORREF c)
{
    HGDIOBJ op = SelectObject(dc, GetPenC(c, w));
    MoveToEx(dc, x1, y1, NULL);
    LineTo(dc, x2, y2);
    SelectObject(dc, op);
}

/* ---------------- 胶囊玻璃控件（与 WinCE 主界面 / Android 设置页同一套玻璃语言） ----------------
   设置程序的后缓冲是 32 位 DIB（s_backBits，BGRA）。胶囊 = 圆角半径取高度的一半，其有向距离场
   可解析化简：直段只需 |dy|，仅左右半圆端帽需要一次整数开方。全程用 1/2 像素定点整数（ARMv4T
   无 FPU，软浮点每次运算都是库调用会拖慢整页重绘）；单次逐像素扫描内完成 柔光/填充/主边框/内描边。 */
static int ISqrt16(int v)   /* 返回 sqrt(v)*16（整数开方，v <= ~1e6） */
{
    unsigned int x = (unsigned int)v << 8;
    unsigned int r = 0, b = 1u << 30;
    while (b > x) b >>= 2;
    while (b) {
        if (x >= r + b) { x -= r + b; r = (r >> 1) + b; }
        else r >>= 1;
        b >>= 2;
    }
    return (int)r;
}

static void PillBlendLocal(int *rr, int *gg, int *bb, int r, int g, int b, int cov160, int alpha)
{
    int a, ia;
    if (cov160 <= 0) return;
    if (cov160 > 160) cov160 = 160;
    a = (cov160 * alpha + 80) / 160;
    if (a <= 0) return;
    ia = 255 - a;
    *rr = (*rr * ia + r * a + 127) / 255;
    *gg = (*gg * ia + g * a + 127) / 255;
    *bb = (*bb * ia + b * a + 127) / 255;
}

static void GlassLineAlpha(double x1, double y1, double x2, double y2, double width, COLORREF color, int alpha)
{
    double hw = width * 0.5;
    double dx = x2 - x1, dy = y2 - y1, len2 = dx * dx + dy * dy;
    int m = (int)hw + 2;
    int minx = (int)((x1 < x2 ? x1 : x2) - m), maxx = (int)((x1 > x2 ? x1 : x2) + m);
    int miny = (int)((y1 < y2 ? y1 : y2) - m), maxy = (int)((y1 > y2 ? y1 : y2) + m);
    int x, y, cr = GetRValue(color), cg = GetGValue(color), cb = GetBValue(color);
    if (minx < 0) minx = 0;
    if (maxx >= APP_W) maxx = APP_W - 1;
    if (miny < 0) miny = 0;
    if (maxy >= APP_H) maxy = APP_H - 1;
    for (y = miny; y <= maxy; y++) {
        for (x = minx; x <= maxx; x++) {
            double px = x + 0.5 - x1, py = y + 0.5 - y1;
            double tt = len2 > 0.0 ? (px * dx + py * dy) / len2 : 0.0;
            double qx, qy, cov;
            if (tt < 0.0) tt = 0.0;
            if (tt > 1.0) tt = 1.0;
            qx = px - tt * dx; qy = py - tt * dy;
            cov = hw + 0.5 - sqrt(qx * qx + qy * qy);
            if (cov > 0.0) {
                unsigned char *d;
                int a, ia;
                if (cov > 1.0) cov = 1.0;
                a = (int)(cov * alpha + 0.5);
                if (a <= 0) continue;
                d = (unsigned char *)s_backBits + (DWORD)y * (DWORD)(APP_W * 4) + (DWORD)x * 4;
                if (a >= 255) { d[0] = (unsigned char)cb; d[1] = (unsigned char)cg; d[2] = (unsigned char)cr; d[3] = 255; }
                else {
                    ia = 255 - a;
                    d[0] = (unsigned char)(((int)d[0] * ia + cb * a + 127) / 255);
                    d[1] = (unsigned char)(((int)d[1] * ia + cg * a + 127) / 255);
                    d[2] = (unsigned char)(((int)d[2] * ia + cr * a + 127) / 255);
                    d[3] = 255;
                }
            }
        }
    }
}

/* 胶囊玻璃底框：圆角 = 高度的一半（l..r / t..b 为外接矩形；整数定点，像素中心 2x+1）
   三档主题效果（s_themeEffect）：0 标准玻璃 / 1 霓虹辉光 / 2 极简哑光；禁用/弱化态保持标准低饱和。 */
static void DrawGlassPill(HDC dc, int l, int t, int r, int b, COLORREF accent, int fillA, int glowA, int borderA, int innerA, int hiA)
{
    int cx2 = l + r, cy2 = t + b;          /* 2*cx / 2*cy */
    int hw2 = r - l, hh2 = b - t;          /* 2*hw / 2*hh */
    int capx = hw2 - hh2;                  /* 2*(hw-hh) 直段半长 */
    int emp = (r - l) * 28 / 100;
    int x, y, minx, maxx, miny, maxy, pad;
    int cr = GetRValue(accent), cg = GetGValue(accent), cb = GetBValue(accent);
    int eff = s_themeEffect;
    int muted = (borderA <= 140);
    int neon, matte;
    if (eff == 0 || muted) eff = 0;
    neon = (eff == 1);
    matte = (eff == 2);
    if (emp > 22) emp = 22;
    if (emp < 4) emp = 4;
    if (dc != s_dcBack || !s_backBits) {
        RoundBox(dc, l, t, r, b, (hh2 + 1) / 2, accent, accent, 1);
        return;
    }
    pad = neon ? 9 : 4;
    minx = l - pad; maxx = r + pad; miny = t - pad; maxy = b + pad;
    if (minx < 0) minx = 0;
    if (maxx >= APP_W) maxx = APP_W - 1;
    if (miny < 0) miny = 0;
    if (maxy >= APP_H) maxy = APP_H - 1;
    for (y = miny; y <= maxy; y++) {
        unsigned char *row = (unsigned char *)s_backBits + (DWORD)y * (DWORD)(APP_W * 4);
        int ay = 2 * y + 1 - cy2;
        if (ay < 0) ay = -ay;
        for (x = minx; x <= maxx; x++) {
            int ax = 2 * x + 1 - cx2;
            int qx, D, ad, di, rr, gg, bb;
            if (ax < 0) ax = -ax;
            qx = ax - capx;
            if (qx <= 0) D = (ay - hh2) << 5;                                   /* 直段：距上下边 */
            else D = (ISqrt16(qx * qx + ay * ay) << 1) - (hh2 << 5);            /* 端帽：到圆心距离（1/32 px） */
            if (neon ? (D > 720) : (D > 440)) continue;
            ad = D < 0 ? -D : D;
            rr = row[x * 4 + 2]; gg = row[x * 4 + 1]; bb = row[x * 4];
            if (neon) {
                int fa = fillA + 12; if (fa > 120) fa = 120;
                int ba = borderA + 40; if (ba > 255) ba = 255;
                int ia = innerA + 70; if (ia > 255) ia = 255;
                if (720 - ad > 0) PillBlendLocal(&rr, &gg, &bb, cr, cg, cb, (720 - ad) / 4, glowA * 2);  /* 外层宽辉光 */
                if (440 - ad > 0) PillBlendLocal(&rr, &gg, &bb, cr, cg, cb, 440 - ad, glowA * 2 + 10);  /* 近圈强辉光 */
                if (80 - D > 0) PillBlendLocal(&rr, &gg, &bb, cr, cg, cb, 80 - D, fa);
                if (224 - ad > 0) PillBlendLocal(&rr, &gg, &bb, cr, cg, cb, 224 - ad, ba);             /* 加粗主边框 1.8 */
                di = D + 112; if (di < 0) di = -di;
                if (176 - di > 0) PillBlendLocal(&rr, &gg, &bb, cr, cg, cb, 176 - di, ia);            /* 内描边 1.0 */
            } else if (matte) {
                int fa = fillA + 26; if (fa > 120) fa = 120;
                int ba = borderA > 170 ? 170 : borderA;
                if (80 - D > 0) PillBlendLocal(&rr, &gg, &bb, cr, cg, cb, 80 - D, fa);
                if (176 - ad > 0) PillBlendLocal(&rr, &gg, &bb, cr, cg, cb, 176 - ad, ba);
            } else {
                if (440 - ad > 0) PillBlendLocal(&rr, &gg, &bb, cr, cg, cb, 440 - ad, glowA);          /* 外圈柔光 4.5 */
                if (80 - D > 0) PillBlendLocal(&rr, &gg, &bb, cr, cg, cb, 80 - D, fillA);              /* 半透明主题填充 */
                if (176 - ad > 0) PillBlendLocal(&rr, &gg, &bb, cr, cg, cb, 176 - ad, borderA);        /* 主边框 1.2 */
                di = D + 112;   /* 内缩 3.5px = 112/32 */
                if (di < 0) di = -di;
                if (144 - di > 0) PillBlendLocal(&rr, &gg, &bb, cr, cg, cb, 144 - di, innerA);        /* 内描边 0.8（内缩 3.5） */
            }
            row[x * 4 + 2] = (unsigned char)rr; row[x * 4 + 1] = (unsigned char)gg; row[x * 4] = (unsigned char)bb; row[x * 4 + 3] = 255;
        }
    }
    if (neon) {
        int ha = hiA + 80; if (ha > 255) ha = 255;
        int hb = hiA + 30; if (hb > 255) hb = 255;
        GlassLineAlpha(cx2 / 2.0 - hw2 / 2.0 + emp, cy2 / 2.0 - hh2 / 2.0 + 1.8,
                       cx2 / 2.0 + hw2 / 2.0 - emp, cy2 / 2.0 - hh2 / 2.0 + 1.8, 1.4, accent, ha);    /* 加强顶部高光 */
        GlassLineAlpha(cx2 / 2.0 - hw2 / 2.0 + emp + 6, cy2 / 2.0 - hh2 / 2.0 + 4.2,
                       cx2 / 2.0 + hw2 / 2.0 - emp - 6, cy2 / 2.0 - hh2 / 2.0 + 4.2, 0.7, accent, hb); /* 第二道霓虹细高光 */
    } else if (!matte) {
        GlassLineAlpha(cx2 / 2.0 - hw2 / 2.0 + emp, cy2 / 2.0 - hh2 / 2.0 + 1.8,
                       cx2 / 2.0 + hw2 / 2.0 - emp, cy2 / 2.0 - hh2 / 2.0 + 1.8, 1.0, accent, hiA);   /* 顶部高光 */
    }
}

/* ---------------- 矢量小图标 ----------------
   与 Android EntryView.iconChip / iconSignal / iconTune / iconFolder / iconStats / iconInfo
   同一套几何与配色（C_ACCENT 青 / C_YEL 黄 / C_GREEN 绿 / C_SUB 灰蓝），双端设置页视觉统一。 */
static void IconChip(HDC dc, int cx, int cy, COLORREF c)
{
    /* 硬件信息：圆角芯片外框 + 内方框 + 四边各 5 根引脚（与 Android iconChip 同几何） */
    int k;
    RoundBox(dc, cx - 20, cy - 20, cx + 20, cy + 20, 6, RGB(11, 29, 47), c, 2);
    DrawLineC(dc, cx - 8, cy - 8, cx + 8, cy - 8, 2, c);
    DrawLineC(dc, cx + 8, cy - 8, cx + 8, cy + 8, 2, c);
    DrawLineC(dc, cx + 8, cy + 8, cx - 8, cy + 8, 2, c);
    DrawLineC(dc, cx - 8, cy + 8, cx - 8, cy - 8, 2, c);
    for (k = -2; k <= 2; k++) {
        int o = k * 8;
        DrawLineC(dc, cx + o, cy - 28, cx + o, cy - 20, 2, c);
        DrawLineC(dc, cx + o, cy + 20, cx + o, cy + 28, 2, c);
        DrawLineC(dc, cx - 28, cy + o, cx - 20, cy + o, 2, c);
        DrawLineC(dc, cx + 20, cy + o, cx + 28, cy + o, 2, c);
    }
}
static void IconFolder(HDC dc, int cx, int cy, COLORREF c)
{
    /* 文件管理：2px 黄色线框文件夹 + 左上标签（与其余线框图标及 Android iconFolder 统一） */
    HGDIOBJ op = SelectObject(dc, GetPenC(c, 2));
    HGDIOBJ ob = SelectObject(dc, GetStockObject(NULL_BRUSH));
    RoundRect(dc, cx - 25, cy - 11, cx + 25, cy + 18, 10, 10);
    MoveToEx(dc, cx - 25, cy - 11, NULL);
    LineTo(dc, cx - 25, cy - 19);
    LineTo(dc, cx - 11, cy - 19);
    LineTo(dc, cx - 5, cy - 11);
    SelectObject(dc, ob);
    SelectObject(dc, op);
}
static void IconPower(HDC dc, int cx, int cy, COLORREF c)
{
    HGDIOBJ op = SelectObject(dc, GetPenC(c, 4));
    HGDIOBJ ob = SelectObject(dc, GetStockObject(NULL_BRUSH));
    Ellipse(dc, cx - 22, cy - 16, cx + 22, cy + 28);
    SelectObject(dc, ob);
    MoveToEx(dc, cx, cy - 30, NULL);
    LineTo(dc, cx, cy - 2);
    SelectObject(dc, op);
}
static void IconInfo(HDC dc, int cx, int cy, COLORREF c)
{
    /* 关于详情：圆环 info「i」（与 Android iconInfo 同几何） */
    HGDIOBJ ob = SelectObject(dc, GetStockObject(NULL_BRUSH));
    HGDIOBJ op = SelectObject(dc, GetPenC(c, 3));
    Ellipse(dc, cx - 24, cy - 24, cx + 24, cy + 24);
    SelectObject(dc, op);
    SelectObject(dc, ob);
    op = SelectObject(dc, GetBrushC(c));
    {
        HGDIOBJ op2 = SelectObject(dc, GetPenC(c, 1));
        Ellipse(dc, cx - 3, cy - 14, cx + 4, cy - 7);
        SelectObject(dc, op2);
    }
    SelectObject(dc, op);
    DrawLineC(dc, cx, cy - 3, cx, cy + 13, 3, c);
}
static void IconStats(HDC dc, int cx, int cy, COLORREF c)
{
    /* 统计设置：圆环仪表 + 指针 + 底部双刻度（与 Android iconStats 同几何） */
    HGDIOBJ ob = SelectObject(dc, GetStockObject(NULL_BRUSH));
    HGDIOBJ op = SelectObject(dc, GetPenC(c, 3));
    Ellipse(dc, cx - 23, cy - 23, cx + 23, cy + 23);
    SelectObject(dc, op);
    SelectObject(dc, ob);
    DrawLineC(dc, cx, cy, cx - 7, cy - 9, 3, c);
    {
        HGDIOBJ ob2 = SelectObject(dc, GetBrushC(c));
        HGDIOBJ op2 = SelectObject(dc, GetPenC(c, 1));
        Ellipse(dc, cx - 3, cy - 3, cx + 4, cy + 4);
        SelectObject(dc, op2);
        SelectObject(dc, ob2);
    }
    DrawLineC(dc, cx - 13, cy + 15, cx - 5, cy + 10, 2, c);
    DrawLineC(dc, cx + 13, cy + 15, cx + 5, cy + 10, 2, c);
}
static void IconTune(HDC dc, int cx, int cy, COLORREF c)
{
    int k;
    for (k = -1; k <= 1; k++) {
        int y = cy + k * 14;
        int kx = cx + (k == -1 ? -9 : (k == 0 ? 6 : -2));
        DrawLineC(dc, cx - 23, y, cx + 23, y, 2, c);
        {
            HGDIOBJ ob = SelectObject(dc, GetBrushC(c));
            HGDIOBJ op2 = SelectObject(dc, GetPenC(c, 1));
            Ellipse(dc, kx - 4, y - 4, kx + 4, y + 4);
            SelectObject(dc, op2); SelectObject(dc, ob);
        }
    }
}
static void IconDesktop(HDC dc, int cx, int cy, COLORREF c)
{
    RoundBox(dc, cx - 30, cy - 25, cx + 30, cy + 13, 5, RGB(11, 29, 47), c, 2);
    DrawLineC(dc, cx - 21, cy - 16, cx + 21, cy - 16, 2, c);
    FillR(dc, cx - 4, cy + 13, cx + 4, cy + 21, c);
    RoundBox(dc, cx - 18, cy + 21, cx + 18, cy + 27, 2, c, c, 1);
}
static void IconSignal(HDC dc, int cx, int cy, COLORREF c)
{
    /* GNSS 检测：四格递增信号柱（与 Android iconSignal 同几何，旧版卫星碟形已弃用） */
    int k;
    for (k = 0; k < 4; k++) {
        int x = cx - 22 + k * 12;
        int bh = 10 + k * 9;
        RoundBox(dc, x, cy + 22 - bh, x + 9, cy + 22, 2, c, c, 1);
    }
}
/* ---------------- 硬件信息检测 ---------------- */
typedef struct {
    WCHAR os[80];
    WCHAR cpu[110];
    WCHAR mem[72];
    WCHAR local[72];
    WCHAR card[96];
    WCHAR screen[72];
    WCHAR mhz[40];
    WCHAR device[72];
} HwInfo;
static HwInfo s_hw;

static int RegReadStr(HKEY root, const WCHAR *sub, const WCHAR *val, WCHAR *out, int capChars)
{
    HKEY hk;
    DWORD type = 0, sz = (DWORD)(capChars * sizeof(WCHAR));
    int ok = 0;
    out[0] = 0;
    if (RegOpenKeyExW(root, sub, 0, KEY_READ, &hk) != ERROR_SUCCESS) return 0;
    if (RegQueryValueExW(hk, val, NULL, &type, (LPBYTE)out, &sz) == ERROR_SUCCESS && (type == REG_SZ || type == REG_EXPAND_SZ)) {
        out[capChars - 1] = 0;
        ok = 1;
    } else {
        out[0] = 0;
    }
    RegCloseKey(hk);
    return ok;
}


/* ---------------- 处理器识别 / 实测跑分 / WinCE 处理器性能排行 ---------------- */
#ifndef PROCESSOR_ARCHITECTURE_ARM
#define PROCESSOR_ARCHITECTURE_ARM 5
#endif

typedef struct {
    WCHAR model[120];
    WCHAR vendor[64];
    WCHAR arch[32];
    WCHAR osArch[24];
    int cores;
    int mhz;
    int mhzKnown;
    int ipc;
    int match;
    int index;
    int rank;
    int rankTotal;
    DWORD intMops10;      /* 整数实测吞吐：0.1 M次/秒 */
    DWORD memMBps;        /* 内存拷贝带宽：MB/s */
    DWORD pageSize;
    DWORD allocGran;
    int procLevel;
    int procRev;
} CpuInfo;
static CpuInfo s_cpu;

#define CPU_REF_N 10
typedef struct {
    WCHAR name[48];
    WCHAR arch[28];
    int cores;
    int mhz;
    int ipc;
    int index;
    int isCur;
} CpuRank;
static CpuRank s_rank[12];
static int s_rankN = 0;

typedef struct {
    const WCHAR *name;
    const WCHAR *arch;
    int cores;
    int mhz;
    int ipc;
    const WCHAR *key1;
    const WCHAR *key2;
} CpuRefDef;

static const CpuRefDef s_refDef[CPU_REF_N] = {
    { L"Exynos 4412",  L"Cortex-A9",   4, 1400, 250, L"4412",    NULL },
    { L"i.MX6Q",       L"Cortex-A9",   4, 1200, 250, L"imx6",    NULL },
    { L"i.MX53",       L"Cortex-A8",   1, 1200, 200, L"imx53",   NULL },
    { L"S5PV210",      L"Cortex-A8",   1, 1000, 200, L"s5pv210", L"s5pc110" },
    { L"TCC8925",      L"Cortex-A5",   1, 1000, 135, L"tcc892",  NULL },
    { L"S3C6410",      L"ARM11",       1,  800, 150, L"s3c6410", L"s3c64" },
    { L"TCC8902",      L"ARM11",       1,  720, 150, L"tcc890",  NULL },
    { L"MT3351",       L"ARM11",       1,  468, 150, L"mt335",   NULL },
    { L"S3C2451/2416", L"ARM926EJ-S",  1,  533, 105, L"s3c245",  L"s3c2416" },
    { L"S3C2440",      L"ARM920T",     1,  400, 100, L"s3c2440", L"arm920" }
};

static volatile DWORD s_benchSink = 0;

static void w_lower_copy(WCHAR *dst, int cap, const WCHAR *src)
{
    int i = 0;
    if (!dst || cap <= 0) return;
    if (src) {
        for (; i < cap - 1 && src[i]; i++) {
            WCHAR c = src[i];
            if (c >= L'A' && c <= L'Z') c = (WCHAR)(c - L'A' + L'a');
            dst[i] = c;
        }
    }
    dst[i] = 0;
}

static void w_lower_cat(WCHAR *dst, int cap, const WCHAR *src)
{
    int n = w_len(dst), i = 0;
    if (!dst || cap <= 0) return;
    for (; n < cap - 1 && src && src[i]; i++) {
        WCHAR c = src[i];
        if (c >= L'A' && c <= L'Z') c = (WCHAR)(c - L'A' + L'a');
        dst[n++] = c;
    }
    if (n < cap) dst[n] = 0;
}

static int w_has(const WCHAR *hay, const WCHAR *needle)
{
    int i, j, hl = w_len(hay), nl = w_len(needle);
    if (nl <= 0 || hl < nl) return 0;
    for (i = 0; i + nl <= hl; i++) {
        for (j = 0; j < nl && hay[i + j] == needle[j]; j++) { }
        if (j == nl) return 1;
    }
    return 0;
}

static int RegReadDword(HKEY root, const WCHAR *sub, const WCHAR *val, DWORD *out)
{
    HKEY hk;
    DWORD type = 0, sz = sizeof(DWORD), v = 0;
    int ok = 0;
    if (RegOpenKeyExW(root, sub, 0, KEY_READ, &hk) != ERROR_SUCCESS) return 0;
    if (RegQueryValueExW(hk, val, NULL, &type, (LPBYTE)&v, &sz) == ERROR_SUCCESS &&
        (type == REG_DWORD || type == 4)) {
        *out = v;
        ok = 1;
    }
    RegCloseKey(hk);
    return ok;
}

static int ParseMhzFromName(const WCHAR *name)
{
    int i, n = w_len(name);
    for (i = 0; i < n; i++) {
        WCHAR c = name[i];
        if ((c == L'M' || c == L'm') && i + 2 < n &&
            (name[i + 1] == L'H' || name[i + 1] == L'h') &&
            (name[i + 2] == L'Z' || name[i + 2] == L'z')) {
            int j = i - 1, mul = 1, val = 0, digits = 0;
            while (j >= 0 && (name[j] == L' ' || name[j] == L'.')) j--;
            while (j >= 0 && name[j] >= L'0' && name[j] <= L'9' && digits < 5) {
                val += (int)(name[j] - L'0') * mul;
                mul *= 10; digits++; j--;
            }
            if (digits > 0 && val >= 100 && val <= 3000) return val;
        }
    }
    return 0;
}

static int CoreFactorPct(int cores)
{
    if (cores <= 1) return 100;
    if (cores == 2) return 180;
    if (cores <= 4) return 325;
    return 560;
}

/* 参考指数公式：主频(MHz) × 架构 IPC 系数 × 核心系数，归一化使 S3C2440 400MHz = 460 */
static int CalcCpuIndex(int mhz, int ipc, int cores)
{
    DWORD v;
    if (mhz <= 0) mhz = 400;
    if (ipc <= 0) ipc = 100;
    v = ((DWORD)mhz * (DWORD)ipc * (DWORD)CoreFactorPct(cores)) / 10000u;
    v = v * 115u / 100u;
    if (v < 1) v = 1;
    return (int)v;
}

static int CpuTypicalMhz(const WCHAR *low)
{
    if (w_has(low, L"exynos") || w_has(low, L"4412")) return 1400;
    if (w_has(low, L"imx6")) return 1200;
    if (w_has(low, L"imx53")) return 1200;
    if (w_has(low, L"s5pv210") || w_has(low, L"s5pc110")) return 1000;
    if (w_has(low, L"tcc892")) return 1000;
    if (w_has(low, L"s3c6410") || w_has(low, L"s3c64")) return 800;
    if (w_has(low, L"tcc890")) return 720;
    if (w_has(low, L"mt335")) return 468;
    if (w_has(low, L"s3c245") || w_has(low, L"s3c2416") || w_has(low, L"arm926")) return 533;
    if (w_has(low, L"s3c2410")) return 266;
    if (w_has(low, L"s3c2440") || w_has(low, L"arm920")) return 400;
    if (w_has(low, L"cortex-a15")) return 1500;
    if (w_has(low, L"cortex-a9")) return 1200;
    if (w_has(low, L"cortex-a8")) return 1000;
    if (w_has(low, L"cortex-a7")) return 1000;
    if (w_has(low, L"cortex-a5")) return 800;
    if (w_has(low, L"arm11") || w_has(low, L"arm1136") || w_has(low, L"arm1176")) return 600;
    if (w_has(low, L"arm9")) return 400;
    return 400;
}

static void Cpu_Detect(void)
{
    static const WCHAR CPUKEY[] = L"HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0";
    SYSTEM_INFO si;
    WCHAR name[120], ident[120], vendor[64], low[320], mhzBuf[64];
    DWORD mhz = 0;
    int i;

    memset(&s_cpu, 0, sizeof(s_cpu));
    memset(&si, 0, sizeof(si));
    GetSystemInfo(&si);
    s_cpu.cores = (int)si.dwNumberOfProcessors;
    if (s_cpu.cores < 1) s_cpu.cores = 1;
    if (s_cpu.cores > 64) s_cpu.cores = 64;
    s_cpu.pageSize = si.dwPageSize;
    s_cpu.allocGran = si.dwAllocationGranularity;
    s_cpu.procLevel = (int)si.wProcessorLevel;
    s_cpu.procRev = (int)si.wProcessorRevision;

    name[0] = ident[0] = vendor[0] = 0;
    if (!RegReadStr(HKEY_LOCAL_MACHINE, CPUKEY, L"ProcessorNameString", name, 120) || !name[0]) {
        if (!RegReadStr(HKEY_LOCAL_MACHINE, CPUKEY, L"Identifier", ident, 120) || !ident[0]) {
            RegReadStr(HKEY_LOCAL_MACHINE, CPUKEY, L"ProcessorString", ident, 120);
        }
    } else {
        RegReadStr(HKEY_LOCAL_MACHINE, CPUKEY, L"Identifier", ident, 120);
    }
    RegReadStr(HKEY_LOCAL_MACHINE, CPUKEY, L"VendorIdentifier", vendor, 64);
    if (!name[0] && ident[0]) w_copy(name, 120, ident);
    if (!name[0]) w_copy(name, 120, L"未知处理器");
    w_copy(s_cpu.model, 120, name);
    w_copy(s_cpu.vendor, 64, vendor[0] ? vendor : L"未知");

    low[0] = 0;
    w_lower_cat(low, 320, name);
    w_lower_cat(low, 320, L" ");
    w_lower_cat(low, 320, ident);
    w_lower_cat(low, 320, L" ");
    if (si.wProcessorArchitecture == PROCESSOR_ARCHITECTURE_ARM) w_copy(s_cpu.osArch, 24, L"ARM");
    else if (si.wProcessorArchitecture == 0) w_copy(s_cpu.osArch, 24, L"x86");
    else if (si.wProcessorArchitecture == 4000) w_copy(s_cpu.osArch, 24, L"MIPS");
    else w_copy(s_cpu.osArch, 24, L"处理器");

    /* 架构与相对 IPC 系数（以 ARM920T = 100 为基准） */
    if (w_has(low, L"cortex-a15")) { w_copy(s_cpu.arch, 32, L"Cortex-A15"); s_cpu.ipc = 320; }
    else if (w_has(low, L"cortex-a9") || w_has(low, L"exynos 4412") || w_has(low, L"imx6")) { w_copy(s_cpu.arch, 32, L"Cortex-A9"); s_cpu.ipc = 250; }
    else if (w_has(low, L"cortex-a8") || w_has(low, L"imx53") || w_has(low, L"s5pv210") || w_has(low, L"s5pc110")) { w_copy(s_cpu.arch, 32, L"Cortex-A8"); s_cpu.ipc = 200; }
    else if (w_has(low, L"cortex-a7")) { w_copy(s_cpu.arch, 32, L"Cortex-A7"); s_cpu.ipc = 180; }
    else if (w_has(low, L"cortex-a5") || w_has(low, L"tcc892")) { w_copy(s_cpu.arch, 32, L"Cortex-A5"); s_cpu.ipc = 135; }
    else if (w_has(low, L"arm1176") || w_has(low, L"arm1136") || w_has(low, L"arm11") || w_has(low, L"s3c6410") || w_has(low, L"s3c64") || w_has(low, L"tcc890") || w_has(low, L"mt335")) { w_copy(s_cpu.arch, 32, L"ARM11"); s_cpu.ipc = 150; }
    else if (w_has(low, L"arm926") || w_has(low, L"s3c245") || w_has(low, L"s3c2416")) { w_copy(s_cpu.arch, 32, L"ARM926EJ-S"); s_cpu.ipc = 105; }
    else if (w_has(low, L"arm920") || w_has(low, L"s3c2440") || w_has(low, L"s3c2410")) { w_copy(s_cpu.arch, 32, L"ARM920T"); s_cpu.ipc = 100; }
    else if (w_has(low, L"xscale") || w_has(low, L"pxa")) { w_copy(s_cpu.arch, 32, L"XScale"); s_cpu.ipc = 110; }
    else if (w_has(low, L"armv7")) { w_copy(s_cpu.arch, 32, L"ARMv7"); s_cpu.ipc = 180; }
    else if (w_has(low, L"armv6")) { w_copy(s_cpu.arch, 32, L"ARMv6"); s_cpu.ipc = 135; }
    else if (w_has(low, L"armv5")) { w_copy(s_cpu.arch, 32, L"ARMv5"); s_cpu.ipc = 105; }
    else if (w_has(low, L"armv4")) { w_copy(s_cpu.arch, 32, L"ARMv4T"); s_cpu.ipc = 100; }
    else if (si.wProcessorArchitecture == PROCESSOR_ARCHITECTURE_ARM) {
        if (s_cpu.procLevel >= 7) { w_copy(s_cpu.arch, 32, L"ARMv7"); s_cpu.ipc = 180; }
        else if (s_cpu.procLevel == 6) { w_copy(s_cpu.arch, 32, L"ARMv6"); s_cpu.ipc = 135; }
        else if (s_cpu.procLevel == 5) { w_copy(s_cpu.arch, 32, L"ARMv5"); s_cpu.ipc = 105; }
        else { w_copy(s_cpu.arch, 32, L"ARMv4T"); s_cpu.ipc = 100; }
    } else {
        w_copy(s_cpu.arch, 32, s_cpu.osArch);
        s_cpu.ipc = 100;
    }

    /* 主频：依次读取 ~MHz / ClockSpeed / MaxClockSpeed，再尝试从型号字符串解析 */
    if (!RegReadDword(HKEY_LOCAL_MACHINE, CPUKEY, L"~MHz", &mhz) || mhz == 0)
        if (!RegReadDword(HKEY_LOCAL_MACHINE, CPUKEY, L"ClockSpeed", &mhz) || mhz == 0)
            RegReadDword(HKEY_LOCAL_MACHINE, CPUKEY, L"MaxClockSpeed", &mhz);
    if (mhz == 0) {
        /* 兼容 REG_SZ 存储 MHz 的机型 */
        if (RegReadStr(HKEY_LOCAL_MACHINE, CPUKEY, L"~MHz", mhzBuf, 64) && mhzBuf[0]) {
            DWORD v = 0; int k = 0;
            while (mhzBuf[k] >= L'0' && mhzBuf[k] <= L'9' && v < 100000) { v = v * 10 + (DWORD)(mhzBuf[k] - L'0'); k++; }
            if (v >= 50 && v <= 5000) mhz = v;
        }
    }
    if (mhz == 0) mhz = (DWORD)ParseMhzFromName(name);
    if (mhz > 5000) mhz = 5000;
    if (mhz >= 50) { s_cpu.mhz = (int)mhz; s_cpu.mhzKnown = 1; }
    else { s_cpu.mhz = CpuTypicalMhz(low); s_cpu.mhzKnown = 0; }
    wsprintfW(mhzBuf, L"%d MHz", s_cpu.mhz);

    /* 匹配常见 WinCE 车机处理器 */
    s_cpu.match = -1;
    for (i = 0; i < CPU_REF_N; i++) {
        int hit = 0;
        if (s_refDef[i].key1 && w_has(low, s_refDef[i].key1)) hit = 1;
        if (!hit && s_refDef[i].key2 && w_has(low, s_refDef[i].key2)) hit = 1;
        if (!hit && i == 8 && w_has(low, L"arm926")) hit = 1;
        if (hit) { s_cpu.match = i; break; }
    }
    if (s_cpu.match >= 0) {
        /* 使用参考表的架构/主频/核心作为同型号典型规格；IPC 与架构保持一致 */
        if (s_cpu.mhzKnown == 0) s_cpu.mhz = s_refDef[s_cpu.match].mhz;
    }
    s_cpu.index = CalcCpuIndex(s_cpu.mhz, s_cpu.ipc, s_cpu.cores);
}

/* 本机实测：3×35ms 32 位整数 xorshift 循环 + 3×35ms 64KB 块拷贝，取最优，全部真实执行 */
static void RunCpuBenchmark(void)
{
    DWORD x = 0x12345678u;
    DWORD t0, el, loops, opsPerMs, mbps, bestOps = 0;
    static DWORD abuf[16384], bbuf[16384]; /* 各 64KB */
    int i, trial;

    /* 预热 */
    t0 = GetTickCount();
    while ((DWORD)(GetTickCount() - t0) < 4) { x ^= x << 13; x ^= x >> 17; x ^= x << 5; }
    x ^= 0x9E3779B9u;

    /* 整数吞吐：3 轮各 35ms，取最高值，降低车机/仿真器偶发抢占对结果的影响 */
    for (trial = 0; trial < 3; trial++) {
        loops = 0;
        t0 = GetTickCount();
        while ((DWORD)(GetTickCount() - t0) < 35) {
            for (i = 0; i < 256; i++) { x ^= x << 13; x ^= x >> 17; x ^= x << 5; }
            loops++;
        }
        el = GetTickCount() - t0;
        if (el == 0) el = 1;
        opsPerMs = (loops * 768u) / el;
        if (opsPerMs > bestOps) bestOps = opsPerMs;
    }
    s_benchSink = x;
    {
        DWORD tenths = bestOps / 100u;   /* 1 MOPS = 1000 ops/ms；0.1 MOPS = 100 ops/ms */
        if (tenths == 0 && bestOps > 0) tenths = 1;
        s_cpu.intMops10 = tenths;
    }

    /* 内存拷贝：3 轮各 35ms，取最高带宽 */
    s_cpu.memMBps = 0;
    for (i = 0; i < 16384; i++) abuf[i] = (DWORD)i * 2654435761u;
    for (trial = 0; trial < 3; trial++) {
        DWORD copies = 0;
        t0 = GetTickCount();
        while ((DWORD)(GetTickCount() - t0) < 35) {
            for (i = 0; i < 16384; i++) bbuf[i] = abuf[i] + (DWORD)i;
            copies++;
        }
        el = GetTickCount() - t0;
        if (el == 0) el = 1;
        mbps = (copies * 64u) / el;
        if (mbps > s_cpu.memMBps) s_cpu.memMBps = mbps;
    }
    if (s_cpu.memMBps == 0) s_cpu.memMBps = 1;
    s_benchSink ^= bbuf[0] ^ bbuf[8191] ^ bbuf[16383];
}

static void BuildCpuRanking(void)
{
    int i, j, n = 0;
    for (i = 0; i < CPU_REF_N; i++) {
        CpuRank *r = &s_rank[n++];
        memset(r, 0, sizeof(*r));
        w_copy(r->name, 48, s_refDef[i].name);
        w_copy(r->arch, 28, s_refDef[i].arch);
        r->cores = s_refDef[i].cores;
        r->mhz = s_refDef[i].mhz;
        r->ipc = s_refDef[i].ipc;
        r->index = CalcCpuIndex(r->mhz, r->ipc, r->cores);
        r->isCur = (i == s_cpu.match);
    }
    if (s_cpu.match < 0 && n < 12) {
        CpuRank *r = &s_rank[n++];
        memset(r, 0, sizeof(*r));
        w_copy(r->name, 48, s_cpu.model[0] ? s_cpu.model : L"本机处理器");
        w_copy(r->arch, 28, s_cpu.arch);
        r->cores = s_cpu.cores;
        r->mhz = s_cpu.mhz;
        r->ipc = s_cpu.ipc;
        r->index = CalcCpuIndex(r->mhz, r->ipc, r->cores);
        r->isCur = 1;
    }
    /* 按参考指数降序（冒泡排序，n <= 11） */
    for (i = 0; i < n - 1; i++) {
        for (j = i + 1; j < n; j++) {
            if (s_rank[j].index > s_rank[i].index) {
                CpuRank t = s_rank[i]; s_rank[i] = s_rank[j]; s_rank[j] = t;
            }
        }
    }
    s_rankN = n;
    s_cpu.rankTotal = n;
    s_cpu.rank = n;
    for (i = 0; i < n; i++) {
        if (s_rank[i].isCur) {
            s_cpu.rank = i + 1;
            s_cpu.index = s_rank[i].index;
            break;
        }
    }
}


/* GetSystemPowerStatusEx2 结构（与 WinCE 头文件一致的基本字段） */
typedef struct {
    BYTE ACLineStatus;
    BYTE BatteryFlag;
    BYTE BatteryLifePercent;
    BYTE Reserved1;
    DWORD BatteryLifeTime;
    DWORD BatteryFullLifeTime;
    BYTE BackupBatteryFlag;
    BYTE BackupBatteryLifePercent;
    BYTE Reserved2;
    DWORD BackupBatteryLifeTime;
    DWORD BackupBatteryFullLifeTime;
    WORD BatteryVoltage;
    WORD BatteryCurrent;
    DWORD BatteryAverageCurrent;
    DWORD BatteryAverageInterval;
    DWORD BatterymAHourConsumed;
    DWORD BatteryTemperature;
    DWORD BackupBatteryVoltage;
    BYTE BatteryChemistry;
    BYTE Reserved3;
    WORD Reserved4;
} SPSEX2;

#ifndef PROCESSOR_ARCHITECTURE_ARM
#define PROCESSOR_ARCHITECTURE_ARM 5
#endif

static void GatherHw(void)
{
    DWORD major = 6, minor = 0, build = 0;
    OSVERSIONINFOW vi;
    SYSTEM_INFO si;
    MEMORYSTATUS ms;
    ULARGE_INTEGER fa, tot;
    int sw, sh, bpp;
    HDC sdc;
    WCHAR name[72];

    memset(&vi, 0, sizeof(vi));
    vi.dwOSVersionInfoSize = sizeof(vi);
    if (GetVersionExW(&vi)) { major = vi.dwMajorVersion; minor = vi.dwMinorVersion; build = vi.dwBuildNumber; }
    wsprintfW(s_hw.os, L"Windows CE %d.%d (Build %d)", (int)major, (int)minor, (int)build);

    /* CPU */
    name[0] = 0;
    if (!RegReadStr(HKEY_LOCAL_MACHINE, L"HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0", L"ProcessorNameString", name, 72) || !name[0])
        RegReadStr(HKEY_LOCAL_MACHINE, L"HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0", L"Identifier", name, 72);
    memset(&si, 0, sizeof(si));
    GetSystemInfo(&si);
    {
        const WCHAR *arch = L"处理器";
        if (si.wProcessorArchitecture == PROCESSOR_ARCHITECTURE_ARM) arch = L"ARMv5";
        else if (si.wProcessorArchitecture == 0) arch = L"x86";
        else if (si.wProcessorArchitecture == 4000) arch = L"MIPS";
        if (name[0]) wsprintfW(s_hw.cpu, L"%s · %s · %d 核", arch, name, (int)si.dwNumberOfProcessors);
        else wsprintfW(s_hw.cpu, L"%s · %d 核", arch, (int)si.dwNumberOfProcessors);
    }

    /* 内存 */
    memset(&ms, 0, sizeof(ms));
    ms.dwLength = sizeof(ms);
    GlobalMemoryStatus(&ms);
    wsprintfW(s_hw.mem, L"总 %lu MB · 可用 %lu MB",
              (unsigned long)(ms.dwTotalPhys >> 20), (unsigned long)(ms.dwAvailPhys >> 20));

    /* 本地存储（根目录） */
    if (GetDiskFreeSpaceExW(L"\\", &fa, &tot, NULL))
        wsprintfW(s_hw.local, L"总 %lu MB · 可用 %lu MB",
                  (unsigned long)(tot.QuadPart >> 20), (unsigned long)(fa.QuadPart >> 20));
    else
        w_copy(s_hw.local, 72, L"未知");

    /* 存储卡：依次探测常见挂载点 */
    {
        static const WCHAR *const cands[] = {
            L"\\SDMMC", L"\\Storage Card", L"\\Storage Card2", L"\\NandFlash", L"\\ResidentFlash",
            L"\\Hard Disk", L"\\USB Disk", L"\\USBHD", L"\\MMC"
        };
        int i;
        w_copy(s_hw.card, 96, L"未检测到存储卡");
        for (i = 0; i < (int)(sizeof(cands) / sizeof(cands[0])); i++) {
            DWORD at = GetFileAttributesW(cands[i]);
            if (at != 0xFFFFFFFF && (at & FILE_ATTRIBUTE_DIRECTORY)) {
                if (GetDiskFreeSpaceExW(cands[i], &fa, &tot, NULL) && (tot.QuadPart >> 20) > 0) {
                    wsprintfW(s_hw.card, L"%s · 总 %lu MB · 可用 %lu MB", cands[i] + 1,
                              (unsigned long)(tot.QuadPart >> 20), (unsigned long)(fa.QuadPart >> 20));
                    break;
                }
            }
        }
    }

    /* 屏幕 */
    sw = GetSystemMetrics(SM_CXSCREEN);
    sh = GetSystemMetrics(SM_CYSCREEN);
    sdc = GetDC(NULL);
    bpp = sdc ? GetDeviceCaps(sdc, BITSPIXEL) : 0;
    if (sdc) ReleaseDC(NULL, sdc);
    wsprintfW(s_hw.screen, L"%d × %d · %d 位色", sw, sh, bpp);

    /* 主频：注册表 ~MHz 值（部分机型没有该键则显示未知；不调用易在部分机型阻塞的电源接口） */
    {
        DWORD mhz = 0, msz = sizeof(mhz), mtype = 0;
        HKEY hk;
        w_copy(s_hw.mhz, 40, L"未知");
        if (RegOpenKeyExW(HKEY_LOCAL_MACHINE, L"HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0", 0, KEY_READ, &hk) == ERROR_SUCCESS) {
            if (RegQueryValueExW(hk, L"~MHz", NULL, &mtype, (LPBYTE)&mhz, &msz) == ERROR_SUCCESS && mhz > 0) {
                wsprintfW(s_hw.mhz, L"%lu MHz", (unsigned long)mhz);
            }
            RegCloseKey(hk);
        }
    }

    /* 设备名称（注册表 HKLM\Ident） */
    name[0] = 0;
    if (!RegReadStr(HKEY_LOCAL_MACHINE, L"Ident", L"Name", name, 72) || !name[0]) {
        if (!RegReadStr(HKEY_LOCAL_MACHINE, L"Ident", L"OrigName", name, 72) || !name[0]) {
            if (!RegReadStr(HKEY_LOCAL_MACHINE, L"Ident", L"OemName", name, 72) || !name[0]) {
                RegReadStr(HKEY_LOCAL_MACHINE, L"System\\Platform\\OEM", L"Model", name, 72);
            }
        }
    }
    w_copy(s_hw.device, 72, name[0] ? name : L"--");
    Cpu_Detect();
    if (s_cpu.cores > 0) {
        WCHAR lowModel[160], lowArch[40];
        w_lower_copy(lowModel, 160, s_cpu.model);
        w_lower_copy(lowArch, 40, s_cpu.arch);
        if (w_has(lowModel, lowArch))
            wsprintfW(s_hw.cpu, L"%s · %d 核", s_cpu.model, s_cpu.cores);
        else
            wsprintfW(s_hw.cpu, L"%s · %s · %d 核", s_cpu.arch, s_cpu.model, s_cpu.cores);
        if (s_cpu.mhzKnown) wsprintfW(s_hw.mhz, L"%d MHz · %s", s_cpu.mhz, s_cpu.osArch);
        else wsprintfW(s_hw.mhz, L"未知（参考 %d MHz）", s_cpu.mhz);
    }
}

static void FormatUptime(WCHAR *out, int cap)
{
    DWORD sec = GetTickCount() / 1000;
    DWORD d = sec / 86400, h = (sec % 86400) / 3600, m = (sec % 3600) / 60, s = sec % 60;
    (void)cap;
    if (d > 0) wsprintfW(out, L"%d 天 %02d:%02d:%02d", (int)d, (int)h, (int)m, (int)s);
    else wsprintfW(out, L"%02d:%02d:%02d", (int)h, (int)m, (int)s);
}

/* ---------------- 文件管理器 ---------------- */
#define MAX_ENTRIES 300
#define FILE_ROWS   6
#define ROW_Y0      140
#define ROW_H       34
#define FILE_ITEM_H 30

typedef struct {
    WCHAR name[128];
    int isDir;
    unsigned long sizeKb;
    DWORD sizeLo;
    DWORD sizeHi;
    FILETIME mtime;
    DWORD attrs;
} FEntry;
static FEntry s_ent[MAX_ENTRIES];
static int s_entN = 0;
static int s_dirDenied = 0;   /* 上列目录读取失败（无权限）时为 1，用于空态提示 */
static WCHAR s_curDir[MAX_PATH] = L"\\";
static int s_sel = -1;
static int s_top = 0;
static int s_confirm = 0;
static int s_attrShow = 0;
static int s_inputMode = 0;          /* 1=重命名 2=新建文件夹 3=编辑文本行（内置屏幕键盘） */
static WCHAR s_inputBuf[512];
static int s_kbMode = 0;             /* 0=小写 1=大写 2=符号 */
static WCHAR s_clipPath[MAX_PATH];
static int s_clipIsDir = 0;
static int s_textBackPage = PAGE_FILES;

#define MAX_DRIVES 5
static WCHAR s_drives[MAX_DRIVES][48];
static int s_driveN = 0;

static WCHAR s_toast[160];
static DWORD s_toastUntil = 0;

static int s_page = PAGE_HOME;
static int s_statConfirm = 0;
static int s_advLimit = 0, s_advFilter = 0, s_advComp = 0, s_advScale = 1000, s_advAlarm = 0;
static int s_calibOpen = 0;
static int s_themeModal = 0;
static WCHAR s_textFile[128];
static WCHAR *s_textBuf = 0;
static int s_textLineOff[600];
static int s_textLineN = 0;
static int s_textTop = 0;
static int s_textEdit = 0;           /* 文本页处于编辑模式 */
static int s_textDirty = 0;
static int s_textEditable = 0;       /* 仅文件管理器打开的小文本可编辑 */
static int s_textUtf8 = 1;
static int s_textBom = 0;
static WCHAR s_textPath[MAX_PATH];
static int s_editLineIdx = 0;

static void Toast(const WCHAR *msg)
{
    w_copy(s_toast, 160, msg);
    s_toastUntil = GetTickCount() + 2500;
}

static WCHAR w_up(WCHAR c) { return (c >= L'a' && c <= L'z') ? (WCHAR)(c - 32) : c; }
static int IsEqI(const WCHAR *a, const WCHAR *b)
{
    while (*a && *b) { if (w_up(*a) != w_up(*b)) return 0; a++; b++; }
    return *a == 0 && *b == 0;
}
static int CmpNameI(const WCHAR *a, const WCHAR *b)
{
    while (*a && *b) {
        WCHAR ca = w_up(*a), cb = w_up(*b);
        if (ca != cb) return ca < cb ? -1 : 1;
        a++; b++;
    }
    return *a ? 1 : (*b ? -1 : 0);
}
/* path 是否位于 dir 目录内（含 dir 本身），大小写不敏感，按路径分隔符边界判断 */
static int PathIsUnder(const WCHAR *path, const WCHAR *dir)
{
    int dl = w_len(dir), pl = w_len(path), i;
    if (dl <= 0 || pl < dl) return 0;
    /* 根目录 "\" 只在当前确实位于根目录时高亮，不能匹配所有以 "\" 开头的路径 */
    if (dl == 1 && dir[0] == L'\\') return pl == 1 && path[0] == L'\\';
    for (i = 0; i < dl; i++) if (w_up(path[i]) != w_up(dir[i])) return 0;
    if (pl == dl) return 1;
    if (dir[dl - 1] == L'\\') return 1;
    return path[dl] == L'\\';
}

static int EndsWithI(const WCHAR *s, const WCHAR *suf)
{
    int n = w_len(s), m = w_len(suf);
    if (n < m) return 0;
    return IsEqI(s + n - m, suf);
}
static const WCHAR *ExtOf(const WCHAR *name)
{
    int i = w_len(name);
    while (i > 0 && name[i - 1] != L'.') i--;
    if (i <= 0) return L"";
    return name + i;
}
static void JoinPath(WCHAR *out, int cap, const WCHAR *dir, const WCHAR *name)
{
    int n = dir ? w_len(dir) : 0;
    if (!out || cap <= 0) return;
    w_copy(out, cap, dir ? dir : L"");
    if (n == 0 || dir[n - 1] != L'\\') w_cat(out, cap, L"\\");
    w_cat(out, cap, name ? name : L"");
}

static void BuildDrives(void)
{
    static const WCHAR *const cands[] = {
        L"SDMMC", L"Storage Card", L"Storage Card2", L"NandFlash", L"ResidentFlash",
        L"Hard Disk", L"USB Disk", L"USBHD", L"MMC"
    };
    int i;
    s_driveN = 0;
    w_copy(s_drives[s_driveN++], 48, L"\\");
    for (i = 0; i < (int)(sizeof(cands) / sizeof(cands[0])) && s_driveN < MAX_DRIVES; i++) {
        WCHAR p[48];
        DWORD at;
        wsprintfW(p, L"\\%s", cands[i]);
        at = GetFileAttributesW(p);
        if (at != 0xFFFFFFFF && (at & FILE_ATTRIBUTE_DIRECTORY)) w_copy(s_drives[s_driveN++], 48, p);
    }
}

static int EntLess(const FEntry *a, const FEntry *b)
{
    if (a->isDir != b->isDir) return a->isDir > b->isDir;
    return CmpNameI(a->name, b->name) < 0;
}

static void LoadDir(const WCHAR *dir)
{
    WCHAR pat[MAX_PATH + 4];
    WIN32_FIND_DATAW fd;
    HANDLE h;
    int i, j;
    w_copy(s_curDir, MAX_PATH, (dir && dir[0]) ? dir : L"\\");
    s_entN = 0; s_sel = -1; s_top = 0; s_confirm = 0; s_attrShow = 0; s_inputMode = 0;
    s_dirDenied = 0;
    {
        int n = w_len(s_curDir);
        w_copy(pat, MAX_PATH + 4, s_curDir);
        if (n == 0 || (n != 1 && s_curDir[n - 1] != L'\\')) w_cat(pat, MAX_PATH + 4, L"\\");
        w_cat(pat, MAX_PATH + 4, L"*");
    }
    h = FindFirstFileW(pat, &fd);
    if (h == INVALID_HANDLE_VALUE && GetLastError() == ERROR_ACCESS_DENIED) s_dirDenied = 1;
    if (h != INVALID_HANDLE_VALUE) {
        do {
            if (fd.cFileName[0] == L'.' && (fd.cFileName[1] == 0 || (fd.cFileName[1] == L'.' && fd.cFileName[2] == 0))) continue;
            if (s_entN >= MAX_ENTRIES) break;
            w_copy(s_ent[s_entN].name, 128, fd.cFileName);
            s_ent[s_entN].isDir = (fd.dwFileAttributes & FILE_ATTRIBUTE_DIRECTORY) ? 1 : 0;
            s_ent[s_entN].sizeLo = fd.nFileSizeLow;
            s_ent[s_entN].sizeHi = fd.nFileSizeHigh;
            s_ent[s_entN].sizeKb = (unsigned long)(fd.nFileSizeLow / 1024);
            s_ent[s_entN].mtime = fd.ftLastWriteTime;
            s_ent[s_entN].attrs = fd.dwFileAttributes;
            s_entN++;
        } while (FindNextFileW(h, &fd));
        FindClose(h);
    }
    for (i = 1; i < s_entN; i++) {
        FEntry key = s_ent[i];
        j = i - 1;
        while (j >= 0 && EntLess(&key, &s_ent[j])) { s_ent[j + 1] = s_ent[j]; j--; }
        s_ent[j + 1] = key;
    }
}

static void ParentDir(WCHAR *dir)
{
    WCHAR t[MAX_PATH];
    int n = w_len(dir), i;
    w_copy(t, MAX_PATH, dir);
    while (n > 1 && t[n - 1] == L'\\') t[--n] = 0;
    i = n - 1;
    while (i > 0 && t[i] != L'\\') i--;
    if (i <= 0) {
        w_copy(dir, MAX_PATH, L"\\");
    } else {
        t[i] = 0;
        w_copy(dir, MAX_PATH, t);
    }
}

static int OpenTextEx(const WCHAR *path, const WCHAR *name, DWORD tailBytes)
{
    DWORD sz = 0;
    BYTE *raw = NULL;
    WCHAR *wb = NULL, *wd;
    BYTE *p;
    DWORD n;
    int wl = 0, i, k = 0, trying_utf8 = 1, is_utf8 = 0, had_bom = 0;
    if (tailBytes == 0) {
        raw = ReadWholeFile(path, &sz, 60000);
    } else {
        HANDLE h = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ | FILE_SHARE_WRITE, NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
        if (h != INVALID_HANDLE_VALUE) {
            DWORD total = GetFileSize(h, NULL), want, got = 0;
            if (total != 0xFFFFFFFF && total > 0) {
                want = total > tailBytes ? tailBytes : total;
                if (want > 60000) want = 60000;
                if (total > want) SetFilePointer(h, (LONG)(total - want), NULL, FILE_BEGIN);
                raw = (BYTE *)malloc(want + 8);
                if (raw && ReadFile(h, raw, want, &got, NULL) && got > 0) {
                    if (total > want) {
                        DWORD skip = 0;
                        while (skip < got && raw[skip] != '\n') skip++;
                        if (skip < got) {
                            skip++;
                            memmove(raw, raw + skip, got - skip);
                            got -= skip;
                        }
                    }
                    raw[got] = 0;
                    sz = got;
                } else if (raw) { free(raw); raw = NULL; }
            }
            CloseHandle(h);
        }
    }
    if (!raw || sz == 0) { if (raw) free(raw); Toast(L"无法读取文件或文件为空"); return 0; }
    p = raw; n = sz;
    if (n >= 3 && p[0] == 0xEF && p[1] == 0xBB && p[2] == 0xBF) { p += 3; n -= 3; had_bom = 1; }
    if (trying_utf8) {
        wl = MultiByteToWideChar(CP_UTF8, MB_ERR_INVALID_CHARS, (const char *)p, (int)n, NULL, 0);
        if (wl > 0) {
            wb = (WCHAR *)malloc((wl + 1) * sizeof(WCHAR));
            if (wb && MultiByteToWideChar(CP_UTF8, 0, (const char *)p, (int)n, wb, wl) == wl) { wb[wl] = 0; is_utf8 = 1; }
            else { if (wb) free(wb); wb = NULL; }
        }
    }
    if (!wb) {
        wl = MultiByteToWideChar(CP_ACP, 0, (const char *)p, (int)n, NULL, 0);
        if (wl <= 0) { free(raw); Toast(L"文件内容为空"); return 0; }
        wb = (WCHAR *)malloc((wl + 1) * sizeof(WCHAR));
        if (!wb) { free(raw); Toast(L"内存不足"); return 0; }
        MultiByteToWideChar(CP_ACP, 0, (const char *)p, (int)n, wb, wl);
        wb[wl] = 0;
    }
    free(raw);
    wd = (WCHAR *)malloc(((DWORD)wl * 2 + 2) * sizeof(WCHAR));   /* 制表符展开为 2 个空格，最坏 2 倍 */
    if (!wd) { free(wb); Toast(L"内存不足"); return 0; }
    s_textLineN = 1; s_textLineOff[0] = 0;
    for (i = 0; wb[i]; i++) {
        WCHAR c = wb[i];
        if (c == L'\r' || c == L'\n') {
            if (c == L'\r' && wb[i + 1] == L'\n') i++;
            wd[k++] = 0;
            if (s_textLineN < 600) s_textLineOff[s_textLineN++] = k;
        } else if (c == L'\t') {
            wd[k++] = L' '; wd[k++] = L' ';
        } else {
            wd[k++] = c;
        }
    }
    wd[k] = 0;
    free(wb);
    if (s_textLineN > 0 && s_textLineOff[s_textLineN - 1] == k) s_textLineN--;  /* 末尾空行不计 */
    if (s_textBuf) free(s_textBuf);
    s_textBuf = wd;
    s_textTop = 0;
    s_textEdit = 0;
    s_textDirty = 0;
    s_textEditable = (tailBytes == 0);
    s_textUtf8 = is_utf8;
    s_textBom = (is_utf8 && had_bom) ? 1 : 0;
    if (tailBytes == 0) w_copy(s_textPath, MAX_PATH, path);
    else s_textPath[0] = 0;
    w_copy(s_textFile, 128, name);
    return 1;
}
static int OpenText(const WCHAR *path, const WCHAR *name)
{
    return OpenTextEx(path, name, 0);
}
static int OpenLogTail(const WCHAR *path)
{
    return OpenTextEx(path, L"nmea.log [末尾]", 48000);
}

/* 编辑一行（idx==s_textLineN 表示在末尾新增一行）；成功返回 1 */
static int ReplaceTextLine(int idx, const WCHAR *newLine)
{
    int n = s_textLineN, j, outN, total = 0, k = 0;
    int nl = w_len(newLine);
    WCHAR *nb;
    int newoff[600];
    if (!s_textBuf) return 0;
    if (idx < 0) idx = 0;
    if (idx > n) idx = n;
    outN = n + (idx == n ? 1 : 0);
    if (outN > 600) { Toast(L"行数过多，最多 600 行"); return 0; }
    for (j = 0; j < outN; j++) {
        int len = (j == idx) ? nl : w_len(s_textBuf + s_textLineOff[j]);
        total += len + 1;
        if (total > 30000) { Toast(L"文本过长（上限约 30000 字符）"); return 0; }
    }
    nb = (WCHAR *)malloc((total + 1) * sizeof(WCHAR));
    if (!nb) { Toast(L"内存不足"); return 0; }
    for (j = 0; j < outN; j++) {
        const WCHAR *src = (j == idx) ? newLine : (s_textBuf + s_textLineOff[j]);
        int len = w_len(src);
        newoff[j] = k;
        if (len > 0) memcpy(nb + k, src, len * sizeof(WCHAR));
        k += len;
        if (j + 1 < outN) nb[k++] = 0;
    }
    nb[k] = 0;
    free(s_textBuf);
    s_textBuf = nb;
    s_textLineN = outN;
    for (j = 0; j < outN; j++) s_textLineOff[j] = newoff[j];
    s_textDirty = 1;
    return 1;
}

/* 将编辑后的文本按原编码写回文件（UTF-8 保持 UTF-8/BOM，ANSI 保持 ACP） */
static int SaveEditedText(void)
{
    int i, totalW = 0, k = 0, need, off = 0;
    WCHAR *wf;
    UINT cp;
    BYTE *out;
    HANDLE h;
    DWORD wrote = 0;
    if (!s_textPath[0]) { Toast(L"当前文本为只读预览，不支持保存"); return 0; }
    if (!s_textBuf) return 0;
    for (i = 0; i < s_textLineN; i++) totalW += w_len(s_textBuf + s_textLineOff[i]) + 2;
    if (totalW > 60000) { Toast(L"文本过长，无法保存"); return 0; }
    wf = (WCHAR *)malloc((totalW + 1) * sizeof(WCHAR));
    if (!wf) { Toast(L"内存不足"); return 0; }
    for (i = 0; i < s_textLineN; i++) {
        const WCHAR *ln = s_textBuf + s_textLineOff[i];
        int len = w_len(ln);
        if (len > 0) memcpy(wf + k, ln, len * sizeof(WCHAR));
        k += len;
        wf[k++] = L'\r';
        wf[k++] = L'\n';
    }
    wf[k] = 0;
    cp = s_textUtf8 ? CP_UTF8 : CP_ACP;
    need = WideCharToMultiByte(cp, 0, wf, k, NULL, 0, NULL, NULL);
    if (need <= 0) { free(wf); Toast(L"编码转换失败"); return 0; }
    out = (BYTE *)malloc((DWORD)need + 4);
    if (!out) { free(wf); Toast(L"内存不足"); return 0; }
    if (s_textUtf8 && s_textBom) { out[0] = 0xEF; out[1] = 0xBB; out[2] = 0xBF; off = 3; }
    WideCharToMultiByte(cp, 0, wf, k, (char *)out + off, need, NULL, NULL);
    free(wf);
    h = CreateFileW(s_textPath, GENERIC_WRITE, FILE_SHARE_READ, NULL, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE) { free(out); Toast(L"保存失败（文件只读或存储卡写保护）"); return 0; }
    if (!WriteFile(h, out, (DWORD)(need + off), &wrote, NULL) || wrote != (DWORD)(need + off)) {
        CloseHandle(h); free(out); Toast(L"写入失败（存储空间不足）"); return 0;
    }
    FlushFileBuffers(h);
    CloseHandle(h);
    free(out);
    s_textDirty = 0;
    Toast(L"已保存到文件");
    return 1;
}

static int FindGpsExe(WCHAR *out)
{
    static const WCHAR *const rel[] = {
        L"GPSSpeed.exe",
        L"GPS\\GPSSpeed.exe",
        L"GPS测速_WinCE6_ARMv5\\GPSSpeed.exe",
        L"..\\GPSSpeed.exe"
    };
    static const WCHAR *const absPaths[] = {
        L"\\SDMMC\\GPSSpeed.exe",
        L"\\SDMMC\\GPS测速_WinCE6_ARMv5\\GPSSpeed.exe",
        L"\\Storage Card\\GPSSpeed.exe",
        L"\\Storage Card\\GPS测速_WinCE6_ARMv5\\GPSSpeed.exe",
        L"\\NandFlash\\GPSSpeed.exe",
        L"\\NandFlash\\GPS测速_WinCE6_ARMv5\\GPSSpeed.exe",
        L"\\GPSSpeed.exe"
    };
    int i;
    for (i = 0; i < (int)(sizeof(rel) / sizeof(rel[0])); i++) {
        App_MakePath(out, MAX_PATH, rel[i]);
        if (GetFileAttributesW(out) != 0xFFFFFFFF) return 1;
    }
    for (i = 0; i < (int)(sizeof(absPaths) / sizeof(absPaths[0])); i++) {
        if (GetFileAttributesW(absPaths[i]) != 0xFFFFFFFF) { w_copy(out, MAX_PATH, absPaths[i]); return 1; }
    }
    out[0] = 0;
    return 0;
}

static int LaunchExe(const WCHAR *path)
{
    WCHAR cmd[MAX_PATH + 8];
    STARTUPINFOW si;
    PROCESS_INFORMATION pi;
    wsprintfW(cmd, L"\"%s\"", path);
    memset(&si, 0, sizeof(si));
    si.cb = sizeof(si);
    memset(&pi, 0, sizeof(pi));
    if (CreateProcessW(path, cmd, NULL, NULL, FALSE, 0, NULL, NULL, &si, &pi)) {
        CloseHandle(pi.hThread);
        CloseHandle(pi.hProcess);
        return 1;
    }
    return 0;
}

static void DoOpenSelected(void)
{
    WCHAR path[MAX_PATH];
    const WCHAR *ext;
    if (s_confirm) return;
    if (s_sel < 0 || s_sel >= s_entN) { Toast(L"请先点击选择一个项目"); return; }
    JoinPath(path, MAX_PATH, s_curDir, s_ent[s_sel].name);
    if (s_ent[s_sel].isDir) { LoadDir(path); return; }
    ext = ExtOf(s_ent[s_sel].name);
    if (IsEqI(ext, L"exe")) {
        if (!LaunchExe(path)) Toast(L"启动失败");
    } else if (IsEqI(ext, L"txt") || IsEqI(ext, L"ini") || IsEqI(ext, L"cfg") || IsEqI(ext, L"log") ||
               IsEqI(ext, L"md") || IsEqI(ext, L"csv") || IsEqI(ext, L"xml") || IsEqI(ext, L"conf") ||
               IsEqI(ext, L"json")) {
        if (OpenText(path, s_ent[s_sel].name) && s_textLineN > 0) { s_textBackPage = PAGE_FILES; s_page = PAGE_TEXT; }
    } else {
        Toast(L"该文件类型暂不支持打开");
    }
}

static void DoDeleteSelected(void)
{
    WCHAR path[MAX_PATH];
    BOOL ok;
    if (s_sel < 0 || s_sel >= s_entN) { s_confirm = 0; return; }
    JoinPath(path, MAX_PATH, s_curDir, s_ent[s_sel].name);
    if (s_ent[s_sel].isDir) ok = RemoveDirectoryW(path);
    else ok = DeleteFileW(path);
    if (ok) Toast(L"已删除");
    else Toast(L"删除失败（文件夹非空或文件只读）");
    {
        WCHAR cur[MAX_PATH];
        w_copy(cur, MAX_PATH, s_curDir);
        LoadDir(cur);
    }
}

static void DoCopySelected(void)
{
    if (s_sel < 0 || s_sel >= s_entN) { Toast(L"请先点击选择一个项目"); return; }
    JoinPath(s_clipPath, MAX_PATH, s_curDir, s_ent[s_sel].name);
    s_clipIsDir = s_ent[s_sel].isDir;
    Toast(s_clipIsDir ? L"已复制文件夹，进入目标目录后点「粘贴」" : L"已复制文件，进入目标目录后点「粘贴」");
}

/* 递归复制文件夹：限制递归深度 12，任何一步失败立即返回 0 */
static int CopyDirTree(const WCHAR *src, const WCHAR *dst, int depth)
{
    WCHAR pat[MAX_PATH + 4], sPath[MAX_PATH], dPath[MAX_PATH];
    WIN32_FIND_DATAW fd;
    HANDLE h;
    int ok = 1;
    if (depth > 12) return 0;
    if (!CreateDirectoryW(dst, NULL)) return 0;
    if (w_len(src) + 4 >= MAX_PATH) return 0;
    w_copy(pat, MAX_PATH + 4, src);
    w_cat(pat, MAX_PATH + 4, L"\\*");
    h = FindFirstFileW(pat, &fd);
    if (h == INVALID_HANDLE_VALUE) return 1;
    do {
        if (fd.cFileName[0] == L'.' && (fd.cFileName[1] == 0 || (fd.cFileName[1] == L'.' && fd.cFileName[2] == 0))) continue;
        JoinPath(sPath, MAX_PATH, src, fd.cFileName);
        JoinPath(dPath, MAX_PATH, dst, fd.cFileName);
        if (fd.dwFileAttributes & FILE_ATTRIBUTE_DIRECTORY) {
            if (!CopyDirTree(sPath, dPath, depth + 1)) { ok = 0; break; }
        } else {
            if (!CopyFileW(sPath, dPath, TRUE)) { ok = 0; break; }
        }
    } while (FindNextFileW(h, &fd));
    FindClose(h);
    return ok;
}

static void DoPasteClipboard(void)
{
    WCHAR dst[MAX_PATH], cur[MAX_PATH];
    const WCHAR *base;
    int i;
    if (!s_clipPath[0]) { Toast(L"剪贴板为空，请先选择文件点「复制」"); return; }
    base = s_clipPath;
    for (i = w_len(s_clipPath) - 1; i >= 0; i--) {
        if (s_clipPath[i] == L'\\') { base = s_clipPath + i + 1; break; }
    }
    if (!base[0]) { Toast(L"无效的源路径"); return; }
    JoinPath(dst, MAX_PATH, s_curDir, base);
    if (IsEqI(dst, s_clipPath)) { Toast(L"不能粘贴到原位置"); return; }
    if (GetFileAttributesW(dst) != 0xFFFFFFFF) { Toast(L"目标目录已存在同名项目"); return; }
    if (s_clipIsDir && PathIsUnder(dst, s_clipPath)) { Toast(L"不能复制到源文件夹内部"); return; }
    if (s_clipIsDir) {
        if (!CopyDirTree(s_clipPath, dst, 0)) { Toast(L"粘贴失败（目标不可写或文件只读）"); return; }
    } else {
        if (!CopyFileW(s_clipPath, dst, TRUE)) { Toast(L"粘贴失败（目标不可写或磁盘空间不足）"); return; }
    }
    Toast(L"已粘贴到当前目录");
    w_copy(cur, MAX_PATH, s_curDir);
    LoadDir(cur);
}

static int ValidFileName(const WCHAR *name)
{
    int i, n = w_len(name);
    if (n <= 0 || n > 120) return 0;
    if ((name[0] == L'.' && n == 1) || (name[0] == L'.' && name[1] == L'.' && n == 2)) return 0;
    for (i = 0; i < n; i++) {
        WCHAR c = name[i];
        if (c == L'\\' || c == L'/' || c == L':' || c == L'*' || c == L'?' ||
            c == L'"' || c == L'<' || c == L'>' || c == L'|') return 0;
    }
    return 1;
}

static void OpenInputDialog(int mode)
{
    s_confirm = 0;
    s_attrShow = 0;
    s_kbMode = 0;
    if (mode == 1) {
        if (s_sel < 0 || s_sel >= s_entN) { Toast(L"请先点击选择一个项目"); return; }
        w_copy(s_inputBuf, 128, s_ent[s_sel].name);
        s_inputMode = 1;
    } else {
        int n = 1, i, exists;
        do {
            if (n == 1) w_copy(s_inputBuf, 128, L"NewFolder");
            else wsprintfW(s_inputBuf, L"NewFolder%d", n);
            exists = 0;
            for (i = 0; i < s_entN; i++) if (IsEqI(s_ent[i].name, s_inputBuf)) { exists = 1; break; }
            n++;
        } while (exists && n < 100);
        s_inputMode = 2;
    }
}

static void DoCreateFolder(void)
{
    WCHAR path[MAX_PATH], cur[MAX_PATH];
    if (!ValidFileName(s_inputBuf)) { Toast(L"名称无效（不能为空或含 \\ / : * ? \" < > |）"); return; }
    JoinPath(path, MAX_PATH, s_curDir, s_inputBuf);
    if (GetFileAttributesW(path) != 0xFFFFFFFF) { Toast(L"已存在同名项目"); return; }
    if (!CreateDirectoryW(path, NULL)) { Toast(L"新建文件夹失败（只读介质或权限不足）"); return; }
    Toast(L"已新建文件夹");
    s_inputMode = 0;
    w_copy(cur, MAX_PATH, s_curDir);
    LoadDir(cur);
}

static void DoRenameSelected(void)
{
    WCHAR oldPath[MAX_PATH], newPath[MAX_PATH], cur[MAX_PATH];
    if (s_sel < 0 || s_sel >= s_entN) { s_inputMode = 0; return; }
    if (!ValidFileName(s_inputBuf)) { Toast(L"名称无效（不能为空或含 \\ / : * ? \" < > |）"); return; }
    if (IsEqI(s_ent[s_sel].name, s_inputBuf)) { s_inputMode = 0; return; }
    JoinPath(oldPath, MAX_PATH, s_curDir, s_ent[s_sel].name);
    JoinPath(newPath, MAX_PATH, s_curDir, s_inputBuf);
    if (GetFileAttributesW(newPath) != 0xFFFFFFFF) { Toast(L"已存在同名项目"); return; }
    if (!MoveFileW(oldPath, newPath)) { Toast(L"重命名失败（目标已存在或文件被占用）"); return; }
    Toast(L"已重命名");
    s_inputMode = 0;
    w_copy(cur, MAX_PATH, s_curDir);
    LoadDir(cur);
}

static void InputAppend(WCHAR ch)
{
    int n = w_len(s_inputBuf);
    if (n >= 500) return;
    s_inputBuf[n] = ch;
    s_inputBuf[n + 1] = 0;
}
static void InputBackspace(void)
{
    int n = w_len(s_inputBuf);
    if (n > 0) s_inputBuf[n - 1] = 0;
}

static void FormatEntrySize(const FEntry *e, WCHAR *out, int cap)
{
    if (e->isDir) { w_copy(out, cap, L"文件夹"); return; }
    if (e->sizeHi == 0 && e->sizeLo < 1024) {
        wsprintfW(out, L"%lu 字节", (unsigned long)e->sizeLo);
    } else if (e->sizeHi == 0 && e->sizeLo < 1024u * 1024u) {
        wsprintfW(out, L"%lu.%lu KB", (unsigned long)(e->sizeLo / 1024u), (unsigned long)((e->sizeLo % 1024u) * 10u / 1024u));
    } else if (e->sizeHi == 0 && e->sizeLo < 1024u * 1024u * 1024u) {
        wsprintfW(out, L"%lu.%lu MB",
                  (unsigned long)(e->sizeLo / (1024u * 1024u)),
                  (unsigned long)((e->sizeLo % (1024u * 1024u)) * 10u / (1024u * 1024u)));
    } else {
        unsigned long mb = e->sizeHi * 4096UL + e->sizeLo / (1024UL * 1024UL);
        wsprintfW(out, L"%lu.%lu GB", mb / 1024UL, (mb % 1024UL) * 10UL / 1024UL);
    }
}

/* ---------------- 页面状态与绘制 ---------------- */
static int s_btnDown = 0, s_btnMoved = 0, s_btnX = 0, s_btnY = 0;
static DWORD s_lastSec = 0;

static int InRect(int x, int y, int l, int t, int r, int b)
{
    return x >= l && x <= r && y >= t && y <= b;
}

/* 按钮（胶囊玻璃）：与 WinCE 主界面 / Android 设置页统一——圆角 = 高度的一半，外圈柔光 + 半透明填充 + 双层描边 + 顶部高光 */
static void DrawBtn(HDC dc, int l, int t, int r, int b, const WCHAR *txt, HFONT f, int enabled)
{
    if (enabled) DrawGlassPill(dc, l, t, r, b, C_ACCENT, 34, 26, 205, 62, 92);
    else DrawGlassPill(dc, l, t, r, b, C_SUB, 22, 10, 110, 30, 40);
    DrawCentered(dc, f, txt, (l + r) / 2, (t + b) / 2, enabled ? C_TEXT : C_LABEL);
}

/* 设置页顶栏胶囊玻璃图标按钮（返回 / 刷新）：与主界面顶栏 / Android 设置页同一套胶囊玻璃语言 */
static void DrawIconPill(HDC dc, int cx, int cy, int w, int h, int kind, COLORREF accent)
{
    HGDIOBJ ob, op;
    DrawGlassPill(dc, cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, accent, 34, 26, 205, 62, 92);
    if (kind == 0) {
        op = SelectObject(dc, GetPenC(accent, 3));
        MoveToEx(dc, cx + 4, cy - 8, NULL);
        LineTo(dc, cx - 4, cy);
        LineTo(dc, cx + 4, cy + 8);
        SelectObject(dc, op);
    } else {
        POINT q[34];
        int n = 0;
        double deg;
        for (deg = -40.0; deg <= 230.0; deg += 10.0) {
            double rr = deg * 3.14159265 / 180.0;
            q[n].x = cx + (int)(8.0 * cos(rr) + 0.5);
            q[n].y = cy + (int)(8.0 * sin(rr) + 0.5);
            n++;
        }
        op = SelectObject(dc, GetPenC(accent, 2));
        Polyline(dc, q, n);
        /* 箭头 */
        MoveToEx(dc, q[n - 1].x - 5, q[n - 1].y - 1, NULL);
        LineTo(dc, q[n - 1].x, q[n - 1].y);
        LineTo(dc, q[n - 1].x - 1, q[n - 1].y + 5);
        /* 圆点 */
        SelectObject(dc, op);
        ob = SelectObject(dc, GetBrushC(accent));
        {
            HGDIOBJ op2 = SelectObject(dc, GetPenC(accent, 1));
            Ellipse(dc, cx - 2, cy - 2, cx + 3, cy + 3);
            SelectObject(dc, op2);
        }
        SelectObject(dc, ob);
    }
}

static void DrawChevronRight(HDC dc, int cx, int cy, COLORREF c)
{
    /* 卡片右侧描边箭头：与左上返回箭头同笔触（替代字库字符 '>'） */
    DrawLineC(dc, cx - 4, cy - 7, cx + 3, cy, 2, c);
    DrawLineC(dc, cx + 3, cy, cx - 4, cy + 7, 2, c);
}

typedef void (*HomeIconFn)(HDC, int, int, COLORREF);

/* 设置首页通用功能卡：图标 + 标题 + 说明 + 箭头 */
static void HomeTile(HDC dc, int l, int t, int r, int b, int icx, int textX,
                     const WCHAR *title, const WCHAR *desc, HomeIconFn icon, COLORREF ic)
{
    int icy = (t + b) / 2;
    RoundBox(dc, l, t, r, b, 14, RGB(11, 29, 47), C_FRAME, 1);
    FillR(dc, l + 18, t + 1, r - 18, t + 2, RGB(26, 62, 86));
    if (icon) icon(dc, icx, icy, ic);   /* 图标直接绘制（无旧版圆角容器框，与 Android 设置首页一致） */
    DrawTextLeft(dc, s_fTitle, title, textX, t + 32, C_TEXT);
    DrawTextLeftTrunc(dc, s_fSmall, desc, textX, t + 59, r - textX - 20, C_SUB);
    DrawChevronRight(dc, r - 20, icy, C_FRAME);
}

static void ComposeHome(HDC dc)
{
    /* 8 项工具：2 列 × 4 行，顺序对齐 Android（统计 → GNSS → 高级 → 文件 → 硬件 → 关于），末行是 桌面 / 退出 */
    static const int CL[8] = {20, 408, 20, 408, 20, 408, 20, 408};
    static const int CT[8] = {78, 78, 172, 172, 266, 266, 364, 364};
    static const int CR[8] = {392, 780, 392, 780, 392, 780, 392, 780};
    static const int CB[8] = {164, 164, 258, 258, 352, 352, 452, 452};
    static const WCHAR *const TITLE[8] = {
        L"统计设置", L"GNSS 检测", L"高级设置", L"文件管理", L"硬件信息", L"关于详情", L"WinCE 桌面", L"退出设置"
    };
    static const WCHAR *const DESC[8] = {
        L"本次 · 累计 · 上次",
        L"端口 · NMEA · 卫星状态",
        L"超速 · 滤波 · 校准 · 主题",
        L"浏览/复制/重命名/属性",
        L"CPU · 内存 · 存储 · 跑分",
        L"版本 · 功能 · 隐私",
        L"返回系统桌面",
        L"返回系统"
    };
    static const HomeIconFn ICON[8] = { IconStats, IconSignal, IconTune, IconFolder, IconChip, IconInfo, IconDesktop, IconPower };
    static const COLORREF ICOL[8] = { C_GREEN, C_ACCENT, C_ACCENT, C_YEL, C_ACCENT, C_ACCENT, C_ACCENT, C_SUB };
    int i;

    FillR(dc, 0, 0, APP_W, APP_H, C_BG);
    /* 顶栏：胶囊玻璃返回按钮 + 标题 */
    FillR(dc, 0, 0, APP_W, 72, RGB(7, 15, 28));
    DrawIconPill(dc, 34, 36, 44, 36, 0, C_ACCENT);
    DrawTextLeft(dc, s_fTitle, L"设置", 66, 36, C_TEXT);
    DrawTextRight(dc, s_fSmall, L"GPSSpeed · 系统与设备", 778, 37, C_LABEL);
    DrawHLine(dc, 0, APP_W, 72, C_FRAME_D);

    for (i = 0; i < 8; i++)
        HomeTile(dc, CL[i], CT[i], CR[i], CB[i], CL[i] + 52, CL[i] + 110, TITLE[i], DESC[i], ICON[i], ICOL[i]);
}

static void ComposeHeader(HDC dc, const WCHAR *title, int showRefresh)
{
    FillR(dc, 0, 0, APP_W, 56, RGB(7, 15, 28));
    DrawIconPill(dc, 34, 28, 44, 36, 0, C_ACCENT);
    DrawTextLeft(dc, s_fTitle, title, 66, 28, C_TEXT);
    if (showRefresh) DrawIconPill(dc, 762, 28, 44, 36, 1, C_ACCENT);
    DrawHLine(dc, 0, APP_W, 56, C_FRAME_D);
}

static void ComposeHw(HDC dc)
{
    static const WCHAR *const LAB[9] = {
        L"操作系统", L"处理器", L"主频", L"内存", L"本地存储", L"存储卡", L"屏幕", L"设备名称", L"已运行"
    };
    WCHAR val[9][128];
    WCHAR up[40];
    int i, y;
    ComposeHeader(dc, L"硬件信息", 1);
    DrawBtn(dc, 552, 8, 680, 48, L"性能排行", s_fHead, 1);
    w_copy(val[0], 128, s_hw.os); w_copy(val[1], 128, s_hw.cpu); w_copy(val[2], 128, s_hw.mhz);
    w_copy(val[3], 128, s_hw.mem); w_copy(val[4], 128, s_hw.local); w_copy(val[5], 128, s_hw.card);
    w_copy(val[6], 128, s_hw.screen); w_copy(val[7], 128, s_hw.device);
    FormatUptime(up, 40); w_copy(val[8], 128, up);
    for (i = 0; i < 9; i++) {
        y = 66 + i * 43;
        RoundBox(dc, 16, y, 784, y + 38, 8, C_ROW, C_FRAME_D, 1);
        FillR(dc, 24, y + 10, 27, y + 28, (i % 2 == 0) ? C_ACCENT : C_ACC_DIM);
        DrawTextLeft(dc, s_fSmall, LAB[i], 40, y + 19, C_SUB);
        DrawTextLeftTrunc(dc, s_fBody, val[i], 186, y + 19, 580, C_TEXT);
    }
}

static void FormatMops(WCHAR *out, int cap, DWORD tenths)
{
    (void)cap;
    wsprintfW(out, L"%lu.%lu M次/秒", (unsigned long)(tenths / 10u), (unsigned long)(tenths % 10u));
}

static void ComposeCpu(HDC dc)
{
    WCHAR buf[160], tmp[80], spec[96];
    int i, y, cy;
    if (s_rankN == 0) { RunCpuBenchmark(); BuildCpuRanking(); }
    ComposeHeader(dc, L"处理器性能排行", 1);

    /* 本机处理器与参考指数 */
    RoundBox(dc, 16, 60, 784, 128, 14, C_PANEL, C_FRAME, 1);
    DrawTextLeft(dc, s_fSmall, L"本机处理器", 32, 76, C_LABEL);
    DrawTextLeftTrunc(dc, s_fHead, s_cpu.model[0] ? s_cpu.model : L"未知处理器", 32, 100, 470, C_TEXT);
    if (s_cpu.mhzKnown)
        wsprintfW(buf, L"%s · %d 核 · %d MHz · %s", s_cpu.arch, s_cpu.cores, s_cpu.mhz, s_cpu.osArch);
    else
        wsprintfW(buf, L"%s · %d 核 · 主频未知（按 %d MHz 估算）· %s", s_cpu.arch, s_cpu.cores, s_cpu.mhz, s_cpu.osArch);
    DrawTextLeftTrunc(dc, s_fSmall, buf, 32, 118, 470, C_SUB);
    DrawTextRight(dc, s_fSmall, L"参考指数", 766, 76, C_LABEL);
    wsprintfW(tmp, L"%d", s_cpu.index);
    DrawTextRight(dc, s_fTitle, tmp, 766, 98, C_ACCENT);
    wsprintfW(tmp, L"第 %d / %d 名", s_cpu.rank, s_cpu.rankTotal);
    DrawTextRight(dc, s_fSmall, tmp, 766, 118, C_SUB);

    /* 本机实测跑分 */
    RoundBox(dc, 16, 132, 784, 196, 10, C_ROW, C_FRAME_D, 1);
    FillR(dc, 272, 142, 273, 186, C_LINE);
    FillR(dc, 532, 142, 533, 186, C_LINE);
    DrawCentered(dc, s_fSmall, L"整数运算实测", 140, 150, C_LABEL);
    FormatMops(buf, 160, s_cpu.intMops10);
    DrawCentered(dc, s_fHead, buf, 140, 176, C_ACCENT);
    DrawCentered(dc, s_fSmall, L"内存拷贝带宽", 392, 150, C_LABEL);
    wsprintfW(buf, L"%lu MB/s", (unsigned long)s_cpu.memMBps);
    DrawCentered(dc, s_fHead, buf, 392, 176, C_ACCENT);
    DrawCentered(dc, s_fSmall, L"相对 S3C2440", 652, 150, C_LABEL);
    {
        int rel10 = s_cpu.index * 10 / 460;
        wsprintfW(buf, L"%d.%d× 参考性能", rel10 / 10, rel10 % 10);
        DrawCentered(dc, s_fHead, buf, 652, 176, C_ACCENT);
    }

    /* 排行榜标题 */
    DrawTextLeft(dc, s_fHead, L"WinCE 处理器性能排行（参考指数）", 18, 208, C_ACCENT);
    DrawTextRight(dc, s_fSmall, L"主频×架构×核心估算 · 高亮本机", 782, 208, C_LABEL);

    /* 表头 */
    FillR(dc, 16, 220, 784, 240, C_PANEL);
    DrawHLine(dc, 16, 784, 220, C_FRAME_D);
    DrawHLine(dc, 16, 784, 240, C_FRAME_D);
    DrawTextLeft(dc, s_fSmall, L"排名", 30, 230, C_LABEL);
    DrawTextLeft(dc, s_fSmall, L"处理器型号", 78, 230, C_LABEL);
    DrawTextLeft(dc, s_fSmall, L"架构 / 核心 / 主频", 350, 230, C_LABEL);
    DrawTextRight(dc, s_fSmall, L"参考指数", 766, 230, C_LABEL);

    for (i = 0; i < s_rankN && i < 11; i++) {
        CpuRank *r = &s_rank[i];
        y = 242 + i * 20;
        cy = y + 10;
        if (r->isCur) RoundBox(dc, 16, y, 784, y + 19, 4, C_BTNHI, C_ACCENT, 1);
        else RoundBox(dc, 16, y, 784, y + 19, 4, C_ROW, C_LINE, 1);
        wsprintfW(tmp, L"%d", i + 1);
        DrawTextLeft(dc, s_fSmall, tmp, 34, cy, r->isCur ? C_ACCENT : C_SUB);
        if (r->isCur) wsprintfW(buf, L"%s（本机）", r->name);
        else w_copy(buf, 160, r->name);
        DrawTextLeftTrunc(dc, s_fSmall, buf, 78, cy, 258, r->isCur ? C_ACCENT : C_TEXT);
        wsprintfW(spec, L"%s · %d核 · %dMHz", r->arch, r->cores, r->mhz);
        DrawTextLeftTrunc(dc, s_fSmall, spec, 350, cy, 290, r->isCur ? C_TEXT : C_SUB);
        wsprintfW(tmp, L"%d", r->index);
        DrawTextRight(dc, s_fNum18, tmp, 766, cy, r->isCur ? C_ACCENT : C_TEXT);
    }
}

/* 与 GPSSpeed gps.c 的 TripStats v3 保持完全一致：设置程序读取/更新 stats.dat（启动设置前测速已停线程并落盘） */
typedef struct {
    unsigned int magic;
    unsigned int version;
    float max_speed;
    double trip_m;
    double moving_s;
    double total_m;
    double total_moving_s;
    double gps_gap_s;
    double trip_wall_s;
    float last_trip_max_speed;
    double last_trip_m;
    double last_trip_moving_s;
    double last_trip_wall_s;
    double last_trip_gap_s;
    unsigned int trip_count;
    unsigned int gap_count;
    unsigned int seq;
    unsigned int last_trip_epoch;
    unsigned long last_save_tick;
    unsigned int checksum;
    unsigned int reserved[2];
} StatData;

static unsigned int StatChecksum(const StatData *s)
{
    const unsigned char *p = (const unsigned char *)s;
    size_t i, skip0 = (size_t)((const unsigned char *)&s->checksum - p);
    size_t skip1 = skip0 + sizeof(s->checksum);
    unsigned int h = 2166136261u;
    for (i = 0; i < sizeof(StatData); i++) {
        if (i >= skip0 && i < skip1) continue;
        h ^= (unsigned int)p[i];
        h *= 16777619u;
    }
    return h ? h : 1u;
}

static int StatReadFile(const WCHAR *path, StatData *out)
{
    HANDLE h = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ, NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
    DWORD n = 0;
    StatData t;
    if (h == INVALID_HANDLE_VALUE) return 0;
    if (!ReadFile(h, &t, sizeof(t), &n, NULL) || n != sizeof(t)) { CloseHandle(h); return 0; }
    CloseHandle(h);
    if (t.magic != 0x54524950u || t.version != 3u || t.checksum != StatChecksum(&t)) return 0;
    if (!(t.max_speed >= 0.0f && t.max_speed <= 1.0e6f)) return 0;
    if (!(t.trip_m >= 0.0 && t.trip_m <= 1.0e12) || !(t.moving_s >= 0.0 && t.moving_s <= 1.0e12)) return 0;
    if (!(t.total_m >= 0.0 && t.total_m <= 1.0e15) || !(t.total_moving_s >= 0.0 && t.total_moving_s <= 1.0e15)) return 0;
    *out = t;
    return 1;
}

static int StatsLoadBest(StatData *out, int *slotOut)
{
    WCHAR dat[MAX_PATH], bak[MAX_PATH], tmp[MAX_PATH];
    StatData cand, best;
    int have = 0, slot = -1;
    unsigned int bestSeq = 0;
    App_MakePath(dat, MAX_PATH, L"stats.dat");
    App_MakePath(bak, MAX_PATH, L"stats.bak");
    App_MakePath(tmp, MAX_PATH, L"stats.tmp");
    memset(out, 0, sizeof(*out));
    out->magic = 0x54524950u; out->version = 3u;
    if (StatReadFile(dat, &cand)) { best = cand; bestSeq = cand.seq; have = 1; slot = 0; }
    if (StatReadFile(bak, &cand) && (!have || cand.seq > bestSeq)) { best = cand; bestSeq = cand.seq; have = 1; slot = 1; }
    if (StatReadFile(tmp, &cand) && (!have || cand.seq > bestSeq)) { best = cand; bestSeq = cand.seq; have = 1; slot = 1; }
    if (have) { *out = best; if (slotOut) *slotOut = slot; }
    return have;
}

static void StatsLoad(StatData *out)
{
    StatsLoadBest(out, NULL);
}

/* 双槽原地覆写：打开(不存在则创建) → 移到 0 → 写满 → 截断 → flush，与主程序 gps.c 策略一致，
   不再删除/改名文件，避免额外目录项写入，也保证任一时刻至少有一个有效槽。 */
static int StatWriteInPlace(const WCHAR *path, const StatData *st)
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

static void StatsSave(StatData *st)
{
    WCHAR dat[MAX_PATH], bak[MAX_PATH];
    StatData cur;
    int curSlot = -1, have, targetSlot;
    have = StatsLoadBest(&cur, &curSlot);
    st->magic = 0x54524950u;
    st->version = 3u;
    st->seq = (have && cur.seq > st->seq ? cur.seq : st->seq) + 1;
    st->last_save_tick = GetTickCount();
    st->reserved[0] = st->reserved[1] = 0;
    st->checksum = 0;
    st->checksum = StatChecksum(st);
    App_MakePath(dat, MAX_PATH, L"stats.dat");
    App_MakePath(bak, MAX_PATH, L"stats.bak");
    targetSlot = have ? (curSlot == 0 ? 1 : 0) : 0;
    if (!StatWriteInPlace(targetSlot == 0 ? dat : bak, st)) {
        /* 写入失败时保留原有效槽，不改写它 */
    }
}

/* F6：history.dat 读取/写入（176 字节，与 Android 及 gps.c 同格式） */
#define HIST_MAX 5
typedef struct {
    double max_speed, trip_m, moving_s, epoch;
} HistTrip;

static unsigned int ShistFnv(const unsigned char *p, int n)
{
    unsigned int h = 2166136261u;
    int i;
    for (i = 0; i < n; i++) { h ^= p[i]; h *= 16777619u; }
    return h;
}

static int ShistLoad(HistTrip *out, int max)
{
    WCHAR path[MAX_PATH];
    HANDLE h;
    DWORD n = 0;
    unsigned char buf[176];
    int cnt = 0, i;
    App_MakePath(path, MAX_PATH, L"history.dat");
    h = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ, NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE) return 0;
    if (!ReadFile(h, buf, 176, &n, NULL) || n != 176) { CloseHandle(h); return 0; }
    CloseHandle(h);
    {
        unsigned int magic = 0, ver = 0, sum = 0;
        memcpy(&magic, buf, 4); memcpy(&ver, buf + 4, 4); memcpy(&cnt, buf + 8, 4); memcpy(&sum, buf + 172, 4);
        if (magic != 0x54534948u || ver != 1u || cnt < 0 || cnt > HIST_MAX || sum != ShistFnv(buf, 172)) return 0;
    }
    for (i = 0; i < cnt && i < max; i++) {
        int off = 12 + i * 32;
        HistTrip t;
        memcpy(&t.max_speed, buf + off, 8); memcpy(&t.trip_m, buf + off + 8, 8);
        memcpy(&t.moving_s, buf + off + 16, 8); memcpy(&t.epoch, buf + off + 24, 8);
        if (!(t.max_speed >= 0.0 && t.max_speed <= 400.0) || !(t.trip_m >= 0.0 && t.trip_m <= 1e12) ||
            !(t.moving_s >= 0.0 && t.moving_s <= 1e12) || !(t.epoch >= 0.0 && t.epoch <= 4e9)) break;
        out[i] = t;
    }
    return i;
}

static void ShistSave(const HistTrip *arr, int n)
{
    WCHAR path[MAX_PATH];
    unsigned char buf[176];
    unsigned int magic = 0x54534948u, ver = 1u, sum;
    HANDLE h;
    DWORD wr = 0;
    int i;
    if (n < 0) n = 0;
    if (n > HIST_MAX) n = HIST_MAX;
    memset(buf, 0, sizeof(buf));
    memcpy(buf, &magic, 4); memcpy(buf + 4, &ver, 4); memcpy(buf + 8, &n, 4);
    for (i = 0; i < n; i++) {
        int off = 12 + i * 32;
        memcpy(buf + off, &arr[i].max_speed, 8); memcpy(buf + off + 8, &arr[i].trip_m, 8);
        memcpy(buf + off + 16, &arr[i].moving_s, 8); memcpy(buf + off + 24, &arr[i].epoch, 8);
    }
    sum = ShistFnv(buf, 172); memcpy(buf + 172, &sum, 4);
    App_MakePath(path, MAX_PATH, L"history.dat");
    h = CreateFileW(path, GENERIC_WRITE, 0, NULL, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h != INVALID_HANDLE_VALUE) { WriteFile(h, buf, 176, &wr, NULL); FlushFileBuffers(h); CloseHandle(h); }
}

static void ShistPush(double maxSpeed, double tripM, double movingS, double epoch)
{
    HistTrip h[HIST_MAX];
    int n = ShistLoad(h, HIST_MAX), i;
    for (i = HIST_MAX - 1; i > 0; i--) h[i] = h[i - 1];
    h[0].max_speed = maxSpeed; h[0].trip_m = tripM; h[0].moving_s = movingS; h[0].epoch = epoch;
    n = (n < HIST_MAX) ? n + 1 : HIST_MAX;
    ShistSave(h, n);
}

static int s_statHistIdx = 0;

static void StatsResetTrip(void)
{
    StatData st;
    StatsLoad(&st);
    st.max_speed = 0.0f; st.trip_m = 0.0; st.moving_s = 0.0;
    st.gps_gap_s = 0.0; st.trip_wall_s = 0.0; st.gap_count = 0;
    StatsSave(&st);
}
static void StatsResetTotal(void)
{
    StatData st;
    StatsLoad(&st);
    st.total_m = 0.0; st.total_moving_s = 0.0; st.trip_count = 0;
    st.last_trip_m = 0.0; st.last_trip_moving_s = 0.0; st.last_trip_max_speed = 0.0f;
    st.last_trip_gap_s = 0.0; st.last_trip_wall_s = 0.0; st.last_trip_epoch = 0;
    ShistSave(NULL, 0);
    s_statHistIdx = 0;
    StatsSave(&st);
}
static void StatsArchiveTrip(void)
{
    StatData st;
    StatsLoad(&st);
    if (st.trip_m > 5.0 || st.moving_s > 2.0 || st.max_speed > 1.0f) {
        st.last_trip_m = st.trip_m; st.last_trip_moving_s = st.moving_s; st.last_trip_max_speed = st.max_speed;
        st.last_trip_gap_s = st.gps_gap_s; st.last_trip_wall_s = st.trip_wall_s;
        st.last_trip_epoch = (unsigned int)time(NULL); st.trip_count++;
        ShistPush((double)st.last_trip_max_speed, st.last_trip_m, st.last_trip_moving_s, (double)st.last_trip_epoch);
        s_statHistIdx = 0;
    }
    st.max_speed = 0.0f; st.trip_m = 0.0; st.moving_s = 0.0;
    st.gps_gap_s = 0.0; st.trip_wall_s = 0.0; st.gap_count = 0;
    StatsSave(&st);
}

static void FmtKm1(WCHAR *out, int cap, double m)
{
    int t = (int)(m / 100.0 + 0.5);
    if (t < 0) t = 0;
    wsprintfW(out, L"%d.%d km", t / 10, t % 10);
}
static void FmtDurHM(WCHAR *out, int cap, double secD)
{
    unsigned long sec = (unsigned long)(secD > 0.0 ? secD + 0.5 : 0.0);
    unsigned long hh = sec / 3600UL, mm = (sec % 3600UL) / 60UL;
    if (hh > 99UL) hh = 99UL;
    wsprintfW(out, L"%02lu:%02lu", hh, mm);
}
static int GpFindConfig(WCHAR *out);
static int CfgReadIntKey(const WCHAR *path, const char *key, int defVal);
static int CfgWriteIntKey(const WCHAR *path, const char *key, int val);

static void AdvLoad(void)
{
    WCHAR cfg[MAX_PATH];
    if (!GpFindConfig(cfg)) App_MakePath(cfg, MAX_PATH, L"config.ini");
    s_advLimit = CfgReadIntKey(cfg, "speed_limit_kmh", 0);
    if (s_advLimit < 0 || s_advLimit > 200) s_advLimit = 0;
    s_advFilter = CfgReadIntKey(cfg, "filter_mode", 0);
    if (s_advFilter < 0 || s_advFilter > 2) s_advFilter = 0;
    s_advComp = CfgReadIntKey(cfg, "speed_compensation", 0);
    if (s_advComp < -5) s_advComp = -5;
    if (s_advComp > 5) s_advComp = 5;
    s_advScale = CfgReadIntKey(cfg, "speed_scale_permille", 1000);
    if (s_advScale < 900 || s_advScale > 1100) s_advScale = 1000;
    s_calibOpen = 0;
    s_themeModal = 0;
    s_advAlarm = CfgReadIntKey(cfg, "alarm_sound", 0);
    if (s_advAlarm < 0 || s_advAlarm > 2) s_advAlarm = 0;
    s_themeEffect = CfgReadIntKey(cfg, "theme_effect", 0);
    if (s_themeEffect < 0 || s_themeEffect > 2) s_themeEffect = 0;
}

static void AdvWriteInt(const char *key, int val)
{
    WCHAR cfg[MAX_PATH];
    if (!GpFindConfig(cfg)) App_MakePath(cfg, MAX_PATH, L"config.ini");
    if (!CfgWriteIntKey(cfg, key, val)) Toast(L"写入 config.ini 失败");
}

static const WCHAR *ThemeEffectName(int e)
{
    return e == 1 ? L"霓虹辉光" : (e == 2 ? L"极简哑光" : L"标准玻璃");
}

static const WCHAR *ThemeEffectDesc(int e)
{
    return e == 1 ? L"加强外圈辉光与描边，适合深色皮肤"
         : (e == 2 ? L"去外发光与高光，扁平哑光更省性能"
                   : L"均衡：柔光 + 双层描边 + 顶部高光");
}

static void ThemeEffectLoad(void)
{
    WCHAR cfg[MAX_PATH];
    if (!GpFindConfig(cfg)) App_MakePath(cfg, MAX_PATH, L"config.ini");
    s_themeEffect = CfgReadIntKey(cfg, "theme_effect", 0);
    if (s_themeEffect < 0 || s_themeEffect > 2) s_themeEffect = 0;
}

static int PlayAdvAlarmFile(const WCHAR *name)
{
    WCHAR path[MAX_PATH];
    App_MakePath(path, MAX_PATH, name);
    if (GetFileAttributesW(path) == 0xFFFFFFFF) return 0;
    return PlaySoundW(path, NULL, SND_FILENAME | SND_ASYNC | SND_NODEFAULT) ? 1 : 0;
}

/* 试听当前报警音：语音播报 / 蜂鸣脉冲；关闭态给出提示；文件缺失退回系统提示音 */
static void PlayAdvAudition(void)
{
    if (s_advAlarm == 2) {
        Toast(L"报警音已关闭，先点右侧切换开启");
        return;
    }
    PlaySoundW(NULL, NULL, 0);
    if (s_advAlarm == 1) {
        if (PlayAdvAlarmFile(L"alarm_voice.wav")) { Toast(L"正在试听：语音播报"); return; }
        if (PlayAdvAlarmFile(L"alarm_beep.wav")) { Toast(L"语音文件缺失，已试听蜂鸣脉冲"); return; }
    } else {
        if (PlayAdvAlarmFile(L"alarm_beep.wav")) { Toast(L"正在试听：蜂鸣脉冲"); return; }
    }
    MessageBeep(0x00000030);
    Toast(L"报警音频缺失，已播放系统提示音");
}

static void ExportStatsCsv(void)
{
    WCHAR path[MAX_PATH];
    StatData st;
    HistTrip hist[HIST_MAX];
    char buf[4096];
    HANDLE h;
    DWORD wr = 0;
    int len, i, hn;
    StatsLoad(&st);
    hn = ShistLoad(hist, HIST_MAX);
    App_MakePath(path, MAX_PATH, L"stats.csv");
    len = sprintf(buf,
        "section,metric,value,unit\r\n"
        "trip,max_kmh,%.1f,km/h\r\n"
        "trip,distance_km,%.3f,km\r\n"
        "trip,moving_s,%.1f,s\r\n"
        "trip,gps_gap_count,%u,count\r\n"
        "trip,gps_gap_s,%.1f,s\r\n"
        "total,distance_km,%.3f,km\r\n"
        "total,moving_s,%.1f,s\r\n"
        "total,trip_count,%u,count\r\n"
        "last,distance_km,%.3f,km\r\n"
        "last,moving_s,%.1f,s\r\n"
        "last,max_kmh,%.1f,km/h\r\n",
        (double)st.max_speed, st.trip_m / 1000.0, st.moving_s, st.gap_count, st.gps_gap_s,
        st.total_m / 1000.0, st.total_moving_s, st.trip_count,
        st.last_trip_m / 1000.0, st.last_trip_moving_s, (double)st.last_trip_max_speed);
    for (i = 0; i < hn && len < (int)sizeof(buf) - 160; i++) {
        len += sprintf(buf + len, "history_%d,distance_km,%.3f,km\r\n", i + 1, hist[i].trip_m / 1000.0);
        len += sprintf(buf + len, "history_%d,moving_s,%.1f,s\r\n", i + 1, hist[i].moving_s);
        len += sprintf(buf + len, "history_%d,max_kmh,%.1f,km/h\r\n", i + 1, hist[i].max_speed);
    }
    if (len < 0) len = 0;
    h = CreateFileW(path, GENERIC_WRITE, 0, NULL, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE || !WriteFile(h, buf, (DWORD)len, &wr, NULL) || wr != (DWORD)len) {
        if (h != INVALID_HANDLE_VALUE) CloseHandle(h);
        Toast(L"导出 stats.csv 失败");
        return;
    }
    FlushFileBuffers(h);
    CloseHandle(h);
    Toast(L"导出 stats.csv 到程序目录");
}

/* 生成 feedback.txt（UTF-8 带 BOM）：版本、屏幕、config 摘要 + 反馈模板，拷到电脑后作为 Issue 附件提交 */
static void ExportFeedback(void)
{
    static char buf[8192];
    WCHAR path[MAX_PATH], cfg[MAX_PATH];
    char verA[32] = "v2.3.4";
    int len, cx, cy;
    int comport, baud, comp, filt, skin, tz, flush, clr, clrAuto, lim, alarm, scale, effect;
    HANDLE h;
    DWORD wr = 0;

    WideCharToMultiByte(CP_UTF8, 0, APP_VERSION, -1, verA, (int)sizeof(verA), NULL, NULL);
    cx = GetSystemMetrics(SM_CXSCREEN); cy = GetSystemMetrics(SM_CYSCREEN);
    if (!GpFindConfig(cfg)) App_MakePath(cfg, MAX_PATH, L"config.ini");
    comport = CfgReadIntKey(cfg, "comport", 1);
    baud    = CfgReadIntKey(cfg, "baudrate", 9600);
    comp    = CfgReadIntKey(cfg, "speed_compensation", 0);
    scale   = CfgReadIntKey(cfg, "speed_scale_permille", 1000);
    filt    = CfgReadIntKey(cfg, "filter_mode", 0);
    skin    = CfgReadIntKey(cfg, "skin", 1);
    tz      = CfgReadIntKey(cfg, "timezone", 8);
    flush   = CfgReadIntKey(cfg, "stats_flush_ms", 5000);
    clr     = CfgReadIntKey(cfg, "stats_clear_on_boot", 0);
    clrAuto = CfgReadIntKey(cfg, "auto_archive", 0);
    lim     = CfgReadIntKey(cfg, "speed_limit_kmh", 0);
    alarm   = CfgReadIntKey(cfg, "alarm_sound", 0);
    effect  = CfgReadIntKey(cfg, "theme_effect", 0);

    len = sprintf(buf,
        "\xEF\xBB\xBF" "GPSSpeed 问题反馈 / Bug Report\r\n"
        "========================================\r\n"
        "版本: %s\r\n"
        "平台: Windows CE 6.0 车机\r\n"
        "屏幕: %dx%d\r\n"
        "配置摘要: comport=%d, baudrate=%d, speed_compensation=%d, speed_scale_permille=%d, filter_mode=%d, skin=%d, theme_effect=%d, timezone=%d, stats_flush_ms=%d, stats_clear_on_boot=%d, auto_archive=%d, speed_limit_kmh=%d, alarm_sound=%d\r\n"
        "----------------------------------------\r\n"
        "【复现步骤】\r\n"
        "1. \r\n"
        "2. \r\n"
        "3. \r\n"
        "\r\n"
        "【期望结果】\r\n"
        "\r\n"
        "【实际结果】\r\n"
        "\r\n"
        "【附加信息】截图 / nmea.log / stats.csv / 串口与波特率\r\n"
        "----------------------------------------\r\n"
        "提交地址: https://github.com/hsdcy/GPSSpeed/issues/new/choose\r\n"
        "提示: 提交前请先搜索已有 Issue；请勿填写车牌号、精确住址、IMEI 等隐私信息。\r\n",
        verA, cx, cy, comport, baud, comp, scale, filt, skin, effect, tz, flush, clr, clrAuto, lim, alarm);
    if (len < 0) len = 0;
    if (len > (int)sizeof(buf) - 1) len = (int)sizeof(buf) - 1;
    App_MakePath(path, MAX_PATH, L"feedback.txt");
    h = CreateFileW(path, GENERIC_WRITE, 0, NULL, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE || !WriteFile(h, buf, (DWORD)len, &wr, NULL) || wr != (DWORD)len) {
        if (h != INVALID_HANDLE_VALUE) CloseHandle(h);
        Toast(L"导出 feedback.txt 失败");
        return;
    }
    FlushFileBuffers(h);
    CloseHandle(h);
    Toast(L"已导出 feedback.txt 到程序目录");
}

static void FmtPct(WCHAR *out, int permille)
{
    int d = permille - 1000, ad = d < 0 ? -d : d;
    wsprintfW(out, L"%s%d.%d%%", d < 0 ? L"-" : L"+", ad / 10, ad % 10);
}

static void FmtOff(WCHAR *out, int kmh)
{
    if (kmh >= 0) wsprintfW(out, L"+%d km/h", kmh);
    else wsprintfW(out, L"%d km/h", kmh);
}

static void FmtCalib(WCHAR *out, int cap, int permille, int comp)
{
    WCHAR a[24], b[24];
    FmtPct(a, permille);
    FmtOff(b, comp);
    w_copy(out, cap, a);
    w_cat(out, cap, L" · ");
    w_cat(out, cap, b);
}

/* 速度校准弹窗（800×480）：比例补偿 ±10% 步进 0.5% + 固定偏移 ±5 km/h 步进 1 */
static void ComposeCalibModal(HDC dc)
{
    const int l = 100, t = 54, r = 700, b = 426;
    int row;
    RoundBox(dc, l, t, r, b, 16, C_PANEL, C_ACCENT, 2);
    DrawTextLeft(dc, s_fTitle, L"速度校准", l + 24, t + 28, C_TEXT);
    DrawTextRight(dc, s_fSmall, L"点按调整", r - 24, t + 28, C_LABEL);
    DrawTextLeftTrunc(dc, s_fSmall, L"显示速度 = GPS 速度 × (1 + 比例) + 固定偏移", l + 24, t + 58, r - l - 48, C_SUB);
    for (row = 0; row < 2; row++) {
        int rl = l + 16, rr = r - 16, rt = t + 72 + row * 96, rb = rt + 88;
        int innerL = rl + 14, innerR = rr - 14, bw = 112, y = rt + 42;
        WCHAR vs[32];
        RoundBox(dc, rl, rt, rr, rb, 10, C_ROW, C_FRAME_D, 1);
        DrawTextLeft(dc, s_fHead, row == 0 ? L"比例补偿" : L"固定偏移", rl + 14, rt + 22, C_TEXT);
        DrawTextRight(dc, s_fSmall, row == 0 ? L"步进 0.5% · 范围 ±10%" : L"步进 1 km/h · 范围 ±5 km/h", rr - 14, rt + 22, C_LABEL);
        DrawBtn(dc, innerL, y, innerL + bw, y + 36, row == 0 ? L"-0.5%" : L"-1 km/h", s_fSmall, 1);
        DrawBtn(dc, innerR - bw, y, innerR, y + 36, row == 0 ? L"+0.5%" : L"+1 km/h", s_fSmall, 1);
        if (row == 0) FmtPct(vs, s_advScale); else FmtOff(vs, s_advComp);
        DrawCentered(dc, s_fTitle, vs, (innerL + bw + innerR - bw) / 2, y + 18, C_ACCENT);
    }
    DrawBtn(dc, l + 16, t + 272, (l + r) / 2 - 6, t + 320, L"重置为 0", s_fHead, 1);
    DrawBtn(dc, (l + r) / 2 + 6, t + 272, r - 16, t + 320, L"完成", s_fHead, 1);
    DrawTextLeftTrunc(dc, s_fSmall, L"建议先保持默认 100.0% / 0；有稳定偏差再微调", l + 24, t + 340, r - l - 48, C_SUB);
}

/* 主题效果选项胶囊：选中态高亮填充 + 主题色文字，未选中为标准玻璃 */
static void DrawThemeOpt(HDC dc, int l, int t, int r, int b, const WCHAR *txt, int active)
{
    if (active) DrawGlassPill(dc, l, t, r, b, C_ACCENT, 70, 46, 235, 92, 130);
    else DrawGlassPill(dc, l, t, r, b, C_ACCENT, 34, 26, 205, 62, 92);
    DrawCentered(dc, s_fSmall, txt, (l + r) / 2, (t + b) / 2, active ? C_ACCENT : C_TEXT);
}

/* 主题效果弹窗（800×480）：胶囊预览 + 标准玻璃 / 霓虹辉光 / 极简哑光 三档 */
static void ComposeThemeModal(HDC dc)
{
    static const WCHAR *const OPT[3] = { L"标准玻璃", L"霓虹辉光", L"极简哑光" };
    const int l = 120, t = 108, r = 680, b = 372;
    int i, pw = 170, gap = 8, ox = l + 16, oy = t + 112;
    RoundBox(dc, l, t, r, b, 16, C_PANEL, C_ACCENT, 2);
    DrawTextLeft(dc, s_fTitle, L"主题效果", l + 24, t + 28, C_TEXT);
    DrawTextRight(dc, s_fSmall, L"点按选择", r - 24, t + 28, C_LABEL);
    /* 当前主题效果预览胶囊（用设置页主题色绘制，随选择即时变化） */
    DrawGlassPill(dc, 290, t + 51, 510, t + 93, C_ACCENT, 34, 26, 205, 62, 92);
    DrawCentered(dc, s_fSmall, L"胶囊玻璃预览", 400, t + 72, C_ACCENT);
    for (i = 0; i < 3; i++) {
        int x = ox + i * (pw + gap);
        DrawThemeOpt(dc, x, oy, x + pw, oy + 44, OPT[i], s_themeEffect == i);
    }
    DrawCentered(dc, s_fSmall, ThemeEffectDesc(s_themeEffect), 400, t + 182, C_SUB);
    DrawBtn(dc, l + 16, t + 206, r - 16, t + 250, L"完成", s_fHead, 1);
}

static void ComposeAdv(HDC dc)
{
    static const WCHAR *const NAME[4] = { L"超速提醒", L"GPS 滤波", L"速度校准", L"主题效果" };
    static const WCHAR *const DESC[4] = {
        L"关闭 / 30 / 40 / 50 / 60 / 70 / 80 / 100 / 120 km/h，点按循环",
        L"标准推荐 · 平稳更稳 · 灵敏更跟手",
        L"点按打开比例 / 固定偏移校准",
        L"标准玻璃 / 霓虹辉光 / 极简哑光，点按选择"
    };
    WCHAR val[4][40];
    COLORREF vcol[4];
    int i;
    ComposeHeader(dc, L"高级设置", 0);
    DrawTextRight(dc, s_fSmall, L"点按切换", 514, 28, C_LABEL);
    DrawBtn(dc, 526, 10, 612, 46, L"试听", s_fSmall, s_advAlarm != 2);
    {
        WCHAR albl[24];
        w_copy(albl, 24, L"报警音：");
        w_cat(albl, 24, s_advAlarm == 1 ? L"语音" : (s_advAlarm == 2 ? L"关闭·仅振动" : L"蜂鸣"));
        if (s_advAlarm == 2) DrawGlassPill(dc, 622, 10, 786, 46, C_SUB, 22, 10, 110, 30, 40);
        else DrawGlassPill(dc, 622, 10, 786, 46, C_ACCENT, 30, 22, 190, 56, 82);
        DrawCentered(dc, s_fSmall, albl, 704, 28, s_advAlarm == 2 ? C_LABEL : C_ACCENT);
    }
    if (s_advLimit <= 0) w_copy(val[0], 40, L"关闭");
    else wsprintfW(val[0], L"%d km/h", s_advLimit);
    w_copy(val[1], 40, s_advFilter == 1 ? L"平稳" : (s_advFilter == 2 ? L"灵敏" : L"标准"));
    FmtCalib(val[2], 40, s_advScale, s_advComp);
    w_copy(val[3], 40, ThemeEffectName(s_themeEffect));
    vcol[0] = s_advLimit <= 0 ? C_LABEL : C_RED;
    vcol[1] = C_GREEN;
    vcol[2] = C_ACCENT;
    vcol[3] = C_ACCENT;
    for (i = 0; i < 4; i++) {
        int y = 64 + i * 80;
        COLORREF bcol = (i == 0 && s_advLimit <= 0) ? C_ACC_DIM : (i == 0 ? C_RED : (i == 1 ? C_GREEN : C_ACCENT));
        RoundBox(dc, 16, y, 784, y + 72, 14, C_PANEL, C_FRAME, 1);
        FillR(dc, 30, y + 10, 33, y + 62, bcol);
        DrawTextLeft(dc, s_fSmall, NAME[i], 44, y + 20, C_SUB);
        DrawTextRight(dc, s_fTitle, val[i], 764, y + 20, vcol[i]);
        DrawHLine(dc, 44, 764, y + 37, C_FRAME_D);
        DrawTextLeftTrunc(dc, s_fSmall, DESC[i], 44, y + 54, 720, C_LABEL);
    }
    DrawBtn(dc, 16, 386, 784, 436, L"导出统计 CSV（本次 / 累计 / 上次行程）", s_fHead, 1);
    if (s_toastUntil && GetTickCount() < s_toastUntil) {
        RoundBox(dc, 150, 62, 650, 100, 19, C_PANEL, C_ACCENT, 1);
        DrawCentered(dc, s_fBody, s_toast, 400, 81, C_YEL);
    }
    if (s_themeModal) ComposeThemeModal(dc);
    else if (s_calibOpen) ComposeCalibModal(dc);
}

static void StatTile(HDC dc, int l, int t, int r, int b, const WCHAR *lab, const WCHAR *val, const WCHAR *unit, COLORREF vc, int accent)
{
    int th = b - t, labCy, valCy, vw;
    RoundBox(dc, l, t, r, b, 7, C_ROW, C_FRAME_D, 1);
    FillR(dc, l + 12, t + 10, l + 15, b - 10, accent ? C_ACCENT : C_ACC_DIM);
    labCy = t + ((th * 26 / 100 > 13) ? (th * 26 / 100) : 13);
    valCy = t + th - ((th * 30 / 100 > 17) ? (th * 30 / 100) : 17);
    DrawTextLeft(dc, s_fSmall, lab, l + 22, labCy, C_SUB);
    DrawTextLeft(dc, s_fNum24, val, l + 22, valCy, vc);
    if (unit && unit[0]) {
        vw = (AA_Width8(6, val) + 128) >> 8;
        DrawTextLeft(dc, s_fSmall, unit, l + 22 + vw + 5, valCy, C_LABEL);
    }
}

static int StatCfgGet(const char *key, int defVal)
{
    WCHAR cfg[MAX_PATH];
    if (!GpFindConfig(cfg)) App_MakePath(cfg, MAX_PATH, L"config.ini");
    return CfgReadIntKey(cfg, key, defVal);
}

static void StatCfgSet(const char *key, int val)
{
    WCHAR cfg[MAX_PATH];
    if (!GpFindConfig(cfg)) App_MakePath(cfg, MAX_PATH, L"config.ini");
    if (!CfgWriteIntKey(cfg, key, val)) Toast(L"写入 config.ini 失败");
}

static void StatToggleTile(HDC dc, int l, int t, int r, int b, const WCHAR *label, int on)
{
    int tw = 40, th = 22, tx = r - 14 - tw, ty = (t + b - th) / 2;
    int dx = on ? tx + tw - 18 : tx + 4;
    RoundBox(dc, l, t, r, b, 17, C_ROW, C_FRAME_D, 1);
    FillR(dc, l + 14, (t + b) / 2 - 8, l + 17, (t + b) / 2 + 8, C_ACC_DIM);
    DrawTextLeft(dc, s_fSmall, label, l + 26, (t + b) / 2, C_SUB);
    if (on) RoundBox(dc, tx, ty, tx + tw, ty + th, 11, C_GREEN, C_GREEN, 1);
    else RoundBox(dc, tx, ty, tx + tw, ty + th, 11, C_BTN, C_FRAME, 1);
    RoundBox(dc, dx, ty + 4, dx + 14, ty + 18, 7, on ? C_TEXT : C_SUB, on ? C_TEXT : C_SUB, 1);
    DrawTextRight(dc, s_fSmall, on ? L"已开启" : L"已关闭", tx - 10, (t + b) / 2, on ? C_GREEN : C_SUB);
}

static void ComposeStats(HDC dc)
{
    static const WCHAR *const HINT = L"累计跨重启保留；重启/断电后本次行程自动归档为上次行程";
    StatData st;
    HistTrip hist[HIST_MAX];
    int hn, hi = 0;
    WCHAR buf[192], km[40], du[40], val[40];
    int maxI, avgI, avgOk, hasLast;
    int y0 = 58, h0 = 112, y1 = 178, h1 = 66, y2 = 250, h2 = 58;
    int innerL = 26, innerR = 774, gap = 8;
    StatsLoad(&st);
    hn = ShistLoad(hist, HIST_MAX);
    if (s_statHistIdx >= hn) s_statHistIdx = 0;
    if (hn > 0) hi = s_statHistIdx;
    ComposeHeader(dc, L"统计设置", 0);

    /* 1) 本次行程：最高 / 平均 / 里程 / 时间 四个仪表瓦片 */
    RoundBox(dc, 16, y0, 784, y0 + h0, 14, C_PANEL, C_FRAME, 1);
    FillR(dc, 28, y0 + 11, 31, y0 + 29, C_ACCENT);
    DrawTextLeft(dc, s_fTitle, L"本次行程", 40, y0 + 20, C_TEXT);
    maxI = (int)(st.max_speed + 0.5); if (maxI < 0) maxI = 0; if (maxI > 999) maxI = 999;
    avgOk = (st.moving_s >= 3.0 && st.trip_m > 5.0);
    avgI = avgOk ? (int)((st.trip_m / 1000.0) / (st.moving_s / 3600.0) + 0.5) : 0;
    {
        int areaTop = y0 + 30, areaBot = y0 + h0 - 24, tileH = areaBot - areaTop, tt, tw;
        WCHAR sMax[16], sAvg[16], sDist[24];
        if (tileH > 74) tileH = 74;
        if (tileH < 40) tileH = 40;
        tt = areaTop + (areaBot - areaTop - tileH) / 2;
        tw = (innerR - innerL - gap * 3) / 4;
        wsprintfW(sMax, L"%d", maxI);
        if (avgOk) wsprintfW(sAvg, L"%d", avgI); else w_copy(sAvg, 16, L"--");
        wsprintfW(sDist, L"%.1f", st.trip_m / 1000.0);
        FmtDurHM(du, 40, st.moving_s);
        StatTile(dc, innerL, tt, innerL + tw, tt + tileH, L"最高时速", sMax, L"km/h", C_ACCENT, 1);
        StatTile(dc, innerL + (tw + gap), tt, innerL + 2 * tw + gap, tt + tileH, L"平均时速", sAvg, L"km/h", C_TEXT, 0);
        StatTile(dc, innerL + 2 * (tw + gap), tt, innerL + 3 * tw + 2 * gap, tt + tileH, L"本次里程", sDist, L"km", C_TEXT, 0);
        StatTile(dc, innerL + 3 * (tw + gap), tt, innerL + 4 * tw + 3 * gap, tt + tileH, L"行驶时间", du, L"", C_TEXT, 0);
    }
    if (st.gap_count > 0)
        wsprintfW(buf, L"GPS 丢失 %u 次 · 累计 %d 秒（丢失期间已冻结里程/计时）", st.gap_count, (int)st.gps_gap_s);
    else
        w_copy(buf, 192, L"GPS 信号正常 · 无丢失记录");
    DrawTextLeft(dc, s_fSmall, buf, 30, y0 + h0 - 10, st.gap_count > 0 ? C_YEL : C_LABEL);

    /* 2) 累计统计：总里程 / 总行驶时间 两个横向指标格 */
    RoundBox(dc, 16, y1, 784, y1 + h1, 14, C_PANEL, C_FRAME, 1);
    FillR(dc, 28, y1 + 11, 31, y1 + 29, C_ACCENT);
    DrawTextLeft(dc, s_fTitle, L"累计统计", 40, y1 + 20, C_TEXT);
    wsprintfW(buf, L"共 %u 次行程", st.trip_count);
    DrawTextRight(dc, s_fSmall, buf, 770, y1 + 20, C_SUB);
    {
        int ctop = y1 + 30, cbot = y1 + h1 - 8, ch = cbot - ctop, ct, cy, cw = (innerR - innerL - gap) / 2;
        int l2, r2;
        if (ch > 42) ch = 42;
        if (ch < 24) ch = 24;
        ct = ctop + (cbot - ctop - ch) / 2;
        cy = ct + ch / 2;
        RoundBox(dc, innerL, ct, innerL + cw, ct + ch, 7, C_ROW, C_FRAME_D, 1);
        FillR(dc, innerL + 12, ct + 8, innerL + 15, ct + ch - 8, C_ACC_DIM);
        DrawTextLeft(dc, s_fSmall, L"总里程", innerL + 22, cy, C_SUB);
        FmtKm1(km, 40, st.total_m);
        DrawTextRight(dc, s_fNum24, km, innerL + cw - 14, cy, C_ACCENT);
        l2 = innerL + cw + gap; r2 = l2 + cw;
        RoundBox(dc, l2, ct, r2, ct + ch, 7, C_ROW, C_FRAME_D, 1);
        FillR(dc, l2 + 12, ct + 8, l2 + 15, ct + ch - 8, C_ACC_DIM);
        DrawTextLeft(dc, s_fSmall, L"总行驶时间", l2 + 22, cy, C_SUB);
        FmtDurHM(du, 40, st.total_moving_s);
        DrawTextRight(dc, s_fNum24, du, r2 - 14, cy, C_ACCENT);
    }

    /* 3) 最近行程（最多 5 条，点按卡片切换）；无记录时显示说明 */
    RoundBox(dc, 16, y2, 784, y2 + h2, 14, C_PANEL, C_FRAME, 1);
    FillR(dc, 28, y2 + 11, 31, y2 + 29, C_ACCENT);
    DrawTextLeft(dc, s_fTitle, hn > 1 ? L"最近行程" : L"上次行程", 40, y2 + 20, C_TEXT);
    if (hn > 1) {
        wsprintfW(buf, L"第 %d/%d 次 · 点按切换", s_statHistIdx + 1, hn);
        DrawTextRight(dc, s_fSmall, buf, 770, y2 + 20, C_SUB);
    }
    hasLast = (hn > 0) || (st.last_trip_m > 0.5 || st.last_trip_moving_s > 0.5 || st.last_trip_max_speed > 0.5f);
    if (hasLast) {
        int ltop = y2 + 30, lbot = y2 + h2 - 5, lh = lbot - ltop, lt, cy, cw = (innerR - innerL - gap * 2) / 3;
        int l;
        double hm = hn > 0 ? hist[hi].trip_m : st.last_trip_m;
        double hmv = hn > 0 ? hist[hi].moving_s : st.last_trip_moving_s;
        double hmx = hn > 0 ? hist[hi].max_speed : (double)st.last_trip_max_speed;
        if (lh > 40) lh = 40;
        if (lh < 24) lh = 24;
        lt = ltop + (lbot - ltop - lh) / 2;
        cy = lt + lh / 2;
        FmtKm1(km, 40, hm);
        l = innerL;
        RoundBox(dc, l, lt, l + cw, lt + lh, 7, C_ROW, C_FRAME_D, 1);
        FillR(dc, l + 12, lt + 8, l + 15, lt + lh - 8, C_ACC_DIM);
        DrawTextLeft(dc, s_fSmall, L"里程", l + 22, cy, C_SUB);
        DrawTextRight(dc, s_fNum22, km, l + cw - 14, cy, C_TEXT);
        FmtDurHM(du, 40, hmv);
        l = innerL + cw + gap;
        RoundBox(dc, l, lt, l + cw, lt + lh, 7, C_ROW, C_FRAME_D, 1);
        FillR(dc, l + 12, lt + 8, l + 15, lt + lh - 8, C_ACC_DIM);
        DrawTextLeft(dc, s_fSmall, L"行驶", l + 22, cy, C_SUB);
        DrawTextRight(dc, s_fNum22, du, l + cw - 14, cy, C_TEXT);
        wsprintfW(val, L"%d km/h", (int)(hmx + 0.5));
        l = innerL + 2 * (cw + gap);
        RoundBox(dc, l, lt, l + cw, lt + lh, 7, C_ROW, C_FRAME_D, 1);
        FillR(dc, l + 12, lt + 8, l + 15, lt + lh - 8, C_ACC_DIM);
        DrawTextLeft(dc, s_fSmall, L"最高", l + 22, cy, C_SUB);
        DrawTextRight(dc, s_fNum22, val, l + cw - 14, cy, C_TEXT);
    } else {
        DrawTextLeft(dc, s_fSmall, L"暂无已归档行程（设备重启/断电后自动归档上次行程）", 30, y2 + 30 + (h2 - 30) / 2, C_LABEL);
    }

    /* 4) 两个开关：停车 10 分钟自动归档本次 / 重启清零全部统计 */
    StatToggleTile(dc, 16, 314, 394, 348, L"停车 10 分钟自动归档", StatCfgGet("auto_archive", 0) != 0);
    StatToggleTile(dc, 406, 314, 784, 348, L"重启清零全部统计", StatCfgGet("stats_clear_on_boot", 0) != 0);
    DrawCentered(dc, s_fSmall, HINT, 400, 365, C_LABEL);

    /* 操作按钮：归档本次 / 清零本次（二次确认） / 清零累计（二次确认） */
    DrawBtn(dc, 16, 386, 260, 436, L"归档本次", s_fHead, 1);
    DrawBtn(dc, 268, 386, 516, 436, s_statConfirm == 1 ? L"再点确认清本次" : L"清零本次", s_fHead, 1);
    DrawBtn(dc, 524, 386, 784, 436, s_statConfirm == 2 ? L"再点确认清累计" : L"清零累计", s_fHead, 1);
}

static void ComposeAbout(HDC dc)
{
    static const WCHAR *const LAB[10] = {
        L"应用名称", L"当前版本", L"适配平台", L"界面主题",
        L"核心功能", L"硬件性能", L"隐私说明", L"制作信息", L"GitHub 仓库", L"问题反馈"
    };
    static const WCHAR *const VAL[10] = {
        L"GPS测速（GPSSpeed）",
        APP_VERSION,
        L"Windows CE 6.0 · ARMv4T–ARMv7 · 800×480 及以上缩放",
        L"8 套主题皮肤 · 8 张配套开机画面 · 深色设置界面",
        L"GPS测速 · 统计断电保存/清零 · 硬件/文件/GNSS/NMEA 日志",
        L"9 项系统信息 · 本机实测跑分 · WinCE 处理器性能排行",
        L"全部功能本机离线运行，不联网、不上传，不读取设备身份与通讯信息",
        L"GPS测速 · WinCE 6.0 原生开发 · 自渲染抗锯齿字库",
        L"https://github.com/hsdcy/GPSSpeed",
        L"导出 feedback.txt（版本+配置+模板）›"
    };
    int i, y;
    ComposeHeader(dc, L"关于详情", 0);
    for (i = 0; i < 10; i++) {
        y = 60 + i * 38;
        RoundBox(dc, 16, y, 784, y + 36, 8, C_ROW, C_FRAME_D, 1);
        FillR(dc, 24, y + 8, 27, y + 28, (i % 2 == 0) ? C_ACCENT : C_ACC_DIM);
        DrawTextLeft(dc, s_fSmall, LAB[i], 40, y + 18, C_SUB);
        DrawTextLeftTrunc(dc, s_fBody, VAL[i], 146, y + 18, 624, (i == 8 || i == 9) ? C_ACCENT : C_TEXT);
    }
    DrawCentered(dc, s_fSmall, L"点击左上角返回设置首页", 400, 458, C_LABEL);
}

#define TEXT_LINES 12
static const WCHAR *const KB_LOWER[4] = {
    L"1234567890", L"qwertyuiop", L"asdfghjkl=", L"zxcvbnm.-_"
};
static const WCHAR *const KB_UPPER[4] = {
    L"1234567890", L"QWERTYUIOP", L"ASDFGHJKL=", L"ZXCVBNM.-_"
};
static const WCHAR *const KB_SYMBOL[4] = {
    L"!@#$%^&*()", L"[]{}<>?/\\|", L",;:'\"~`+=_", L"_-()[]{}<>"
};

static void DrawKeyboardOverlay(HDC dc, const WCHAR *title)
{
    int r, c;
    const WCHAR *const *rows = s_kbMode == 0 ? KB_LOWER : (s_kbMode == 1 ? KB_UPPER : KB_SYMBOL);
    const WCHAR *modeLbl = s_kbMode == 0 ? L"小写" : (s_kbMode == 1 ? L"大写" : L"符号");
    RoundBox(dc, 40, 62, 760, 406, 14, C_PANEL, C_ACCENT, 2);
    DrawTextLeft(dc, s_fTitle, title, 70, 92, C_TEXT);
    DrawTextRight(dc, s_fSmall, L"点「小写/大写/符号」切换键盘", 732, 94, C_LABEL);
    RoundBox(dc, 70, 108, 730, 152, 8, C_ROW, C_ACCENT, 1);
    {
        WCHAR shown[560];
        int n = w_len(s_inputBuf);
        const WCHAR *src = s_inputBuf;
        if (n > 40) src += n - 40;   /* 长文本显示末尾，便于看到刚输入的字符 */
        w_copy(shown, 560, src);
        w_cat(shown, 560, L"|");
        if (n == 0)
            DrawTextLeft(dc, s_fBody, s_inputMode == 3 ? L"输入文本…" : L"输入名称…", 86, 130, C_LABEL);
        else
            DrawTextLeftTrunc(dc, s_fHead, shown, 86, 130, 628, C_YEL);
    }
    for (r = 0; r < 4; r++) {
        for (c = 0; c < 10; c++) {
            WCHAR one[2];
            int x = 70 + c * 66, y = 164 + r * 38;
            one[0] = rows[r][c]; one[1] = 0;
            DrawBtn(dc, x, y, x + 62, y + 34, one, s_fHead, 1);
        }
    }
    DrawBtn(dc, 70, 320, 176, 366, L"空格", s_fHead, 1);
    DrawBtn(dc, 184, 320, 286, 366, L"删除", s_fHead, 1);
    DrawBtn(dc, 294, 320, 394, 366, L"清空", s_fHead, w_len(s_inputBuf) > 0);
    DrawBtn(dc, 402, 320, 504, 366, modeLbl, s_fHead, 1);
    DrawBtn(dc, 512, 320, 614, 366, L"取消", s_fHead, 1);
    DrawBtn(dc, 622, 320, 730, 366, L"确定", s_fHead, s_inputMode == 3 || w_len(s_inputBuf) > 0);
}

static void ApplyInputConfirm(void)
{
    if (s_inputMode == 1) { DoRenameSelected(); return; }
    if (s_inputMode == 2) { DoCreateFolder(); return; }
    if (s_inputMode == 3) {
        int idx = s_editLineIdx;
        if (ReplaceTextLine(idx, s_inputBuf)) {
            int target = idx < s_textLineN ? idx : s_textLineN - 1;
            if (target >= 0) s_textTop = (target / TEXT_LINES) * TEXT_LINES;
            Toast(L"已修改，点「保存」写入文件");
        }
        s_inputMode = 0;
    }
}

/* 屏幕键盘点击统一处理：返回 1 表示事件被弹窗消费 */
static int HandleKeyboardClick(int x, int y)
{
    int r, c;
    const WCHAR *const *rows;
    if (!s_inputMode) return 0;
    rows = s_kbMode == 0 ? KB_LOWER : (s_kbMode == 1 ? KB_UPPER : KB_SYMBOL);
    for (r = 0; r < 4; r++) {
        for (c = 0; c < 10; c++) {
            int kx = 70 + c * 66, ky = 164 + r * 38;
            if (InRect(x, y, kx, ky, kx + 62, ky + 34)) {
                InputAppend(rows[r][c]);
                return 1;
            }
        }
    }
    if (InRect(x, y, 70, 320, 176, 366)) { InputAppend(L' '); return 1; }
    if (InRect(x, y, 184, 320, 286, 366)) { InputBackspace(); return 1; }
    if (InRect(x, y, 294, 320, 394, 366)) { s_inputBuf[0] = 0; return 1; }
    if (InRect(x, y, 402, 320, 504, 366)) { s_kbMode = (s_kbMode + 1) % 3; return 1; }
    if (InRect(x, y, 512, 320, 614, 366)) { s_inputMode = 0; return 1; }
    if (InRect(x, y, 622, 320, 730, 366)) {
        if (s_inputMode == 3 || w_len(s_inputBuf) > 0) ApplyInputConfirm();
        return 1;
    }
    return 1;   /* 弹窗期间屏蔽底层点击 */
}

static void ComposeFiles(HDC dc)
{
    int i;
    ComposeHeader(dc, L"文件管理", 1);
    /* 路径 / 提示行 + 右侧页码 */
    if (s_toastUntil && GetTickCount() < s_toastUntil) {
        DrawCentered(dc, s_fBody, s_toast, 400, 76, C_YEL);
    } else {
        WCHAR line[MAX_PATH + 16];
        w_copy(line, MAX_PATH + 16, L"位置: ");
        w_cat(line, MAX_PATH + 16, s_curDir);
        DrawTextLeftTrunc(dc, s_fBody, line, 18, 76, 588, C_ACCENT);
    }
    {
        int pages = (s_entN + FILE_ROWS - 1) / FILE_ROWS; if (pages < 1) pages = 1;
        int cur = s_top / FILE_ROWS + 1;
        WCHAR pb[32];
        wsprintfW(pb, L"第 %d/%d 页", cur, pages);
        DrawTextRight(dc, s_fSmall, pb, 782, 76, C_SUB);
    }
    /* 驱动器快捷按钮 */
    {
        int gap = 8, x = 16, w;
        w = (768 - (s_driveN - 1) * gap) / (s_driveN > 0 ? s_driveN : 1);
        for (i = 0; i < s_driveN; i++) {
            int l = x + i * (w + gap), r = l + w;
            int act = PathIsUnder(s_curDir, s_drives[i]);
            WCHAR lbl[48];
            if (s_drives[i][0] == L'\\' && s_drives[i][1] == 0) w_copy(lbl, 48, L"根目录");
            else w_copy(lbl, 48, s_drives[i] + 1);
            if (act) DrawGlassPill(dc, l, 96, r, 132, C_ACCENT, 70, 46, 235, 92, 130);
            else DrawGlassPill(dc, l, 96, r, 132, C_ACCENT, 30, 22, 190, 56, 82);
            DrawCentered(dc, s_fHead, lbl, (l + r) / 2, 114, act ? C_ACCENT : C_SUB);
        }
    }
    /* 文件列表 6 行 */
    for (i = 0; i < FILE_ROWS; i++) {
        int idx = s_top + i, y = ROW_Y0 + i * ROW_H;
        int l = 16, t = y, r = 784, b = y + FILE_ITEM_H, cy = y + FILE_ITEM_H / 2;
        if (idx >= s_entN) break;
        if (idx == s_sel) RoundBox(dc, l, t, r, b, 10, C_BTNHI, C_ACCENT, 1);
        else RoundBox(dc, l, t, r, b, 10, C_ROW, C_FRAME_D, 1);
        /* 图标（与 Android EntryView 文件列表同几何：文件夹 20×15 + 标签，文件 16×19 文档框） */
        if (s_ent[idx].isDir) {
            RoundBox(dc, 28, cy - 7, 48, cy + 8, 3, C_YEL, C_YEL, 1);
            FillR(dc, 28, cy - 9, 40, cy - 5, C_YEL);
        } else {
            const WCHAR *ext = ExtOf(s_ent[idx].name);
            COLORREF ic = C_SUB;
            if (IsEqI(ext, L"exe")) ic = C_ACCENT;
            else if (IsEqI(ext, L"txt") || IsEqI(ext, L"ini") || IsEqI(ext, L"cfg") || IsEqI(ext, L"md") ||
                     IsEqI(ext, L"log") || IsEqI(ext, L"csv") || IsEqI(ext, L"xml")) ic = C_GREEN;
            RoundBox(dc, 30, cy - 10, 46, cy + 9, 3, RGB(8, 20, 32), ic, 1);
            FillR(dc, 35, cy - 2, 41, cy, ic);
            FillR(dc, 35, cy + 3, 41, cy + 5, ic);
        }
        DrawTextLeftTrunc(dc, s_fBody, s_ent[idx].name, 58, cy, 450, C_TEXT);
        if (s_ent[idx].isDir) {
            DrawTextRight(dc, s_fSmall, L"文件夹", 760, cy, C_YEL);
        } else {
            WCHAR sb[32];
            if (s_ent[idx].sizeKb < 1024) wsprintfW(sb, L"%lu KB", s_ent[idx].sizeKb);
            else wsprintfW(sb, L"%lu.%lu MB", s_ent[idx].sizeKb / 1024, (s_ent[idx].sizeKb % 1024) * 10 / 1024);
            DrawTextRight(dc, s_fNum18, sb, 760, cy, C_SUB);
        }
    }
    if (s_entN == 0) {
        if (s_dirDenied) {
            RoundBox(dc, 120, 200, 680, 286, 10, C_ROW, C_FRAME_D, 1);
            DrawCentered(dc, s_fHead, L"无权限读取该目录", 400, 228, C_LABEL);
            DrawCentered(dc, s_fSmall, L"请用桌面「我的设备」查看，或以更高权限运行", 400, 260, C_SUB);
        } else {
            DrawCentered(dc, s_fBody, L"（空文件夹）", 400, 240, C_LABEL);
        }
    }

    /* 底部两行操作栏 */
    DrawBtn(dc, 16, 350, 163, 394, L"打开", s_fHead, s_sel >= 0 && s_sel < s_entN);
    DrawBtn(dc, 171, 350, 318, 394, L"复制", s_fHead, s_sel >= 0 && s_sel < s_entN);
    DrawBtn(dc, 326, 350, 473, 394, L"粘贴", s_fHead, s_clipPath[0] != 0);
    DrawBtn(dc, 481, 350, 628, 394, L"删除", s_fHead, s_sel >= 0 && s_sel < s_entN);
    DrawBtn(dc, 636, 350, 784, 394, L"属性", s_fHead, s_sel >= 0 && s_sel < s_entN);
    DrawBtn(dc, 16, 402, 200, 450, L"新建文件夹", s_fHead, 1);
    DrawBtn(dc, 208, 402, 352, 450, L"重命名", s_fHead, s_sel >= 0 && s_sel < s_entN);
    DrawBtn(dc, 360, 402, 500, 450, L"上级", s_fHead, !(w_len(s_curDir) == 1 && s_curDir[0] == L'\\'));
    DrawBtn(dc, 508, 402, 642, 450, L"上页", s_fHead, s_top > 0);
    DrawBtn(dc, 650, 402, 784, 450, L"下页", s_fHead, s_top + FILE_ROWS < s_entN);

    /* 输入弹窗（内置屏幕键盘，避免依赖 WinCE 输入法面板） */
    if (s_inputMode && !s_confirm && !s_attrShow) {
        DrawKeyboardOverlay(dc, s_inputMode == 1 ? L"重命名" : L"新建文件夹");
        return;
    }

    /* 属性弹窗 */
    if (s_attrShow && !s_confirm && s_sel >= 0 && s_sel < s_entN) {
        FEntry *e = &s_ent[s_sel];
        WCHAR type[80], sz[40], mt[64], attrs[96], full[MAX_PATH];
        FILETIME lf;
        SYSTEMTIME st;
        const WCHAR *ext;
        w_copy(type, 80, e->isDir ? L"文件夹" : L"文件");
        if (!e->isDir) {
            ext = ExtOf(e->name);
            if (ext[0]) { w_cat(type, 80, L"  "); w_cat(type, 80, ext); }
        }
        FormatEntrySize(e, sz, 40);
        memset(&st, 0, sizeof(st));
        if (FileTimeToLocalFileTime(&e->mtime, &lf) && FileTimeToSystemTime(&lf, &st))
            wsprintfW(mt, L"%04d-%02d-%02d  %02d:%02d:%02d", st.wYear, st.wMonth, st.wDay, st.wHour, st.wMinute, st.wSecond);
        else w_copy(mt, 64, L"--");
        attrs[0] = 0;
        if (e->attrs & FILE_ATTRIBUTE_READONLY) w_cat(attrs, 96, L"只读 ");
        if (e->attrs & FILE_ATTRIBUTE_HIDDEN) w_cat(attrs, 96, L"隐藏 ");
        if (e->attrs & FILE_ATTRIBUTE_SYSTEM) w_cat(attrs, 96, L"系统 ");
        if (e->attrs & FILE_ATTRIBUTE_ARCHIVE) w_cat(attrs, 96, L"存档 ");
        if (!attrs[0]) w_copy(attrs, 96, L"普通");
        JoinPath(full, MAX_PATH, s_curDir, e->name);
        RoundBox(dc, 100, 76, 700, 420, 14, C_PANEL, C_ACCENT, 2);
        DrawTextLeft(dc, s_fTitle, L"属性", 126, 110, C_TEXT);
        DrawTextLeft(dc, s_fBody, L"名称", 126, 148, C_LABEL);
        DrawTextLeftTrunc(dc, s_fBody, e->name, 220, 148, 448, C_TEXT);
        DrawTextLeft(dc, s_fBody, L"类型", 126, 184, C_LABEL);
        DrawTextLeftTrunc(dc, s_fBody, type, 220, 184, 448, C_TEXT);
        DrawTextLeft(dc, s_fBody, L"大小", 126, 220, C_LABEL);
        DrawTextLeft(dc, s_fBody, sz, 220, 220, C_ACCENT);
        DrawTextLeft(dc, s_fBody, L"修改时间", 126, 256, C_LABEL);
        DrawTextLeft(dc, s_fBody, mt, 220, 256, C_TEXT);
        DrawTextLeft(dc, s_fBody, L"属性", 126, 292, C_LABEL);
        DrawTextLeftTrunc(dc, s_fBody, attrs, 220, 292, 448, C_TEXT);
        DrawTextLeft(dc, s_fBody, L"路径", 126, 328, C_LABEL);
        DrawTextLeftTrunc(dc, s_fSmall, full, 126, 358, 548, C_SUB);
        DrawBtn(dc, 300, 376, 500, 410, L"关闭", s_fHead, 1);
        return;
    }

    /* 删除确认弹窗 */
    if (s_confirm && s_sel >= 0 && s_sel < s_entN) {
        RoundBox(dc, 150, 140, 650, 340, 16, C_PANEL, C_RED, 2);
        DrawCentered(dc, s_fTitle, L"删除所选项目？", 400, 182, C_TEXT);
        DrawTextLeftTrunc(dc, s_fBody, s_ent[s_sel].name, 190, 222, 420, C_YEL);
        DrawCentered(dc, s_fSmall, L"删除后不可恢复，请确认", 400, 254, C_SUB);
        DrawBtn(dc, 190, 282, 390, 326, L"确认删除", s_fHead, 1);
        DrawBtn(dc, 410, 282, 610, 326, L"取消", s_fHead, 1);
    }
}

static void ComposeText(HDC dc)
{
    int i, cy;
    ComposeHeader(dc, s_textFile, 0);
    if (s_textEditable) {
        const WCHAR *st = s_textEdit ? (s_textDirty ? L"编辑中·未保存" : L"编辑中") : L"可编辑";
        DrawTextRight(dc, s_fSmall, st, 778, 28, s_textEdit ? C_YEL : C_SUB);
    }
    if (s_textBuf) {
        for (i = 0; i < TEXT_LINES; i++) {
            int li = s_textTop + i;
            if (li >= s_textLineN) break;
            cy = 76 + i * 28;
            if (s_textEdit) {
                if (li == s_editLineIdx && s_inputMode == 3)
                    RoundBox(dc, 14, cy - 13, 786, cy + 13, 6, C_BTNHI, C_ACCENT, 1);
                else
                    RoundBox(dc, 14, cy - 13, 786, cy + 13, 6, C_ROW, C_FRAME_D, 1);
                DrawTextLeftTrunc(dc, s_fText, s_textBuf + s_textLineOff[li], 24, cy, 752, C_TEXT);
            } else {
                DrawTextLeftTrunc(dc, s_fText, s_textBuf + s_textLineOff[li], 24, cy, 752, C_TEXT);
            }
        }
    }
    {
        int pages = (s_textLineN + TEXT_LINES - 1) / TEXT_LINES; if (pages < 1) pages = 1;
        int cur = s_textTop / TEXT_LINES + 1;
        WCHAR pb[32];
        wsprintfW(pb, L"第 %d/%d 页", cur, pages);
        if (s_textEdit) {
            DrawBtn(dc, 16, 404, 120, 458, L"保存", s_fHead, 1);
            DrawBtn(dc, 128, 404, 232, 458, L"取消", s_fHead, 1);
            DrawBtn(dc, 240, 404, 344, 458, L"新增行", s_fHead, 1);
        } else if (s_textEditable) {
            DrawBtn(dc, 16, 404, 120, 458, L"编辑", s_fHead, s_textBuf != 0);
        }
        DrawBtn(dc, 380, 404, 470, 458, L"上页", s_fHead, s_textTop > 0);
        DrawBtn(dc, 480, 404, 570, 458, L"下页", s_fHead, s_textTop + TEXT_LINES < s_textLineN);
        DrawCentered(dc, s_fSmall, pb, 660, 431, C_SUB);
    }
    if (s_inputMode == 3) {
        WCHAR title[64];
        if (s_editLineIdx >= s_textLineN) w_copy(title, 64, L"新增一行");
        else wsprintfW(title, L"编辑第 %d 行", s_editLineIdx + 1);
        DrawKeyboardOverlay(dc, title);
    }
}

/* ---------------- WinCE 桌面 ---------------- */
static void ShowDesktop(HWND hwnd)
{
    HWND tb = FindWindowW(L"HHTaskBar", NULL);
    HWND gps = FindWindowW(L"GPSSpeedMainWnd", NULL);
    if (tb) {
        /* explorer 外壳已在运行：恢复任务栏并关闭入口即可看到桌面 */
        ShowWindow(tb, SW_SHOW);
        if (s_taskbar == tb) s_taskbar = 0;
    } else {
        /* 没有外壳进程：启动同目录或系统目录的 explorer.exe */
        WCHAR p[MAX_PATH];
        App_MakePath(p, MAX_PATH, L"explorer.exe");
        if (GetFileAttributesW(p) != 0xFFFFFFFF) LaunchExe(p);
        else if (GetFileAttributesW(L"\\Windows\\explorer.exe") != 0xFFFFFFFF) LaunchExe(L"\\Windows\\explorer.exe");
    }
    /* 通知后台测速主程序：保存统计并退出、不要再隐藏任务栏，让桌面真正显示 */
    if (gps) PostMessageW(gps, WM_APP + 1, 0, 0);
    PostMessage(hwnd, WM_CLOSE, 0, 0);
}

/* ---------------- GPS 端口 / 波特率 / 虚拟端口 检测与设置 ---------------- */
#define GPS_MAX_PORTS 12
#define GPS_PAGE_ROWS 5
#define GPS_MAX_BAUDS 5
#define GPS_ROW_Y0    96
#define GPS_ROW_H     44

typedef struct {
    int num;
    WCHAR name[16];
    int fromReg;
    int state;      /* 0 未检测 1 检测中 2 已找到 3 无数据 4 打不开 */
    DWORD baud;
    WCHAR snip[96];
    DWORD bytes;
    int valid;
} GpsPort;

static const DWORD s_gpBauds[GPS_MAX_BAUDS] = { 9600, 4800, 19200, 38400, 115200 };
static GpsPort s_gpPorts[GPS_MAX_PORTS];
static int s_gpN = 0;
static int s_gpSel = -1;
static int s_gpTop = 0;
static volatile int s_gpScan = 0;
static volatile int s_gpStop = 0;
static volatile int s_gpCur = -1;
static volatile DWORD s_gpCurBaud = 0;
static volatile int s_gpVer = 0;
static int s_gpSeenVer = 0;
static HANDLE s_gpThread = 0;
static WCHAR s_gpCfgPort[16];
static WCHAR s_gpCfgBaud[16];
static int s_gpCfgOk = 0;

static void GpAddPort(int num, int fromReg)
{
    int i;
    for (i = 0; i < s_gpN; i++) {
        if (s_gpPorts[i].num == num) { s_gpPorts[i].fromReg |= fromReg; return; }
    }
    if (s_gpN >= GPS_MAX_PORTS) return;
    memset(&s_gpPorts[s_gpN], 0, sizeof(GpsPort));
    s_gpPorts[s_gpN].num = num;
    s_gpPorts[s_gpN].fromReg = fromReg;
    wsprintfW(s_gpPorts[s_gpN].name, L"COM%d", num);
    s_gpN++;
}

static void BuildGpPorts(void)
{
    HKEY hk;
    DWORD idx = 0;
    int i, j;
    s_gpN = 0; s_gpSel = -1; s_gpTop = 0;
    if (RegOpenKeyExW(HKEY_LOCAL_MACHINE, L"Drivers\\BuiltIn", 0, KEY_READ, &hk) == ERROR_SUCCESS) {
        for (;;) {
            WCHAR sub[64], full[160];
            DWORD slen = 64;
            sub[0] = 0;
            if (RegEnumKeyExW(hk, idx++, sub, &slen, NULL, NULL, NULL, NULL) != ERROR_SUCCESS) break;
            sub[63] = 0;
            wsprintfW(full, L"Drivers\\BuiltIn\\%s", sub);
            {
                HKEY sk;
                if (RegOpenKeyExW(HKEY_LOCAL_MACHINE, full, 0, KEY_READ, &sk) == ERROR_SUCCESS) {
                    WCHAR prefix[16];
                    DWORD idxv = 0, sz, typ;
                    memset(prefix, 0, sizeof(prefix));
                    sz = sizeof(prefix) - sizeof(WCHAR);
                    if (RegQueryValueExW(sk, L"Prefix", NULL, &typ, (LPBYTE)prefix, &sz) == ERROR_SUCCESS &&
                        (typ == REG_SZ || typ == REG_EXPAND_SZ)) {
                        prefix[15] = 0;
                    } else {
                        prefix[0] = 0;
                    }
                    sz = sizeof(idxv);
                    if (RegQueryValueExW(sk, L"Index", NULL, &typ, (LPBYTE)&idxv, &sz) == ERROR_SUCCESS &&
                        IsEqI(prefix, L"COM") && idxv >= 1 && idxv <= 30) {
                        GpAddPort((int)idxv, 1);
                    }
                    RegCloseKey(sk);
                }
            }
        }
        RegCloseKey(hk);
    }
    /* 探测 COM1..COM12：覆盖未登记在注册表或动态创建的串口 / 虚拟串口 */
    for (i = 1; i <= 12; i++) {
        int exist = 0;
        for (j = 0; j < s_gpN; j++) if (s_gpPorts[j].num == i) { exist = 1; break; }
        if (!exist) {
            WCHAR p[16];
            HANDLE h;
            wsprintfW(p, L"COM%d:", i);
            h = CreateFileW(p, GENERIC_READ | GENERIC_WRITE, 0, NULL, OPEN_EXISTING, 0, NULL);
            if (h != INVALID_HANDLE_VALUE) { CloseHandle(h); GpAddPort(i, 0); }
        }
    }
    for (i = 1; i < s_gpN; i++) {
        GpsPort key = s_gpPorts[i];
        j = i - 1;
        while (j >= 0 && s_gpPorts[j].num > key.num) { s_gpPorts[j + 1] = s_gpPorts[j]; j--; }
        s_gpPorts[j + 1] = key;
    }
    s_gpSeenVer = ++s_gpVer;
}

static int NmeaHex(char c)
{
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'A' && c <= 'F') return c - 'A' + 10;
    if (c >= 'a' && c <= 'f') return c - 'a' + 10;
    return -1;
}

/* 严格校验一条完整 NMEA 语句：$TTXXX,...*HH，校验和正确且语句类型已知 */
static int NmeaSentenceValid(const char *s, WCHAR *snip, int cap)
{
    int i, n, star = -1, c1, c2;
    unsigned char cs = 0;
    const char *ty;
    if (!s) return 0;
    n = (int)strlen(s);
    if (n < 10 || s[0] != '$') return 0;
    for (i = 1; i < n; i++) {
        if (s[i] == '*') { star = i; break; }
    }
    if (star < 6 || star + 3 != n) return 0;
    for (i = 1; i < star; i++) {
        unsigned char ch = (unsigned char)s[i];
        if (ch < 32 || ch > 126 || s[i] == '$') return 0;
    }
    for (i = 1; i < star; i++) cs ^= (unsigned char)s[i];
    c1 = NmeaHex(s[star + 1]);
    c2 = NmeaHex(s[star + 2]);
    if (c1 < 0 || c2 < 0) return 0;
    if ((int)cs != ((c1 << 4) | c2)) return 0;
    if (s[1] < 'A' || s[1] > 'Z' || s[2] < 'A' || s[2] > 'Z') return 0;
    if (s[6] != ',') return 0;
    ty = s + 3;
    if (!((ty[0] == 'R' && ty[1] == 'M' && ty[2] == 'C') ||
          (ty[0] == 'G' && ty[1] == 'G' && ty[2] == 'A') ||
          (ty[0] == 'V' && ty[1] == 'T' && ty[2] == 'G') ||
          (ty[0] == 'G' && ty[1] == 'S' && ty[2] == 'V') ||
          (ty[0] == 'G' && ty[1] == 'S' && ty[2] == 'A') ||
          (ty[0] == 'Z' && ty[1] == 'D' && ty[2] == 'A') ||
          (ty[0] == 'G' && ty[1] == 'L' && ty[2] == 'L'))) return 0;
    if (snip && cap > 0) {
        int j;
        for (j = 0; j < cap - 1 && j < n; j++) snip[j] = (WCHAR)(unsigned char)s[j];
        snip[j] = 0;
    }
    return 1;
}

static DWORD WINAPI GpScanThread(LPVOID param)
{
    int i, b;
    (void)param;
    for (i = 0; i < s_gpN; i++) {
        int opened = 0, found = 0;
        if (s_gpStop) break;
        s_gpCur = i;
        s_gpPorts[i].state = 1;
        s_gpPorts[i].baud = 0;
        s_gpPorts[i].snip[0] = 0;
        s_gpVer++;
        for (b = 0; b < GPS_MAX_BAUDS && !s_gpStop && !found; b++) {
            HANDLE h;
            WCHAR path[20];
            wsprintfW(path, L"%s:", s_gpPorts[i].name);
            s_gpCurBaud = s_gpBauds[b];
            s_gpVer++;
            h = CreateFileW(path, GENERIC_READ | GENERIC_WRITE, 0, NULL, OPEN_EXISTING, 0, NULL);
            if (h == INVALID_HANDLE_VALUE) break;   /* 端口打不开：跳过该口 */
            opened = 1;
            {
                DCB dcb;
                COMMTIMEOUTS ct;
                memset(&dcb, 0, sizeof(dcb));
                dcb.DCBlength = sizeof(dcb);
                if (GetCommState(h, &dcb)) {
                    dcb.BaudRate = s_gpBauds[b];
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
                    SetCommState(h, &dcb);
                }
                ct.ReadIntervalTimeout = 10;
                ct.ReadTotalTimeoutMultiplier = 0;
                ct.ReadTotalTimeoutConstant = 30;
                ct.WriteTotalTimeoutMultiplier = 0;
                ct.WriteTotalTimeoutConstant = 0;
                SetCommTimeouts(h, &ct);
                PurgeComm(h, PURGE_RXCLEAR | PURGE_TXCLEAR);
                {
                    DWORD t0 = GetTickCount();
                    char rbuf[256];
                    char lineBuf[192];
                    int llen = 0, valid = 0;
                    DWORD bytes = 0;
                    WCHAR firstSnip[96];
                    firstSnip[0] = 0;
                    s_gpPorts[i].bytes = 0; s_gpPorts[i].valid = 0;
                    while (!s_gpStop) {
                        DWORD el = (DWORD)(GetTickCount() - t0);
                        DWORD window = (bytes == 0) ? 1200 : 2600;
                        DWORD got = 0;
                        DWORD j;
                        if (el >= window) break;
                        if (!ReadFile(h, rbuf, sizeof(rbuf), &got, NULL)) break;
                        if (got == 0) { Sleep(10); continue; }
                        bytes += got;
                        for (j = 0; j < got && valid < 2; j++) {
                            char ch = rbuf[j];
                            if (ch == '\r' || ch == '\n') {
                                if (llen > 0) {
                                    char *ls = lineBuf;
                                    int L;
                                    lineBuf[llen] = 0; llen = 0;
                                    while (*ls == ' ' || *ls == '\t') ls++;
                                    L = (int)strlen(ls);
                                    while (L > 0 && (ls[L - 1] == ' ' || ls[L - 1] == '\t')) ls[--L] = 0;
                                    if (NmeaSentenceValid(ls, firstSnip, 96)) valid++;
                                }
                            } else if (llen < (int)sizeof(lineBuf) - 1) {
                                lineBuf[llen++] = ch;
                            } else {
                                llen = 0;
                            }
                        }
                        s_gpPorts[i].bytes = bytes;
                        s_gpPorts[i].valid = valid;
                        if (valid > 0 && s_gpPorts[i].snip[0] == 0 && firstSnip[0]) w_copy(s_gpPorts[i].snip, 96, firstSnip);
                        s_gpVer++;
                        if (valid >= 2) { found = 1; break; }
                    }
                    s_gpPorts[i].bytes = bytes;
                    s_gpPorts[i].valid = valid;
                }
            }
            CloseHandle(h);
        }
        if (found) { s_gpPorts[i].state = 2; s_gpPorts[i].baud = s_gpCurBaud; }
        else if (s_gpStop) { s_gpPorts[i].state = 0; s_gpPorts[i].baud = 0; s_gpPorts[i].snip[0] = 0; }
        else s_gpPorts[i].state = opened ? 3 : 4;
        s_gpVer++;
    }
    if (s_gpStop) {
        for (i = 0; i < s_gpN; i++) if (s_gpPorts[i].state == 1) s_gpPorts[i].state = 0;
    }
    s_gpCur = -1;
    s_gpScan = 0;
    s_gpVer++;
    return 0;
}

static void GpsScanStop(void)
{
    if (!s_gpScan) {
        s_gpStop = 0;
        /* 线程刚自然结束但句柄尚未回收：此时回收，避免重复启动 */
        if (s_gpThread && WaitForSingleObject(s_gpThread, 0) == WAIT_OBJECT_0) {
            CloseHandle(s_gpThread);
            s_gpThread = 0;
        }
        return;
    }
    s_gpStop = 1;
    if (s_gpThread) {
        DWORD wr = WaitForSingleObject(s_gpThread, 6000);
        if (wr == WAIT_OBJECT_0) {
            CloseHandle(s_gpThread);
            s_gpThread = 0;
        }
        /* 超时则不关闭/不清空句柄，保留给下次回收，避免旧线程仍访问端口数组 */
    }
    s_gpScan = 0;
    s_gpStop = 0;
    s_gpCur = -1;
    s_gpVer++;
}

static void GpsStartScan(void)
{
    int i;
    if (s_gpScan) return;
    if (s_gpN <= 0) { Toast(L"未发现可用 COM 端口"); return; }
    if (s_gpThread) {
        if (WaitForSingleObject(s_gpThread, 0) == WAIT_OBJECT_0) {
            CloseHandle(s_gpThread);
            s_gpThread = 0;
        } else {
            Toast(L"检测线程尚未结束");
            return;
        }
    }
    for (i = 0; i < s_gpN; i++) {
        s_gpPorts[i].state = 0; s_gpPorts[i].baud = 0; s_gpPorts[i].snip[0] = 0;
        s_gpPorts[i].bytes = 0; s_gpPorts[i].valid = 0;
    }
    s_gpSel = -1;
    s_gpStop = 0;
    s_gpScan = 1;
    s_gpCur = -1;
    s_gpThread = CreateThread(NULL, 0, GpScanThread, NULL, 0, NULL);
    if (!s_gpThread) { s_gpScan = 0; Toast(L"检测线程启动失败"); }
    s_gpVer++;
}

/* 找到测速软件的 config.ini（先同目录相对路径，再常见车机存储卡路径） */
static int GpFindConfig(WCHAR *out)
{
    static const WCHAR *const rel[] = {
        L"config.ini",
        L"GPS\\config.ini",
        L"GPS测速_WinCE6_ARMv5\\config.ini",
        L"..\\config.ini",
        L"..\\GPS测速_WinCE6_ARMv5\\config.ini"
    };
    static const WCHAR *const absP[] = {
        L"\\SDMMC\\config.ini",
        L"\\SDMMC\\GPS测速_WinCE6_ARMv5\\config.ini",
        L"\\Storage Card\\config.ini",
        L"\\Storage Card\\GPS测速_WinCE6_ARMv5\\config.ini",
        L"\\NandFlash\\config.ini",
        L"\\NandFlash\\GPS测速_WinCE6_ARMv5\\config.ini",
        L"\\ResidentFlash\\config.ini",
        L"\\ResidentFlash\\GPS测速_WinCE6_ARMv5\\config.ini"
    };
    int i;
    for (i = 0; i < (int)(sizeof(rel) / sizeof(rel[0])); i++) {
        App_MakePath(out, MAX_PATH, rel[i]);
        if (GetFileAttributesW(out) != 0xFFFFFFFF) return 1;
    }
    for (i = 0; i < (int)(sizeof(absP) / sizeof(absP[0])); i++) {
        if (GetFileAttributesW(absP[i]) != 0xFFFFFFFF) { w_copy(out, MAX_PATH, absP[i]); return 1; }
    }
    out[0] = 0;
    return 0;
}

static void GpsReadConfigInfo(void)
{
    WCHAR path[MAX_PATH];
    BYTE *data;
    DWORD sz = 0;
    s_gpCfgOk = 0;
    w_copy(s_gpCfgPort, 16, L"--");
    w_copy(s_gpCfgBaud, 16, L"--");
    if (!GpFindConfig(path)) return;
    data = ReadWholeFile(path, &sz, 65536);
    if (!data) return;
    {
        char *t = (char *)data;
        DWORD i = 0;
        while (i < sz) {
            DWORD st = i, ln;
            while (i < sz && t[i] != '\n' && t[i] != '\r') i++;
            ln = i - st;
            if (ln >= 8 && strncmp(t + st, "comport=", 8) == 0) {
                int v = atoi(t + st + 8);
                if (v >= 1 && v <= 30) wsprintfW(s_gpCfgPort, L"COM%d", v);
                s_gpCfgOk = 1;
            } else if (ln >= 9 && strncmp(t + st, "baudrate=", 9) == 0) {
                int v = atoi(t + st + 9);
                if (v > 0) wsprintfW(s_gpCfgBaud, L"%d", v);
            }
            while (i < sz && (t[i] == '\n' || t[i] == '\r')) i++;
        }
    }
    free(data);
}

static int GpsSaveConfig(const WCHAR *portName, DWORD baud)
{
    WCHAR path[MAX_PATH];
    BYTE *data;
    DWORD sz = 0, on = 0;
    char *out;
    int portNum = 0, wrotePort = 0, wroteBaud = 0, ok = 0;
    if (!GpFindConfig(path)) App_MakePath(path, MAX_PATH, L"config.ini");
    {
        const WCHAR *p = portName;
        while (*p && (*p < L'0' || *p > L'9')) p++;
        while (*p >= L'0' && *p <= L'9') { portNum = portNum * 10 + (int)(*p - L'0'); p++; }
    }
    data = ReadWholeFile(path, &sz, 65536);
    if (!data) sz = 0;
    out = (char *)malloc((size_t)sz * 2 + 256);   /* LF→CRLF 最坏每行多 1 字节，留足余量 */
    if (!out) { free(data); return 0; }
    {
        char *t = (char *)data;
        DWORD i = 0;
        while (i < sz) {
            DWORD st = i, ln;
            while (i < sz && t[i] != '\n' && t[i] != '\r') i++;
            ln = i - st;
            if (ln >= 8 && strncmp(t + st, "comport=", 8) == 0) {
                on += (DWORD)sprintf(out + on, "comport=%d\r\n", portNum);
                wrotePort = 1;
            } else if (ln >= 9 && strncmp(t + st, "baudrate=", 9) == 0) {
                on += (DWORD)sprintf(out + on, "baudrate=%lu\r\n", (unsigned long)baud);
                wroteBaud = 1;
            } else if (ln > 0) {
                memcpy(out + on, t + st, ln); on += ln; out[on++] = '\r'; out[on++] = '\n';
            }
            while (i < sz && (t[i] == '\n' || t[i] == '\r')) i++;
        }
        if (!wrotePort) on += (DWORD)sprintf(out + on, "comport=%d\r\n", portNum);
        if (!wroteBaud) on += (DWORD)sprintf(out + on, "baudrate=%lu\r\n", (unsigned long)baud);
    }
    free(data);
    {
        HANDLE h = CreateFileW(path, GENERIC_WRITE, 0, NULL, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
        if (h != INVALID_HANDLE_VALUE) {
            DWORD wr = 0;
            if (WriteFile(h, out, on, &wr, NULL) && wr == on) ok = 1;
            CloseHandle(h);
        }
    }
    free(out);
    return ok;
}

/* ---------------- NMEA 日志 ---------------- */
static int s_nmeaOn = 0;
static int s_nmeaExists = 0;
static DWORD s_nmeaSize = 0;
static DWORD s_nmeaWriteLo = 0;
static DWORD s_nmeaWriteHi = 0;
static WCHAR s_nmeaMod[40];
static WCHAR s_nmeaLogPath[MAX_PATH];
static int s_nmeaConfirm = 0;
static DWORD s_nmeaPollTick = 0;

static void NmeaFindLogPath(WCHAR *out, int cap)
{
    WCHAR cfg[MAX_PATH];
    int i;
    if (!GpFindConfig(cfg)) App_MakePath(cfg, MAX_PATH, L"config.ini");
    for (i = w_len(cfg) - 1; i >= 0; i--) {
        if (cfg[i] == L'\\' || cfg[i] == L'/') { cfg[i + 1] = 0; break; }
    }
    if (i < 0) App_MakePath(cfg, MAX_PATH, L"");
    w_copy(out, cap, cfg);
    w_cat(out, cap, L"nmea.log");
}

static int CfgReadIntKey(const WCHAR *path, const char *key, int defVal)
{
    BYTE *data;
    DWORD sz = 0;
    size_t klen = strlen(key);
    int out = defVal, found = 0;
    data = ReadWholeFile(path, &sz, 65536);
    if (!data) return defVal;
    {
        char *t = (char *)data;
        DWORD i = 0;
        while (i < sz) {
            DWORD st = i, ln;
            while (i < sz && t[i] != '\n' && t[i] != '\r') i++;
            ln = i - st;
            while (ln > 0 && (t[st] == ' ' || t[st] == '\t')) { st++; ln--; }
            if (ln > (DWORD)klen && strncmp(t + st, key, klen) == 0 && t[st + klen] == '=') {
                out = atoi(t + st + klen + 1);
                found = 1;
            }
            while (i < sz && (t[i] == '\n' || t[i] == '\r')) i++;
        }
    }
    free(data);
    return found ? out : defVal;
}

/* 写入/替换 config.ini 中的整型键值；文件不存在时创建最小配置 */
static int CfgWriteIntKey(const WCHAR *path, const char *key, int val)
{
    BYTE *data = NULL;
    DWORD sz = 0, on = 0;
    char *out;
    int wrote = 0, ok = 0;
    size_t klen = strlen(key);
    data = ReadWholeFile(path, &sz, 65536);
    out = (char *)malloc((size_t)sz * 2 + 512);
    if (!out) { if (data) free(data); return 0; }
    if (data) {
        char *t = (char *)data;
        DWORD i = 0;
        while (i < sz) {
            DWORD st = i, ln;
            while (i < sz && t[i] != '\n' && t[i] != '\r') i++;
            ln = i - st;
            if (ln > (DWORD)klen && strncmp(t + st, key, klen) == 0 && t[st + klen] == '=') {
                on += (DWORD)sprintf(out + on, "%s=%d\r\n", key, val);
                wrote = 1;
            } else if (ln > 0) {
                memcpy(out + on, t + st, ln); on += ln; out[on++] = '\r'; out[on++] = '\n';
            }
            while (i < sz && (t[i] == '\n' || t[i] == '\r')) i++;
        }
        free(data);
    }
    if (!wrote) on += (DWORD)sprintf(out + on, "%s=%d\r\n", key, val);
    {
        HANDLE h = CreateFileW(path, GENERIC_WRITE, 0, NULL, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
        if (h != INVALID_HANDLE_VALUE) {
            DWORD wr = 0;
            if (WriteFile(h, out, on, &wr, NULL) && wr == on) ok = 1;
            CloseHandle(h);
        }
    }
    free(out);
    return ok;
}

static void NmeaFormatSize(DWORD szBytes, WCHAR *out, int cap)
{
    if (szBytes < 1024) wsprintfW(out, L"%lu B", (unsigned long)szBytes);
    else if (szBytes < 1024u * 1024u) wsprintfW(out, L"%lu.%lu KB", (unsigned long)(szBytes / 1024u), (unsigned long)((szBytes % 1024u) * 10u / 1024u));
    else wsprintfW(out, L"%lu.%lu MB", (unsigned long)(szBytes / (1024u * 1024u)), (unsigned long)((szBytes % (1024u * 1024u)) * 10u / (1024u * 1024u)));
}

static void NmeaRefresh(void)
{
    WCHAR cfg[MAX_PATH];
    WIN32_FIND_DATAW fd;
    HANDLE fh;
    if (!GpFindConfig(cfg)) App_MakePath(cfg, MAX_PATH, L"config.ini");
    s_nmeaOn = CfgReadIntKey(cfg, "nmea_log", 0) != 0;
    NmeaFindLogPath(s_nmeaLogPath, MAX_PATH);
    s_nmeaExists = 0; s_nmeaSize = 0; s_nmeaWriteLo = 0; s_nmeaWriteHi = 0;
    w_copy(s_nmeaMod, 40, L"--");
    fh = FindFirstFileW(s_nmeaLogPath, &fd);
    if (fh != INVALID_HANDLE_VALUE) {
        FILETIME lf;
        SYSTEMTIME st;
        s_nmeaExists = 1;
        s_nmeaSize = fd.nFileSizeLow;
        s_nmeaWriteLo = fd.ftLastWriteTime.dwLowDateTime;
        s_nmeaWriteHi = fd.ftLastWriteTime.dwHighDateTime;
        if (FileTimeToLocalFileTime(&fd.ftLastWriteTime, &lf) && FileTimeToSystemTime(&lf, &st))
            wsprintfW(s_nmeaMod, L"%02d:%02d:%02d", st.wHour, st.wMinute, st.wSecond);
        FindClose(fh);
    }
}

static void NmeaSetEnabled(int en)
{
    WCHAR cfg[MAX_PATH];
    if (!GpFindConfig(cfg)) App_MakePath(cfg, MAX_PATH, L"config.ini");
    if (CfgWriteIntKey(cfg, "nmea_log", en ? 1 : 0)) {
        NmeaRefresh();
        Toast(en ? L"NMEA 日志已开启，返回测速后开始记录" : L"NMEA 日志已关闭，返回测速后生效");
    } else {
        Toast(L"写入 config.ini 失败，无法切换日志");
    }
}

static void NmeaClearLogs(void)
{
    WCHAR oldPath[MAX_PATH];
    int failed = 0;
    NmeaFindLogPath(s_nmeaLogPath, MAX_PATH);
    w_copy(oldPath, MAX_PATH, s_nmeaLogPath);
    {
        int n = w_len(oldPath), i;
        for (i = n - 1; i >= 0; i--) {
            if (oldPath[i] == L'.') { w_copy(oldPath + i, MAX_PATH - i, L".old.log"); break; }
        }
    }
    if (GetFileAttributesW(s_nmeaLogPath) != 0xFFFFFFFF) {
        if (!DeleteFileW(s_nmeaLogPath)) failed = 1;
    }
    if (GetFileAttributesW(oldPath) != 0xFFFFFFFF) {
        if (!DeleteFileW(oldPath)) failed = 1;
    }
    s_nmeaConfirm = 0;
    NmeaRefresh();
    Toast(failed ? L"清空失败：日志正被占用，请关闭测速后重试" : L"NMEA 日志已清空");
}

static void ComposeNmea(HDC dc)
{
    WCHAR szText[40];
    ComposeHeader(dc, L"NMEA 日志", 1);

    /* 状态卡片 */
    RoundBox(dc, 16, 66, 784, 178, 14, C_PANEL, C_FRAME_D, 1);
    DrawTextLeft(dc, s_fBody, L"记录状态", 34, 90, C_SUB);
    if (s_nmeaOn) {
        FillR(dc, 142, 82, 147, 98, C_GREEN);
        DrawTextLeft(dc, s_fHead, L"已开启（config.ini nmea_log=1）", 158, 90, C_GREEN);
    } else {
        FillR(dc, 142, 82, 147, 98, C_LABEL);
        DrawTextLeft(dc, s_fHead, L"已停止（config.ini nmea_log=0）", 158, 90, C_SUB);
    }
    DrawTextLeft(dc, s_fBody, L"日志文件", 34, 122, C_SUB);
    if (s_nmeaExists) {
        NmeaFormatSize(s_nmeaSize, szText, 40);
        DrawTextLeft(dc, s_fHead, L"nmea.log", 158, 122, C_TEXT);
        DrawTextLeft(dc, s_fBody, szText, 300, 122, C_ACCENT);
        {
            WCHAR mt[80];
            wsprintfW(mt, L"最后写入 %s", s_nmeaMod);
            DrawTextRight(dc, s_fSmall, mt, 764, 122, C_SUB);
        }
    } else {
        DrawTextLeft(dc, s_fBody, s_nmeaOn ? L"暂无日志文件（返回测速后会自动生成）" : L"暂无日志文件（开启记录并返回测速后生成）",
                     158, 122, C_LABEL);
    }
    DrawTextLeftTrunc(dc, s_fSmall, s_nmeaLogPath, 34, 152, 730, C_LABEL);

    /* 说明 */
    DrawTextLeft(dc, s_fSmall, L"· 开启后由测速主程序把收到的原始 NMEA 语句按行写入 nmea.log", 22, 218, C_SUB);
    DrawTextLeft(dc, s_fSmall, L"· 单文件达到 1 MB 自动轮换为 nmea.old.log，避免占满存储卡", 22, 248, C_SUB);
    DrawTextLeft(dc, s_fSmall, L"· 可在「查看日志」浏览末尾 48 KB，或用文件管理器复制到电脑分析", 22, 278, C_SUB);
    DrawTextLeft(dc, s_fSmall, L"· 修改记录开关后返回测速主界面生效；日志位于 config.ini 同目录", 22, 308, C_LABEL);

    /* 操作按钮 */
    DrawBtn(dc, 16, 344, 250, 396, L"开启记录", s_fHead, !s_nmeaOn);
    DrawBtn(dc, 260, 344, 494, 396, L"停止记录", s_fHead, s_nmeaOn);
    DrawBtn(dc, 504, 344, 784, 396, L"查看日志（末尾 48 KB）", s_fHead, s_nmeaExists && s_nmeaSize > 0);
    DrawBtn(dc, 16, 406, 250, 456, L"清空日志", s_fHead, s_nmeaExists);
    DrawTextRight(dc, s_fSmall, L"日志位于 config.ini 同目录", 782, 430, C_LABEL);

    if (s_nmeaConfirm) {
        RoundBox(dc, 150, 140, 650, 340, 16, C_PANEL, C_RED, 2);
        DrawCentered(dc, s_fTitle, L"清空 NMEA 日志？", 400, 182, C_TEXT);
        DrawCentered(dc, s_fSmall, L"将删除 nmea.log 与 nmea.old.log，不可恢复", 400, 226, C_SUB);
        DrawBtn(dc, 190, 282, 390, 326, L"确认清空", s_fHead, 1);
        DrawBtn(dc, 410, 282, 610, 326, L"取消", s_fHead, 1);
    }
}

static int s_manOpen = 0, s_manPort = 1, s_manBaudIdx = 1;
static const DWORD s_manBauds[5] = { 4800, 9600, 19200, 38400, 115200 };

static void GpsManualOpen(void)
{
    WCHAR cfg[MAX_PATH];
    int port, baud, i;
    if (!GpFindConfig(cfg)) App_MakePath(cfg, MAX_PATH, L"config.ini");
    port = CfgReadIntKey(cfg, "comport", 1);
    if (port < 1 || port > 9) port = 1;
    baud = CfgReadIntKey(cfg, "baudrate", 9600);
    s_manPort = port;
    s_manBaudIdx = 1;
    for (i = 0; i < 5; i++) if ((int)s_manBauds[i] == baud) { s_manBaudIdx = i; break; }
    s_manOpen = 1;
}

static void ComposeGpsManual(HDC dc)
{
    WCHAR buf[64];
    int i;
    FillR(dc, 0, 0, APP_W, APP_H, RGB(3, 7, 13));
    RoundBox(dc, 180, 100, 620, 380, 16, C_PANEL, C_ACCENT, 2);
    DrawTextLeft(dc, s_fTitle, L"手动设置串口 / 波特率", 208, 132, C_TEXT);
    DrawTextLeft(dc, s_fBody, L"串口号", 208, 184, C_SUB);
    DrawBtn(dc, 300, 160, 360, 200, L"−", s_fHead, 1);
    wsprintfW(buf, L"COM%d", s_manPort);
    DrawCentered(dc, s_fNum24, buf, 440, 180, C_ACCENT);
    DrawBtn(dc, 500, 160, 560, 200, L"+", s_fHead, 1);
    DrawTextLeft(dc, s_fBody, L"波特率", 208, 244, C_SUB);
    DrawBtn(dc, 300, 220, 360, 260, L"−", s_fHead, 1);
    wsprintfW(buf, L"%lu", (unsigned long)s_manBauds[s_manBaudIdx]);
    DrawCentered(dc, s_fNum22, buf, 440, 240, C_ACCENT);
    DrawBtn(dc, 500, 220, 560, 260, L"+", s_fHead, 1);
    DrawCentered(dc, s_fSmall, L"写入测速 config.ini，返回测速后自动生效", 400, 282, C_LABEL);
    DrawBtn(dc, 208, 304, 392, 350, L"保存并应用", s_fHead, 1);
    DrawBtn(dc, 410, 304, 594, 350, L"取消", s_fHead, 1);
    if (s_toastUntil && GetTickCount() < s_toastUntil) DrawCentered(dc, s_fSmall, s_toast, 400, 364, C_YEL);
    (void)i;
}

static void ComposeGps(HDC dc)
{
    int i;
    ComposeHeader(dc, L"GNSS 检测", 1);
    DrawBtn(dc, 412, 8, 544, 48, L"NMEA 日志", s_fHead, 1);
    DrawBtn(dc, 552, 8, 680, 48, L"卫星状态", s_fHead, 1);
    /* 当前测速配置 / 扫描状态 / 提示 */
    if (s_toastUntil && GetTickCount() < s_toastUntil) {
        DrawCentered(dc, s_fBody, s_toast, 400, 76, C_YEL);
    } else {
        WCHAR line[128], st[80];
        if (s_gpCfgOk) wsprintfW(line, L"测速当前配置: %s   %s 波特", s_gpCfgPort, s_gpCfgBaud);
        else w_copy(line, 128, L"未找到测速 config.ini（检测到端口后请放到同目录）");
        DrawTextLeft(dc, s_fSmall, line, 18, 76, s_gpCfgOk ? C_SUB : C_LABEL);
        if (s_gpScan) {
            if (s_gpCur >= 0) wsprintfW(st, L"检测中 %s @ %lu …", s_gpPorts[s_gpCur].name, (unsigned long)s_gpCurBaud);
            else w_copy(st, 80, L"检测中…");
            DrawTextRight(dc, s_fSmall, st, 782, 76, C_ACCENT);
        } else {
            DrawTextRight(dc, s_fSmall, L"含系统与虚拟 COM 口", 782, 76, C_LABEL);
        }
    }
    /* 端口列表 */
    for (i = 0; i < GPS_PAGE_ROWS; i++) {
        int idx = s_gpTop + i;
        int y = GPS_ROW_Y0 + i * GPS_ROW_H;
        int cy = y + 19;
        if (idx >= s_gpN) break;
        RoundBox(dc, 16, y, 784, y + 38, 8, (idx == s_gpSel) ? C_BTNHI : C_ROW,
                 (idx == s_gpSel) ? C_ACCENT : C_LINE, 1);
        DrawTextLeft(dc, s_fHead, s_gpPorts[idx].name, 34, cy, C_TEXT);
        {
            WCHAR stt[40];
            COLORREF col = C_LABEL;
            switch (s_gpPorts[idx].state) {
            case 1: w_copy(stt, 40, L"检测中…"); col = C_ACCENT; break;
            case 2: wsprintfW(stt, L"已找到 GPS  %lu", (unsigned long)s_gpPorts[idx].baud); col = C_GREEN; break;
            case 3: w_copy(stt, 40, L"无 NMEA 数据"); col = C_YEL; break;
            case 4: w_copy(stt, 40, L"打不开"); col = C_RED; break;
            default: w_copy(stt, 40, L"未检测"); col = C_LABEL; break;
            }
            DrawTextLeft(dc, s_fBody, stt, 132, cy, col);
        }
        if (s_gpPorts[idx].state == 2) DrawTextRightTrunc(dc, s_fNum18, s_gpPorts[idx].snip, 770, cy, 300, C_SUB);
        else DrawTextRight(dc, s_fSmall, s_gpPorts[idx].fromReg ? L"注册表" : L"探测", 770, cy, C_LABEL);
    }
    /* 选中项详情 */
    RoundBox(dc, 16, 322, 784, 376, 14, C_PANEL, C_FRAME_D, 1);
    {
        WCHAR det[256];
        if (s_gpSel >= 0 && s_gpSel < s_gpN) {
            GpsPort *pp = &s_gpPorts[s_gpSel];
            if (pp->state == 2) wsprintfW(det, L"%s @ %lu：读取 %lu 字节，有效 %d 条：%s", pp->name, (unsigned long)pp->baud, (unsigned long)pp->bytes, pp->valid, pp->snip);
            else if (pp->state == 1) wsprintfW(det, L"%s 正在检测…", pp->name);
            else if (pp->state == 3) wsprintfW(det, L"%s 可打开但未收到 NMEA 数据（可能波特率不符或该口没有 GPS）", pp->name);
            else if (pp->state == 4) wsprintfW(det, L"%s 打不开（端口不存在或被占用）", pp->name);
            else wsprintfW(det, L"%s 未检测，点「开始检测」", pp->name);
        } else {
            w_copy(det, 256, L"选择已找到 GPS 的端口，再点「设为测速端口」写入测速 config.ini");
        }
        DrawTextLeftTrunc(dc, s_fSmall, det, 30, 349, 738, C_SUB);
    }
    /* 底部按钮 */
    DrawBtn(dc, 16, 390, 150, 436, L"开始检测", s_fHead, !s_gpScan && s_gpN > 0);
    DrawBtn(dc, 158, 390, 250, 436, L"停止", s_fHead, s_gpScan);
    DrawBtn(dc, 258, 390, 344, 436, L"手动", s_fHead, 1);
    DrawBtn(dc, 352, 390, 570, 436, L"设为测速端口", s_fHead,
            s_gpSel >= 0 && s_gpSel < s_gpN && s_gpPorts[s_gpSel].state == 2);
    DrawBtn(dc, 578, 390, 662, 436, L"上页", s_fHead, s_gpTop > 0);
    DrawBtn(dc, 670, 390, 754, 436, L"下页", s_fHead, s_gpTop + GPS_PAGE_ROWS < s_gpN);
    DrawCentered(dc, s_fSmall, L"自动按 9600 / 4800 / 19200 / 38400 / 115200 校验 NMEA（每条需通过校验和）判断 GPS 端口", 400, 461, C_LABEL);
    if (s_manOpen) ComposeGpsManual(dc);
}

/* ---------------- 卫星状态 / 搜星频段 / 实时搜到的卫星 ---------------- */
typedef struct { char sys; int prn; int snr; } SatView;

static SatView s_sv[32];
static int s_svN = 0;
static int s_svValid = 0;
static int s_svVer = 0;
static int s_svSeen = 0;
static int s_svHdop100 = 0;
static int s_svUsed = 0;
static char s_svSig[512];
static DWORD s_satPollTick = 0;

static const WCHAR *SatBandW(char sys)
{
    if (sys == 'B') return L"B1";
    if (sys == 'R') return L"G1";
    if (sys == 'E') return L"E1";
    return L"L1";
}
static COLORREF SatSysCol(char sys)
{
    if (sys == 'B') return C_YEL;
    if (sys == 'R') return C_GREEN;
    if (sys == 'E' || sys == 'Q') return C_SUB;
    return C_ACCENT;
}
static int SatBars(int snr)
{
    if (snr >= 40) return 5;
    if (snr >= 30) return 4;
    if (snr >= 20) return 3;
    if (snr >= 10) return 2;
    if (snr > 0) return 1;
    return 0;
}

/* 读取测速软件写的 sats.txt：首行 "T <tick>"，随后每行 "系号,PRN,信噪比"；8 秒内视为实时有效 */
static void SatRefresh(void)
{
    static const WCHAR *const cand[] = {
        L"sats.txt", L"..\\sats.txt", L"\\SDMMC\\sats.txt", L"\\Storage Card\\sats.txt", L"\\NandFlash\\sats.txt"
    };
    WCHAR path[MAX_PATH];
    BYTE *data = 0;
    DWORD sz = 0, i = 0, tick = 0;
    int n = 0, valid = 0, k, j, slen;
    char sig[512];
    for (k = 0; k < (int)(sizeof(cand) / sizeof(cand[0])) && !data; k++) {
        if (cand[k][0] == L'\\') w_copy(path, MAX_PATH, cand[k]);
        else App_MakePath(path, MAX_PATH, cand[k]);
        data = ReadWholeFile(path, &sz, 8192);
    }
    if (data) {
        char *t = (char *)data;
        if (t[0] == 'T' && t[1] == ' ') {
            char *p = t + 2;
            int hdp = 0, used = 0;
            tick = (DWORD)strtoul(t + 2, 0, 10);
            while (p < t + sz && *p && *p != '\r' && *p != '\n') {
                if (*p == 'H' && p + 1 < t + sz && p[1] == ' ') { p += 2; hdp = atoi(p); continue; }
                if (*p == 'U' && p + 1 < t + sz && p[1] == ' ') { p += 2; used = atoi(p); continue; }
                p++;
            }
            if (hdp >= 0 && hdp <= 9999) s_svHdop100 = hdp;
            if (used >= 0 && used <= 99) s_svUsed = used;
            while (i < sz && t[i] != '\n') i++;
            if (i < sz) i++;
        } else { s_svHdop100 = 0; s_svUsed = 0; }
        if (tick && (DWORD)(GetTickCount() - tick) <= 8000) valid = 1;
        while (i < sz && n < 32) {
            char sys = t[i];
            if ((sys == 'G' || sys == 'B' || sys == 'R' || sys == 'E' || sys == 'Q') && i + 1 < sz && t[i + 1] == ',') {
                int prn = 0, snr = 0;
                i += 2;
                while (i < sz && t[i] >= '0' && t[i] <= '9') { prn = prn * 10 + (t[i] - '0'); i++; }
                if (i < sz && t[i] == ',') i++;
                while (i < sz && t[i] >= '0' && t[i] <= '9') { snr = snr * 10 + (t[i] - '0'); i++; }
                if (prn > 0) { s_sv[n].sys = sys; s_sv[n].prn = prn; s_sv[n].snr = snr; n++; }
            }
            while (i < sz && t[i] != '\n') i++;
            if (i < sz) i++;
        }
        free(data);
    }
    if (!valid) n = 0;
    for (k = 1; k < n; k++) {
        SatView key = s_sv[k];
        j = k - 1;
        while (j >= 0 && s_sv[j].snr < key.snr) { s_sv[j + 1] = s_sv[j]; j--; }
        s_sv[j + 1] = key;
    }
    s_svN = n;
    s_svValid = valid;
    slen = sprintf(sig, "%d|%d|%d|", valid, s_svHdop100, s_svUsed);
    for (k = 0; k < n && slen < 470; k++)
        slen += sprintf(sig + slen, "%c%u:%u;", s_sv[k].sys, (unsigned)s_sv[k].prn, (unsigned)s_sv[k].snr);
    if (strcmp(sig, s_svSig) != 0) {
        strcpy(s_svSig, sig);
        s_svVer++;
    }
}

static void ComposeSat(HDC dc)
{
    static const WCHAR *const SYS[5]  = { L"GPS", L"北斗", L"GLONASS", L"Galileo", L"QZSS" };
    /* 国家单独成列、右边缘统一，避免系统名长短不一导致国家参差不齐 */
    static const WCHAR *const CTRY[5] = { L"美国", L"中国", L"俄罗斯", L"欧盟", L"日本" };
    static const WCHAR *const CNT[5]  = { L"31 颗", L"48 颗", L"24 颗", L"28 颗", L"5 颗" };
    static const WCHAR *const BAND[5] = {
        L"L1 1575.42 · L2 1227.60 · L5 1176.45",
        L"B1I 1561.10 · B1C 1575.42 · B2 1176.45 · B3 1268.52",
        L"L1 1602.00 · L2 1246.00",
        L"E1 1575.42 · E5 1176.45 · E6 1278.75",
        L"L1 1575.42 · L2 1227.60 · L5 1176.45"
    };
    static const COLORREF COL[5] = { C_ACCENT, C_YEL, C_GREEN, C_SUB, C_SUB };
    static const WCHAR *const TICK[6] = { L"1176", L"1227", L"1269", L"1561", L"1575.42", L"1602" };
    static const int TICKF[6] = { 1176, 1228, 1269, 1561, 1575, 1602 };
    static const int TICKUP[6] = { 1, 1, 1, 0, 1, 0 };
    int i, live[5] = { 0, 0, 0, 0, 0 };
    int valid = s_svValid && s_svN > 0;
    const int axisY = 448, rowH = 22, rowStep = 24, rowsY0 = 300, tableTitleCy = 287;
    const int chartTop = 106, chartBottom = 271, chartTitleCy = 121;
    const int bandCy = chartBottom - 13, codeCy = bandCy - 15, baseY = codeCy - 13;
    int maxH = baseY - chartTitleCy - 38;
    if (maxH > 120) maxH = 120;
    if (maxH < 22) maxH = 22;

    ComposeHeader(dc, L"GNSS · 卫星状态", 0);
    DrawBtn(dc, 628, 8, 788, 48, L"端口检测", s_fHead, 1);
    for (i = 0; i < s_svN; i++) {
        if (s_sv[i].sys == 'G') live[0]++;
        else if (s_sv[i].sys == 'B') live[1]++;
        else if (s_sv[i].sys == 'R') live[2]++;
        else if (s_sv[i].sys == 'E') live[3]++;
        else if (s_sv[i].sys == 'Q') live[4]++;
    }

    /* 1) 摘要卡：实时搜到数量 + 在轨约值 + 主搜频段 */
    RoundBox(dc, 16, 64, 784, 100, 14, C_PANEL, C_FRAME, 1);
    {
        COLORREF dc0 = valid ? C_GREEN : C_YEL;
        int x = 50, bandW, rightLimit;
        WCHAR num[16];
        RoundBox(dc, 31, 77, 41, 87, 5, dc0, dc0, 1);
        {
            WCHAR rt[64];
            int weak = valid && ((s_svHdop100 > 500 && s_svHdop100 < 10000) || (s_svUsed > 0 && s_svUsed < 4));
            if (s_svHdop100 > 0) {
                if (weak) wsprintfW(rt, L"弱信号 · HDOP %d.%d", s_svHdop100 / 100, (s_svHdop100 % 100) / 10);
                else wsprintfW(rt, L"HDOP %d.%d · L1 1575.42 MHz", s_svHdop100 / 100, (s_svHdop100 % 100) / 10);
            } else w_copy(rt, 64, L"主搜频段 L1 1575.42 MHz");
            DrawTextRight(dc, s_fSmall, rt, 782, 82, weak ? C_YEL : C_LABEL);
            bandW = (AA_Width8(4, rt) + 255) >> 8;
        }
        rightLimit = 782 - bandW - 14;
        if (valid) {
            wsprintfW(num, L"%d", s_svN);
            DrawTextLeft(dc, s_fSmall, L"实时搜到", x, 82, C_SUB);
            x += ((AA_Width8(4, L"实时搜到") + 255) >> 8) + 6;
            DrawTextLeft(dc, s_fNum22, num, x, 82, C_ACCENT);
            x += ((AA_Width8(7, num) + 255) >> 8) + 5;
            DrawTextLeft(dc, s_fSmall, L"颗", x, 82, C_SUB);
            x += ((AA_Width8(4, L"颗") + 255) >> 8) + 10;
        } else {
            DrawTextLeft(dc, s_fHead, L"未读取到实时搜星", x, 82, C_YEL);
            x += ((AA_Width8(2, L"未读取到实时搜星") + 255) >> 8) + 12;
        }
        DrawTextLeftTrunc(dc, s_fSmall, L"· 在轨约 136 颗（公开约值）", x, 82,
                          rightLimit - x > 80 ? rightLimit - x : 80, C_LABEL);
    }

    /* 2) 实时搜星柱状图卡 */
    RoundBox(dc, 16, chartTop, 784, chartBottom, 14, C_PANEL, C_FRAME, 1);
    FillR(dc, 28, chartTitleCy - 8, 31, chartTitleCy + 8, C_ACCENT);
    DrawTextLeft(dc, s_fHead, L"实时搜到的卫星", 40, chartTitleCy, C_TEXT);
    if (valid && s_svN > 24) DrawTextRight(dc, s_fSmall, L"显示最强 24 颗 · 柱高 = 信噪比 0~50 dB-Hz", 770, chartTitleCy, C_LABEL);
    else DrawTextRight(dc, s_fSmall, L"柱高 = 信噪比 0~50 dB-Hz", 770, chartTitleCy, C_LABEL);
    if (!valid) {
        int midY = (chartTitleCy + 14 + chartBottom) / 2;
        DrawCentered(dc, s_fBody, L"未获取到实时搜星数据", 400, midY - 10, C_SUB);
        DrawCentered(dc, s_fSmall, L"请打开 GPS 测速并到窗边/户外，搜到卫星后会以柱状图显示", 400, midY + 20, C_LABEL);
    } else {
        int n = s_svN;
        int totalW = 740, bigUI, gapCol = 2;
        int minW[32]; WCHAR codes[32][8]; int sumMin = 0, extra, used, x0;
        HFONT fCode, fNum;
        int numOff;
        if (n > 24) n = 24;   /* 800×480 低分辨率：柱状图只画最强 24 颗，避免挤压 */
        bigUI = (n <= 18);
        fCode = bigUI ? s_fHead : s_fSmall;
        fNum = bigUI ? s_fNum22 : s_fNum18;
        numOff = bigUI ? 13 : 11;
        DrawHLine(dc, 30, 770, baseY - maxH, C_LINE);
        DrawHLine(dc, 30, 770, baseY - maxH / 2, C_LINE);
        DrawHLine(dc, 30, 770, baseY + 1, C_FRAME_D);
        for (i = 0; i < n; i++) {
            if (bigUI) {
                if (s_sv[i].prn < 100) wsprintfW(codes[i], L"%c%02u", (WCHAR)s_sv[i].sys, (unsigned)s_sv[i].prn);
                else wsprintfW(codes[i], L"%c%u", (WCHAR)s_sv[i].sys, (unsigned)s_sv[i].prn);
            } else {
                wsprintfW(codes[i], L"%c%u", (WCHAR)s_sv[i].sys, (unsigned)s_sv[i].prn);
            }
            {
                int cp = (AA_Width8(FontId(fCode), codes[i]) + 255) >> 8;
                int bp = (AA_Width8(4, SatBandW(s_sv[i].sys)) + 255) >> 8;
                int np = (AA_Width8(FontId(fNum), L"50") + 255) >> 8;
                int mw = cp > bp ? cp : bp;
                if (np > mw) mw = np;
                if (mw < 8) mw = 8;
                int cw = mw + gapCol;
                minW[i] = cw;
                sumMin += cw;
            }
        }
        extra = (sumMin < totalW) ? (totalW - sumMin) / n : 0;
        if (extra > 8) extra = 8;
        used = sumMin + extra * n;
        x0 = 30 + (totalW - used) / 2;
        if (x0 < 30) x0 = 30;
        for (i = 0; i < n; i++) {
            int cw = minW[i] + extra;
            int cx = x0 + cw / 2;
            int bw = cw - 10, snr = s_sv[i].snr, bh;
            WCHAR sn[8];
            COLORREF sc = SatSysCol(s_sv[i].sys);
            x0 += cw;
            if (bw > 26) bw = 26;
            if (bw < 6) bw = 6;
            if (snr > 50) snr = 50;
            if (snr < 0) snr = 0;
            bh = maxH * snr / 50;
            if (bh < 2 && snr > 0) bh = 2;
            FillR(dc, cx - bw / 2, baseY - maxH, cx + bw / 2, baseY, C_ROW);
            if (bh > 0) FillR(dc, cx - bw / 2, baseY - bh, cx + bw / 2, baseY, sc);
            wsprintfW(sn, L"%u", (unsigned)s_sv[i].snr);
            DrawCentered(dc, fNum, sn, cx, baseY - bh - numOff, C_TEXT);
            DrawCentered(dc, fCode, codes[i], cx, codeCy, sc);
            /* 卫星多于 18 颗时列宽很窄，频段标签与代号挤在一起，改为只显示代号（频段见下方星座表） */
            if (bigUI) DrawCentered(dc, s_fSmall, SatBandW(s_sv[i].sys), cx, bandCy, C_SUB);
        }
    }

    /* 3) 星座与频段表 */
    FillR(dc, 18, tableTitleCy - 9, 21, tableTitleCy + 9, C_ACCENT);
    DrawTextLeft(dc, s_fHead, L"星座 · 频段分布", 30, tableTitleCy, C_TEXT);
    DrawTextRight(dc, s_fSmall, L"高亮 = 车机常用主搜频段 · 搜到 = 实时", 774, tableTitleCy, C_LABEL);
    for (i = 0; i < 5; i++) {
        int y = rowsY0 + i * rowStep, cy = y + rowH / 2;
        WCHAR lv[24];
        int lw;
        RoundBox(dc, 16, y, 784, y + rowH, 6, C_ROW, C_FRAME_D, 1);
        DrawTextLeft(dc, s_fBody, SYS[i], 30, cy, COL[i]);
        DrawTextRight(dc, s_fSmall, CTRY[i], 190, cy, C_LABEL);
        DrawTextRight(dc, s_fBody, CNT[i], 252, cy, COL[i]);
        wsprintfW(lv, L"搜到 %d", live[i]);
        DrawTextRight(dc, s_fSmall, lv, 774, cy, live[i] > 0 ? COL[i] : C_LABEL);
        lw = (AA_Width8(4, lv) + 255) >> 8;
        DrawTextLeftTrunc(dc, s_fSmall, BAND[i], 266, cy, 774 - lw - 8 - 266, C_SUB);
    }

    /* 4) 频段分布轴 */
    DrawHLine(dc, 30, 770, axisY, C_FRAME);
    for (i = 0; i < 6; i++) {
        int x = 30 + (TICKF[i] - 1170) * 740 / 440;
        int hi = (i == 4);
        FillR(dc, x - 1, axisY - 9, x + (hi ? 2 : 1), axisY + 9, hi ? C_ACCENT : C_FRAME);
        DrawCentered(dc, s_fNum18, TICK[i], x, TICKUP[i] ? axisY - 18 : axisY + 19, hi ? C_ACCENT : C_SUB);
    }
}

static void Compose(void)
{
    HDC dc = s_dcBack;
    FillR(dc, 0, 0, APP_W, APP_H, C_BG);   /* 整帧铺底，避免页面切换后残留上一页像素 */
    if (s_page == PAGE_HOME) ComposeHome(dc);
    else if (s_page == PAGE_HW) ComposeHw(dc);
    else if (s_page == PAGE_FILES) ComposeFiles(dc);
    else if (s_page == PAGE_GPS) ComposeGps(dc);
    else if (s_page == PAGE_SAT) ComposeSat(dc);
    else if (s_page == PAGE_CPU) ComposeCpu(dc);
    else if (s_page == PAGE_ABOUT) ComposeAbout(dc);
    else if (s_page == PAGE_NMEA) ComposeNmea(dc);
    else if (s_page == PAGE_STATS) ComposeStats(dc);
    else if (s_page == PAGE_ADV) ComposeAdv(dc);
    else ComposeText(dc);
    s_backValid = 1;
}

static void Present(HWND hwnd)
{
    HDC dc = GetDC(hwnd);
    if (dc) {
        BitBlt(dc, 0, 0, APP_W, APP_H, s_dcBack, 0, 0, SRCCOPY);
        ReleaseDC(hwnd, dc);
    }
}

/* ---------------- 点击处理 ---------------- */
static void GoHome(void)
{
    if (s_page == PAGE_GPS) GpsScanStop();
    s_manOpen = 0;
    s_page = PAGE_HOME;
    s_confirm = 0;
    s_attrShow = 0;
    s_inputMode = 0;
    s_textEdit = 0;
    s_textDirty = 0;
    s_calibOpen = 0;
    s_themeModal = 0;
    PlaySoundW(NULL, NULL, 0);
    s_nmeaConfirm = 0;
    s_statConfirm = 0;
}

static void OnClick(HWND hwnd, int x, int y)
{
    if (s_page == PAGE_HOME) {
        static const int CL[8] = {20, 408, 20, 408, 20, 408, 20, 408};
        static const int CT[8] = {78, 78, 172, 172, 266, 266, 364, 364};
        static const int CR[8] = {392, 780, 392, 780, 392, 780, 392, 780};
        static const int CB[8] = {164, 164, 258, 258, 352, 352, 452, 452};
        int i;
        if (InRect(x, y, 10, 8, 58, 48)) { PostMessage(hwnd, WM_CLOSE, 0, 0); return; }
        for (i = 0; i < 8; i++) {
            if (InRect(x, y, CL[i], CT[i], CR[i], CB[i])) {
                if (i == 0) { s_statConfirm = 0; s_statHistIdx = 0; s_page = PAGE_STATS; }
                else if (i == 1) { BuildGpPorts(); GpsReadConfigInfo(); s_page = PAGE_GPS; }
                else if (i == 2) { AdvLoad(); s_page = PAGE_ADV; }
                else if (i == 3) { BuildDrives(); LoadDir(s_curDir); s_page = PAGE_FILES; }
                else if (i == 4) { GatherHw(); s_page = PAGE_HW; }
                else if (i == 5) { s_page = PAGE_ABOUT; }
                else if (i == 6) { ShowDesktop(hwnd); }
                else { PostMessage(hwnd, WM_CLOSE, 0, 0); }
                return;
            }
        }
        return;
    } else if (s_page == PAGE_ADV) {
        static const int LIMITS[9] = {0, 30, 40, 50, 60, 70, 80, 100, 120};
        int i;
        if (s_themeModal) {
            const int l = 120, t = 108, r = 680;
            if (InRect(x, y, 10, 8, 58, 48) || InRect(x, y, l + 16, t + 206, r - 16, t + 250)) {
                s_themeModal = 0;
                return;
            }
            for (i = 0; i < 3; i++) {
                int ox = l + 16 + i * 178;
                if (InRect(x, y, ox, t + 112, ox + 170, t + 156)) {
                    s_themeEffect = i;
                    AdvWriteInt("theme_effect", i);
                    return;
                }
            }
            return;  /* 弹窗期间屏蔽底层点击 */
        }
        if (s_calibOpen) {
            const int l = 100, t = 54, r = 700;
            if (InRect(x, y, 10, 8, 58, 48)) { s_calibOpen = 0; return; }
            if (InRect(x, y, l + 16, t + 272, (l + r) / 2 - 6, t + 320)) {
                s_advScale = 1000;
                s_advComp = 0;
                AdvWriteInt("speed_scale_permille", s_advScale);
                AdvWriteInt("speed_compensation", s_advComp);
                return;
            }
            if (InRect(x, y, (l + r) / 2 + 6, t + 272, r - 16, t + 320)) {
                s_calibOpen = 0;
                Toast(L"速度校准已保存，返回测速生效");
                return;
            }
            for (i = 0; i < 2; i++) {
                int rt = t + 72 + i * 96, y0 = rt + 42;
                int innerL = l + 16 + 14, innerR = r - 16 - 14, bw = 112;
                if (InRect(x, y, innerL, y0, innerL + bw, y0 + 36)) {
                    if (i == 0) { s_advScale -= 5; if (s_advScale < 900) s_advScale = 900; AdvWriteInt("speed_scale_permille", s_advScale); }
                    else { s_advComp--; if (s_advComp < -5) s_advComp = -5; AdvWriteInt("speed_compensation", s_advComp); }
                    return;
                }
                if (InRect(x, y, innerR - bw, y0, innerR, y0 + 36)) {
                    if (i == 0) { s_advScale += 5; if (s_advScale > 1100) s_advScale = 1100; AdvWriteInt("speed_scale_permille", s_advScale); }
                    else { s_advComp++; if (s_advComp > 5) s_advComp = 5; AdvWriteInt("speed_compensation", s_advComp); }
                    return;
                }
            }
            return;  /* 弹窗期间屏蔽底层点击 */
        }
        if (InRect(x, y, 10, 8, 58, 48)) { GoHome(); return; }
        if (InRect(x, y, 526, 10, 612, 46)) { PlayAdvAudition(); return; }
        if (InRect(x, y, 622, 10, 786, 46)) {
            PlaySoundW(NULL, NULL, 0);
            s_advAlarm = (s_advAlarm + 1) % 3;
            AdvWriteInt("alarm_sound", s_advAlarm);
            if (s_advAlarm == 2) Toast(L"超速报警音已关闭（保留红字和振动）");
            else if (s_advAlarm == 1) Toast(L"超速报警音：语音播报，返回生效");
            else Toast(L"超速报警音：蜂鸣脉冲，返回生效");
            return;
        }
        for (i = 0; i < 4; i++) {
            int yy = 64 + i * 80;
            if (InRect(x, y, 16, yy, 784, yy + 72)) {
                if (i == 0) {
                    int k, nx = 0;
                    for (k = 0; k < 9; k++) if (LIMITS[k] == s_advLimit) { nx = LIMITS[(k + 1) % 9]; break; }
                    s_advLimit = nx;
                    AdvWriteInt("speed_limit_kmh", s_advLimit);
                    Toast(s_advLimit == 0 ? L"超速提醒已关闭" : L"超速提醒已设置，返回测速生效");
                } else if (i == 1) {
                    s_advFilter = (s_advFilter + 1) % 3;
                    AdvWriteInt("filter_mode", s_advFilter);
                    Toast(L"GPS 滤波模式已切换，返回测速生效");
                } else if (i == 2) {
                    s_calibOpen = 1;
                } else {
                    s_themeModal = 1;
                }
                return;
            }
        }
        if (InRect(x, y, 16, 386, 784, 436)) { ExportStatsCsv(); return; }
    } else if (s_page == PAGE_STATS) {
        if (InRect(x, y, 10, 8, 58, 48)) { s_statConfirm = 0; GoHome(); return; }
        if (InRect(x, y, 16, 314, 394, 348)) {
            StatCfgSet("auto_archive", StatCfgGet("auto_archive", 0) ? 0 : 1);
            s_statConfirm = 0;
            return;
        }
        if (InRect(x, y, 406, 314, 784, 348)) {
            StatCfgSet("stats_clear_on_boot", StatCfgGet("stats_clear_on_boot", 0) ? 0 : 1);
            s_statConfirm = 0;
            return;
        }
        if (InRect(x, y, 16, 250, 784, 308)) {
            HistTrip h[HIST_MAX];
            int hn = ShistLoad(h, HIST_MAX);
            if (hn > 1) { s_statHistIdx = (s_statHistIdx + 1) % hn; s_statConfirm = 0; return; }
        }
        if (InRect(x, y, 16, 386, 260, 436)) {
            s_statConfirm = 0;
            StatsArchiveTrip();
            Toast(L"本次行程已归档为上次行程");
            return;
        }
        if (InRect(x, y, 268, 386, 516, 436)) {
            if (s_statConfirm != 1) { s_statConfirm = 1; return; }
            s_statConfirm = 0;
            StatsResetTrip();
            Toast(L"本次行程统计已清零");
            return;
        }
        if (InRect(x, y, 524, 386, 784, 436)) {
            if (s_statConfirm != 2) { s_statConfirm = 2; return; }
            s_statConfirm = 0;
            StatsResetTotal();
            Toast(L"累计统计已清零");
            return;
        }
    } else if (s_page == PAGE_HW) {
        if (InRect(x, y, 10, 8, 58, 48)) { GoHome(); return; }
        if (InRect(x, y, 738, 8, 786, 48)) { GatherHw(); return; }
        if (InRect(x, y, 552, 8, 680, 48)) {
            if (!s_cpu.mhzKnown || s_cpu.model[0] == 0) GatherHw();
            RunCpuBenchmark();
            BuildCpuRanking();
            s_page = PAGE_CPU;
            return;
        }
    } else if (s_page == PAGE_CPU) {
        if (InRect(x, y, 10, 8, 58, 48)) { s_page = PAGE_HW; return; }
        if (InRect(x, y, 738, 8, 786, 48)) {
            GatherHw();
            RunCpuBenchmark();
            BuildCpuRanking();
            return;
        }
    } else if (s_page == PAGE_ABOUT) {
        int i;
        if (InRect(x, y, 10, 8, 58, 48)) { GoHome(); return; }
        for (i = 0; i < 10; i++) {
            int ry = 60 + i * 38;
            if (InRect(x, y, 16, ry, 784, ry + 36)) {
                if (i == 9) ExportFeedback();
                return;
            }
        }
    } else if (s_page == PAGE_FILES) {
        if (s_inputMode) { HandleKeyboardClick(x, y); return; }
        if (s_attrShow) {
            if (InRect(x, y, 300, 376, 500, 410)) s_attrShow = 0;
            return;
        }
        if (s_confirm) {
            if (InRect(x, y, 190, 282, 390, 326)) { DoDeleteSelected(); return; }
            if (InRect(x, y, 410, 282, 610, 326)) { s_confirm = 0; return; }
            return;  /* 弹窗期间屏蔽其他点击 */
        }
        if (InRect(x, y, 10, 8, 58, 48)) { GoHome(); return; }
        if (InRect(x, y, 738, 8, 786, 48)) { WCHAR cur[MAX_PATH]; w_copy(cur, MAX_PATH, s_curDir); LoadDir(cur); return; }
        /* 驱动器按钮 */
        {
            int gap = 8, bx = 16, w, i;
            w = (768 - (s_driveN - 1) * gap) / (s_driveN > 0 ? s_driveN : 1);
            for (i = 0; i < s_driveN; i++) {
                int l = bx + i * (w + gap), r = l + w;
                if (InRect(x, y, l, 96, r, 132)) { LoadDir(s_drives[i]); return; }
            }
        }
        /* 列表行 */
        if (y >= ROW_Y0 && y < ROW_Y0 + FILE_ROWS * ROW_H) {
            int row = (y - ROW_Y0) / ROW_H, idx = s_top + row;
            int within = (y - ROW_Y0) % ROW_H;
            if (within < FILE_ITEM_H && idx < s_entN) {
                if (s_sel == idx) { DoOpenSelected(); }
                else s_sel = idx;
                return;
            }
        }
        /* 底部第一行：打开/复制/粘贴/删除/属性 */
        if (InRect(x, y, 16, 350, 163, 394)) { DoOpenSelected(); return; }
        if (InRect(x, y, 171, 350, 318, 394)) { DoCopySelected(); return; }
        if (InRect(x, y, 326, 350, 473, 394)) { DoPasteClipboard(); return; }
        if (InRect(x, y, 481, 350, 628, 394)) {
            if (s_sel < 0 || s_sel >= s_entN) { Toast(L"请先点击选择一个项目"); return; }
            s_confirm = 1; return;
        }
        if (InRect(x, y, 636, 350, 784, 394)) {
            if (s_sel < 0 || s_sel >= s_entN) { Toast(L"请先点击选择一个项目"); return; }
            s_attrShow = 1; return;
        }
        /* 底部第二行：新建文件夹/重命名/上级/上页/下页 */
        if (InRect(x, y, 16, 402, 200, 450)) { OpenInputDialog(2); return; }
        if (InRect(x, y, 208, 402, 352, 450)) { OpenInputDialog(1); return; }
        if (InRect(x, y, 360, 402, 500, 450)) {
            WCHAR d[MAX_PATH];
            w_copy(d, MAX_PATH, s_curDir);
            if (!(w_len(d) == 1 && d[0] == L'\\')) { ParentDir(d); LoadDir(d); }
            return;
        }
        if (InRect(x, y, 508, 402, 642, 450)) {
            if (s_top >= FILE_ROWS) { s_top -= FILE_ROWS; s_sel = -1; }
            return;
        }
        if (InRect(x, y, 650, 402, 784, 450)) {
            if (s_top + FILE_ROWS < s_entN) { s_top += FILE_ROWS; s_sel = -1; }
            return;
        }
    } else if (s_page == PAGE_GPS) {
        if (s_manOpen) {
            DWORD baud;
            if (InRect(x, y, 10, 8, 58, 48) || InRect(x, y, 410, 304, 594, 350)) { s_manOpen = 0; return; }
            if (InRect(x, y, 300, 160, 360, 200)) { if (--s_manPort < 1) s_manPort = 9; return; }
            if (InRect(x, y, 500, 160, 560, 200)) { if (++s_manPort > 9) s_manPort = 1; return; }
            if (InRect(x, y, 300, 220, 360, 260)) { s_manBaudIdx = (s_manBaudIdx + 4) % 5; return; }
            if (InRect(x, y, 500, 220, 560, 260)) { s_manBaudIdx = (s_manBaudIdx + 1) % 5; return; }
            if (InRect(x, y, 208, 304, 392, 350)) {
                WCHAR pn[24];
                wsprintfW(pn, L"COM%d", s_manPort);
                baud = s_manBauds[s_manBaudIdx];
                if (GpsSaveConfig(pn, baud)) {
                    GpsReadConfigInfo();
                    s_manOpen = 0;
                    Toast(L"已保存到 config.ini，返回测速将自动生效");
                } else Toast(L"写入 config.ini 失败");
            }
            return;
        }
        if (InRect(x, y, 10, 8, 58, 48)) { GpsScanStop(); GoHome(); return; }
        if (InRect(x, y, 412, 8, 544, 48)) {
            if (s_gpScan) GpsScanStop();
            NmeaRefresh(); s_nmeaConfirm = 0;
            s_page = PAGE_NMEA;
            return;
        }
        if (InRect(x, y, 552, 8, 680, 48)) {
            if (s_gpScan) GpsScanStop();
            SatRefresh();
            s_svSeen = s_svVer;
            s_satPollTick = GetTickCount();
            s_page = PAGE_SAT;
            return;
        }
        if (InRect(x, y, 738, 8, 786, 48)) {
            GpsScanStop(); BuildGpPorts(); GpsReadConfigInfo(); Toast(L"端口列表已刷新"); return;
        }
        if (y >= GPS_ROW_Y0 && y < GPS_ROW_Y0 + GPS_PAGE_ROWS * GPS_ROW_H) {
            int idx = s_gpTop + (y - GPS_ROW_Y0) / GPS_ROW_H;
            if (idx < s_gpN) s_gpSel = idx;
            return;
        }
        if (InRect(x, y, 16, 390, 150, 436)) { GpsStartScan(); return; }
        if (InRect(x, y, 158, 390, 250, 436)) {
            if (s_gpScan) { GpsScanStop(); Toast(L"已停止检测"); }
            return;
        }
        if (InRect(x, y, 258, 390, 344, 436)) { GpsManualOpen(); return; }
        if (InRect(x, y, 352, 390, 570, 436)) {
            if (s_gpSel >= 0 && s_gpSel < s_gpN && s_gpPorts[s_gpSel].state == 2) {
                if (GpsSaveConfig(s_gpPorts[s_gpSel].name, s_gpPorts[s_gpSel].baud)) {
                    GpsReadConfigInfo();
                    Toast(L"已保存到 config.ini，返回测速将自动生效");
                } else {
                    Toast(L"写入 config.ini 失败");
                }
            } else {
                Toast(L"请先选择已找到 GPS 的端口");
            }
            return;
        }
        if (InRect(x, y, 578, 390, 662, 436)) {
            if (s_gpTop >= GPS_PAGE_ROWS) s_gpTop -= GPS_PAGE_ROWS; else s_gpTop = 0;
            return;
        }
        if (InRect(x, y, 670, 390, 754, 436)) {
            if (s_gpTop + GPS_PAGE_ROWS < s_gpN) s_gpTop += GPS_PAGE_ROWS;
            return;
        }
    } else if (s_page == PAGE_SAT) {
        if (InRect(x, y, 10, 8, 58, 48)) { s_page = PAGE_GPS; return; }
        if (InRect(x, y, 628, 8, 788, 48)) {
            BuildGpPorts();
            GpsReadConfigInfo();
            s_page = PAGE_GPS;
            return;
        }
    } else if (s_page == PAGE_TEXT) {
        if (s_inputMode) { HandleKeyboardClick(x, y); return; }
        if (InRect(x, y, 10, 8, 58, 48)) {
            s_inputMode = 0;
            s_textEdit = 0;
            s_textDirty = 0;
            s_page = s_textBackPage;
            if (s_page == PAGE_NMEA) NmeaRefresh();
            return;
        }
        if (s_textEdit) {
            if (InRect(x, y, 16, 404, 120, 458)) {
                if (SaveEditedText()) { s_textEdit = 0; }
                return;
            }
            if (InRect(x, y, 128, 404, 232, 458)) {
                WCHAR nm[128];
                w_copy(nm, 128, s_textFile);
                if (s_textPath[0] && OpenText(s_textPath, nm)) {
                    s_textEdit = 0;
                    s_textDirty = 0;
                    Toast(L"已放弃未保存修改");
                }
                return;
            }
            if (InRect(x, y, 240, 404, 344, 458)) {
                s_inputBuf[0] = 0;
                s_editLineIdx = s_textLineN;
                s_inputMode = 3;
                s_kbMode = 0;
                return;
            }
        } else if (s_textEditable) {
            if (InRect(x, y, 16, 404, 120, 458)) {
                s_textEdit = 1;
                s_textDirty = 0;
                s_editLineIdx = -1;
                return;
            }
        }
        if (InRect(x, y, 380, 404, 470, 458)) {
            if (s_textTop >= TEXT_LINES) s_textTop -= TEXT_LINES;
            return;
        }
        if (InRect(x, y, 480, 404, 570, 458)) {
            if (s_textTop + TEXT_LINES < s_textLineN) s_textTop += TEXT_LINES;
            return;
        }
        if (s_textEdit && s_textBuf) {
            int i;
            for (i = 0; i < TEXT_LINES; i++) {
                int li = s_textTop + i;
                if (li >= s_textLineN) break;
                if (InRect(x, y, 14, 76 + i * 28 - 13, 786, 76 + i * 28 + 13)) {
                    w_copy(s_inputBuf, 512, s_textBuf + s_textLineOff[li]);
                    s_editLineIdx = li;
                    s_inputMode = 3;
                    s_kbMode = 0;
                    return;
                }
            }
        }
    } else if (s_page == PAGE_NMEA) {
        if (s_nmeaConfirm) {
            if (InRect(x, y, 190, 282, 390, 326)) { NmeaClearLogs(); return; }
            if (InRect(x, y, 410, 282, 610, 326)) { s_nmeaConfirm = 0; return; }
            return;
        }
        if (InRect(x, y, 10, 8, 58, 48)) { s_page = PAGE_GPS; return; }
        if (InRect(x, y, 738, 8, 786, 48)) { NmeaRefresh(); Toast(L"日志状态已刷新"); return; }
        if (InRect(x, y, 16, 344, 250, 396)) { if (!s_nmeaOn) NmeaSetEnabled(1); else Toast(L"日志记录已经开启"); return; }
        if (InRect(x, y, 260, 344, 494, 396)) { if (s_nmeaOn) NmeaSetEnabled(0); else Toast(L"日志记录已经关闭"); return; }
        if (InRect(x, y, 504, 344, 784, 396)) {
            if (!s_nmeaExists || s_nmeaSize == 0) { Toast(L"暂无日志文件可查看"); return; }
            if (OpenLogTail(s_nmeaLogPath)) { s_textBackPage = PAGE_NMEA; s_page = PAGE_TEXT; }
            return;
        }
        if (InRect(x, y, 16, 406, 250, 456)) {
            if (!s_nmeaExists) { Toast(L"暂无日志文件可清空"); return; }
            s_nmeaConfirm = 1; return;
        }
    }
}

/* ---------------- 定时器与窗口 ---------------- */

/* 屏幕常亮：WinCE 的背光/待机由系统空闲计时器决定，前台运行期间周期性重置，
   避免车机在行车/停车等待时自动黑屏（coredll 未导出时静默跳过） */
typedef void (WINAPI *PFN_IDLE_RESET)(void);
static void KeepAwake(void)
{
    static PFN_IDLE_RESET pReset = NULL;
    static int inited = 0;
    if (!inited) {
        HMODULE h = GetModuleHandleW(L"coredll.dll");
        if (!h) h = LoadLibraryW(L"coredll.dll");
        if (h) pReset = (PFN_IDLE_RESET)GetProcAddress(h, L"SystemIdleTimerReset");
        inited = 1;
    }
    if (pReset) pReset();
}

static void Tick(HWND hwnd)
{
    DWORD now = GetTickCount();
    { static DWORD s_awLast = 0; if ((DWORD)(now - s_awLast) >= 10000) { s_awLast = now; KeepAwake(); } }
    int need = 0;
    if (now / 1000 != s_lastSec) {
        s_lastSec = now / 1000;
        if (s_page == PAGE_HW) need = 1;
    }
    if (s_page == PAGE_GPS && s_gpVer != s_gpSeenVer) {
        s_gpSeenVer = s_gpVer;
        need = 1;
    }
    if (s_page == PAGE_SAT) {
        if ((DWORD)(now - s_satPollTick) >= 1000) { s_satPollTick = now; SatRefresh(); }
        if (s_svVer != s_svSeen) { s_svSeen = s_svVer; need = 1; }
    }
    if (s_page == PAGE_NMEA) {
        if ((DWORD)(now - s_nmeaPollTick) >= 1000) {
            int oldOn = s_nmeaOn, oldEx = s_nmeaExists;
            DWORD oldSz = s_nmeaSize, oldLo = s_nmeaWriteLo, oldHi = s_nmeaWriteHi;
            s_nmeaPollTick = now;
            NmeaRefresh();
            if (oldOn != s_nmeaOn || oldEx != s_nmeaExists || oldSz != s_nmeaSize ||
                oldLo != s_nmeaWriteLo || oldHi != s_nmeaWriteHi) need = 1;
        }
    }
    if (s_toastUntil && now >= s_toastUntil) {
        s_toastUntil = 0;
        need = 1;
    }
    if (need) { Compose(); Present(hwnd); }
}

static HFONT MakeFont(const wchar_t *face, int height, int weight)
{
    LOGFONTW lf;
    memset(&lf, 0, sizeof(lf));
    lf.lfHeight = -height;
    lf.lfWeight = weight;
    lf.lfCharSet = DEFAULT_CHARSET;
    lf.lfOutPrecision = OUT_DEFAULT_PRECIS;
    lf.lfClipPrecision = CLIP_DEFAULT_PRECIS;
    lf.lfQuality = ANTIALIASED_QUALITY;
    lf.lfPitchAndFamily = DEFAULT_PITCH | FF_DONTCARE;
    w_copy(lf.lfFaceName, 32, face);
    return CreateFontIndirectW(&lf);
}

static void CreateFonts(void)
{
    s_fTitle = MakeFont(L"宋体", 24, FW_BOLD);   /* 0 CJK_BOLD24 */
    s_fBig   = MakeFont(L"宋体", 46, FW_BOLD);   /* 1 CJK_BOLD46 */
    s_fHead  = MakeFont(L"宋体", 21, FW_BOLD);   /* 2 CJK_BOLD21 */
    s_fBody  = MakeFont(L"宋体", 21, FW_NORMAL); /* 3 CJK_REG21  */
    s_fSmall = MakeFont(L"宋体", 17, FW_NORMAL); /* 4 CJK_REG17  */
    s_fClock = MakeFont(L"Arial", 38, FW_BOLD);  /* 5 AR_BOLD38  */
    s_fNum24 = MakeFont(L"Arial", 24, FW_BOLD);  /* 6 AR_BOLD24  */
    s_fNum22 = MakeFont(L"Arial", 22, FW_BOLD);  /* 7 AR_BOLD22  */
    s_fNum18 = MakeFont(L"Arial", 18, FW_BOLD);  /* 8 AR_BOLD18  */
    s_fText  = MakeFont(L"宋体", 22, FW_NORMAL); /* 9 CJK_REG22  */
}

static void InitUi(HWND hwnd)
{
    HDC scr;
    BITMAPINFO bmi;
    s_hwnd = hwnd;
    s_taskbar = FindWindowW(L"HHTaskBar", NULL);
    if (s_taskbar) ShowWindow(s_taskbar, SW_HIDE);
    s_dcBack = CreateCompatibleDC(NULL);
    scr = GetDC(NULL);
    memset(&bmi, 0, sizeof(bmi));
    bmi.bmiHeader.biSize = sizeof(BITMAPINFOHEADER);
    bmi.bmiHeader.biWidth = APP_W;
    bmi.bmiHeader.biHeight = -APP_H;
    bmi.bmiHeader.biPlanes = 1;
    bmi.bmiHeader.biBitCount = 32;
    bmi.bmiHeader.biCompression = BI_RGB;
    s_backBits = NULL;
    s_bmBack = CreateDIBSection(s_dcBack, &bmi, DIB_RGB_COLORS, &s_backBits, NULL, 0);
    if (scr) ReleaseDC(NULL, scr);
    if (s_bmBack) s_bmBackOld = (HBITMAP)SelectObject(s_dcBack, s_bmBack);
    CreateFonts();
    LoadAAText();
    ThemeEffectLoad();
    GatherHw();
    BuildDrives();
    LoadDir(L"\\");
    s_page = PAGE_HOME;
    s_lastSec = GetTickCount() / 1000;
    Compose();
    Present(hwnd);
    SetTimer(hwnd, TIMER_ID, TIMER_MS, NULL);
}

static void CleanupUi(HWND hwnd)
{
    HFONT fs[10];
    int i;
    KillTimer(hwnd, TIMER_ID);
    s_gpStop = 1;
    if (s_gpThread) {
        if (WaitForSingleObject(s_gpThread, 6000) == WAIT_OBJECT_0) CloseHandle(s_gpThread);
        s_gpThread = 0;   /* 进程即将退出，句柄交由系统回收 */
    }
    s_gpScan = 0;
    if (s_taskbar) { ShowWindow(s_taskbar, SW_SHOW); s_taskbar = 0; }
    if (s_textBuf) { free(s_textBuf); s_textBuf = 0; }
    fs[0] = s_fTitle; fs[1] = s_fBig; fs[2] = s_fHead; fs[3] = s_fBody; fs[4] = s_fSmall;
    fs[5] = s_fClock; fs[6] = s_fNum24; fs[7] = s_fNum22; fs[8] = s_fNum18; fs[9] = s_fText;
    for (i = 0; i < 10; i++) if (fs[i]) DeleteObject(fs[i]);
    if (s_dcBack) {
        if (s_bmBack && s_bmBackOld) SelectObject(s_dcBack, s_bmBackOld);
        if (s_bmBack) DeleteObject(s_bmBack);
        s_bmBack = 0;
        DeleteDC(s_dcBack); s_dcBack = 0;
    }
    ClearGdiCache();
    FreeAAText();
    s_backBits = 0;
}

static LRESULT CALLBACK WndProc(HWND hwnd, UINT msg, WPARAM wParam, LPARAM lParam)
{
    switch (msg) {
    case WM_CREATE:
        InitUi(hwnd);
        return 0;
    case WM_TIMER:
        if (wParam == TIMER_ID) Tick(hwnd);
        return 0;
    case WM_PAINT: {
        PAINTSTRUCT ps;
        HDC dc = BeginPaint(hwnd, &ps);
        if (s_backValid) BitBlt(dc, 0, 0, APP_W, APP_H, s_dcBack, 0, 0, SRCCOPY);
        EndPaint(hwnd, &ps);
        return 0;
    }
    case WM_ACTIVATE:
        if (LOWORD(wParam) == WA_ACTIVE && s_backValid) Present(hwnd);
        return 0;
    case WM_LBUTTONDOWN:
        s_btnDown = 1; s_btnMoved = 0;
        s_btnX = (int)(short)LOWORD(lParam);
        s_btnY = (int)(short)HIWORD(lParam);
        SetCapture(hwnd);
        return 0;
    case WM_MOUSEMOVE:
        if (s_btnDown) {
            int x = (int)(short)LOWORD(lParam), y = (int)(short)HIWORD(lParam);
            if (x - s_btnX > 14 || s_btnX - x > 14 || y - s_btnY > 14 || s_btnY - y > 14) s_btnMoved = 1;
        }
        return 0;
    case WM_CAPTURECHANGED:
        s_btnDown = 0;
        return 0;
    case WM_LBUTTONUP: {
        int x = (int)(short)LOWORD(lParam), y = (int)(short)HIWORD(lParam);
        int wasDown = s_btnDown;
        s_btnDown = 0;
        ReleaseCapture();
        if (wasDown && !s_btnMoved) {
            OnClick(hwnd, x, y);
            Compose();
            Present(hwnd);
        }
        return 0;
    }
    case WM_KEYDOWN:
        if (wParam == VK_ESCAPE) {
            if (s_page == PAGE_HOME) PostMessage(hwnd, WM_CLOSE, 0, 0);
            else if (s_page == PAGE_TEXT) {
                if (s_inputMode) { s_inputMode = 0; }
                else {
                    s_inputMode = 0;
                    s_textEdit = 0;
                    s_textDirty = 0;
                    s_page = s_textBackPage;
                    if (s_page == PAGE_NMEA) NmeaRefresh();
                }
                Compose(); Present(hwnd);
            }
            else if (s_page == PAGE_ADV && s_themeModal) { s_themeModal = 0; Compose(); Present(hwnd); }
            else if (s_page == PAGE_ADV && s_calibOpen) { s_calibOpen = 0; Compose(); Present(hwnd); }
            else if (s_page == PAGE_CPU) { s_page = PAGE_HW; Compose(); Present(hwnd); }
            else if (s_page == PAGE_NMEA || s_page == PAGE_SAT) { s_page = PAGE_GPS; Compose(); Present(hwnd); }
            else { if (s_inputMode) s_inputMode = 0; else GoHome(); Compose(); Present(hwnd); }
        }
        return 0;
    case WM_CLOSE:
        DestroyWindow(hwnd);
        return 0;
    case WM_DESTROY:
        CleanupUi(hwnd);
        PostQuitMessage(0);
        return 0;
    }
    return DefWindowProcW(hwnd, msg, wParam, lParam);
}

int WINAPI WinMain(HINSTANCE hInst, HINSTANCE hPrev, LPWSTR cmdLine, int showCmd)
{
    WNDCLASSW wc;
    MSG msg;
    (void)hPrev; (void)cmdLine; (void)showCmd;
    App_InitDir();
    memset(&wc, 0, sizeof(wc));
    wc.lpfnWndProc = WndProc;
    wc.hInstance = hInst;
    wc.hCursor = NULL;
    wc.hbrBackground = (HBRUSH)GetStockObject(BLACK_BRUSH);
    wc.lpszClassName = L"CarEntryWin";
    RegisterClassW(&wc);
    s_hwnd = CreateWindowW(L"CarEntryWin", L"设置", WS_POPUP | WS_VISIBLE,
                           0, 0, APP_W, APP_H, NULL, NULL, hInst, NULL);
    if (!s_hwnd) return 1;
    ShowWindow(s_hwnd, SW_SHOW);
    UpdateWindow(s_hwnd);
    while (GetMessageW(&msg, NULL, 0, 0) > 0) {
        TranslateMessage(&msg);
        DispatchMessageW(&msg);
    }
    return 0;
}