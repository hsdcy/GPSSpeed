/* ui.c - GPS 测速主界面（WinCE 6.0 GDI 双缓冲绘制） */
#include <windows.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include <math.h>
#include <mmsystem.h>
#include "gpsspeed.h"

/* ---------------- 布局常量（按 800x480 定制版主界面 1:1 复刻） ---------------- */
#define DIG_X0 286
#define DIG_PITCH 81
#define DIG_W 68
#define DIG_H 103
#define DIG_T 15
#define DIG_Y 121

#define COMPASS_CX 680
#define COMPASS_CY 239
#define COMPASS_R 96

#define TIMER_ID 1
#define TIMER_MS 100

#define C_WHITE    RGB(238, 243, 249)
#define C_GRAY     RGB(198, 206, 220)
#define C_STEEL    RGB(150, 176, 214)
#define C_YELLOW   RGB(248, 214, 30)
#define C_RED      RGB(232, 44, 52)
#define C_STAR     RGB(22, 27, 38)
#define C_RING     RGB(112, 118, 130)
#define C_RING_IN  RGB(70, 78, 92)
#define C_TICK     RGB(150, 157, 170)

/* 8 套启用主题：夜间 6 套（星夜蓝/霓虹红/琥珀橙/萤火绿/暮光紫/月光银，保留旧编号 1/3/4/5/6/7，旧 2/8 精简）+ 白天 2 套（晴空蓝/暖阳白）
   + 9-10 白天主题（晴空蓝/暖阳白：浅色底 + 深色墨字 + 饱和强调色）。
   夜间柔化：前 6 套沿用夜间系数（星夜蓝 0.86 / 极光青 0.95 / 琥珀橙 0.88 / 萤火绿 0.72）。 */
#define NSKINS 10
#define NSKIN_ACTIVE 8
/* 8 套启用皮肤（保留原文件编号 1,3,4,5,6,7,9,10；旧 2 极光青 / 旧 8 玫瑰粉精简并兼容迁移） */
static const int SKIN_ACTIVE[NSKIN_ACTIVE] = { 1, 3, 4, 5, 6, 7, 9, 10 };
int App_NormalizeSkin(int id)
{
    int i;
    if (id == 2) return 1;   /* 旧极光青 → 星夜蓝 */
    if (id == 8) return 3;   /* 旧玫瑰粉 → 霓虹红 */
    for (i = 0; i < NSKIN_ACTIVE; i++) if (SKIN_ACTIVE[i] == id) return id;
    return 1;
}
static int SkinNext(int id)
{
    int i, cur = App_NormalizeSkin(id);
    for (i = 0; i < NSKIN_ACTIVE; i++)
        if (SKIN_ACTIVE[i] == cur) return SKIN_ACTIVE[(i + 1) % NSKIN_ACTIVE];
    return SKIN_ACTIVE[0];
}
static COLORREF BlendColor(COLORREF fg, COLORREF bg, int alpha)
{
    int a = alpha < 0 ? 0 : (alpha > 255 ? 255 : alpha), ia = 255 - a;
    int r = (GetRValue(fg) * a + GetRValue(bg) * ia + 127) / 255;
    int g = (GetGValue(fg) * a + GetGValue(bg) * ia + 127) / 255;
    int b = (GetBValue(fg) * a + GetBValue(bg) * ia + 127) / 255;
    return RGB(r, g, b);
}
static const COLORREF SKIN_ACCENT[NSKINS] = {
    RGB(0, 200, 219), RGB(0, 203, 181), RGB(255, 72, 72),
    RGB(224, 148, 56), RGB(88, 184, 92), RGB(216, 128, 255),
    RGB(144, 166, 198), RGB(236, 100, 144), RGB(0, 103, 186), RGB(169, 80, 15)
};
/* 卫星/海拔/时间等辅助模块的幽灵位「调暗」色：夜间取强调色 ×0.20，白天取强调色与浅底混合 */
static const COLORREF SKIN_ACCENT_DIM[NSKINS] = {
    RGB(0, 40, 44), RGB(0, 41, 36), RGB(51, 14, 14),
    RGB(45, 30, 11), RGB(18, 37, 18), RGB(43, 26, 51),
    RGB(29, 33, 40), RGB(47, 20, 29), RGB(165, 203, 235), RGB(232, 199, 166)
};
/* 主时速及其他数字读数固定高对比中性色：暗色主题近白、日间主题深墨；幽灵位为同色系低亮中性灰 */
static const COLORREF SKIN_SPEED_COL[NSKINS] = {
    RGB(242,247,255), RGB(242,247,255), RGB(242,247,255), RGB(242,247,255), RGB(242,247,255),
    RGB(242,247,255), RGB(242,247,255), RGB(242,247,255), RGB(16,28,40), RGB(16,28,40)
};
static const COLORREF SKIN_SPEED_DIM[NSKINS] = {
    RGB(34,44,57), RGB(34,44,57), RGB(34,44,57), RGB(34,44,57), RGB(34,44,57),
    RGB(34,44,57), RGB(34,44,57), RGB(34,44,57), RGB(206,213,221), RGB(206,213,221)
};
/* 统计数值：比主车速低一档的柔和冷白/墨蓝（全平台统一） */
static const COLORREF SKIN_STAT_COL[NSKINS] = {
    RGB(212,224,239), RGB(212,224,239), RGB(212,224,239), RGB(212,224,239), RGB(212,224,239),
    RGB(212,224,239), RGB(212,224,239), RGB(212,224,239), RGB(48,69,92), RGB(48,69,92)
};
/* 顶栏日期：按主题单独调校的高可读柔和色调（夜间取浅色化强调色，日间取深墨强调色） */
static const COLORREF SKIN_TOPBAR_COL[NSKINS] = {
    RGB(126,224,240), RGB(126,230,212), RGB(255,158,164), RGB(247,205,146), RGB(158,224,164),
    RGB(231,180,255), RGB(200,214,234), RGB(255,176,198), RGB(22,78,124), RGB(122,66,20)
};
/* 各皮肤底图中「卫星信号/海拔高度」标签与状态文字的颜色 */
static const COLORREF SKIN_LABEL_COL[NSKINS] = {
    RGB(106, 148, 189), RGB(113, 177, 161), RGB(218, 107, 112),
    RGB(177, 141, 114), RGB(88, 165, 106), RGB(191, 119, 214),
    RGB(138, 154, 176), RGB(210, 121, 150), RGB(52, 88, 130), RGB(128, 64, 22)
};
/* 「时速大框」圆角边框线、分隔线、统计内板均已烘焙在皮肤底图内（与 Android legacy 同源），ui.c 不再重复绘制 */
/* 主文字色（顶栏/统计数值等；夜间为亮白，白天为深色墨字） */
static const COLORREF SKIN_TEXT_COL[NSKINS] = {
    RGB(238, 243, 249), RGB(238, 243, 249), RGB(238, 243, 249),
    RGB(238, 243, 249), RGB(238, 243, 249), RGB(238, 243, 249),
    RGB(238, 243, 249), RGB(245, 233, 238), RGB(16, 40, 68), RGB(52, 36, 20)
};
/* 统计行文字的前导零「幽灵位」极暗色：主文字色与统计面板底色约 1:9 混合，极暗但隐约可见 */
static const COLORREF SKIN_TEXT_DIM[NSKINS] = {
    RGB(32, 38, 50), RGB(29, 41, 46), RGB(45, 25, 26),
    RGB(39, 34, 31), RGB(27, 37, 31), RGB(42, 30, 53),
    RGB(32, 39, 57), RGB(36, 36, 52), RGB(204, 219, 228), RGB(226, 218, 196)
};
/* 罗盘配色：英文方位 / 中文方位（非北） / 高亮「北」 / 八角星底 / 外环 / 内环 / 刻度 */
static const COLORREF SKIN_EN_COL[NSKINS] = {
    RGB(182, 190, 202), RGB(182, 190, 202), RGB(182, 190, 202),
    RGB(182, 190, 202), RGB(182, 190, 202), RGB(182, 190, 202),
    RGB(176, 186, 202), RGB(206, 176, 188), RGB(74, 98, 128), RGB(110, 86, 58)
};
static const COLORREF SKIN_CN_COL[NSKINS] = {
    RGB(202, 208, 218), RGB(202, 208, 218), RGB(202, 208, 218),
    RGB(202, 208, 218), RGB(202, 208, 218), RGB(202, 208, 218),
    RGB(196, 204, 218), RGB(224, 190, 202), RGB(52, 76, 104), RGB(74, 54, 32)
};
static const COLORREF SKIN_YEL_COL[NSKINS] = {
    RGB(248, 214, 30), RGB(248, 214, 30), RGB(248, 214, 30),
    RGB(248, 214, 30), RGB(248, 214, 30), RGB(248, 214, 30),
    RGB(236, 206, 120), RGB(250, 190, 84), RGB(141, 91, 0), RGB(211, 47, 47)
};
static const COLORREF SKIN_STAR_COL[NSKINS] = {
    RGB(22, 27, 38), RGB(22, 27, 38), RGB(22, 27, 38),
    RGB(22, 27, 38), RGB(22, 27, 38), RGB(22, 27, 38),
    RGB(30, 34, 44), RGB(34, 24, 32), RGB(204, 218, 236), RGB(232, 220, 198)
};
static const COLORREF SKIN_RING_COL[NSKINS] = {
    RGB(112, 118, 130), RGB(112, 118, 130), RGB(112, 118, 130),
    RGB(112, 118, 130), RGB(112, 118, 130), RGB(112, 118, 130),
    RGB(116, 122, 136), RGB(126, 110, 120), RGB(98, 116, 138), RGB(128, 108, 82)
};
static const COLORREF SKIN_RINGIN_COL[NSKINS] = {
    RGB(70, 78, 92), RGB(70, 78, 92), RGB(70, 78, 92),
    RGB(70, 78, 92), RGB(70, 78, 92), RGB(70, 78, 92),
    RGB(74, 80, 94), RGB(84, 68, 78), RGB(158, 174, 194), RGB(182, 166, 142)
};
static const COLORREF SKIN_TICK_COL[NSKINS] = {
    RGB(150, 157, 170), RGB(150, 157, 170), RGB(150, 157, 170),
    RGB(150, 157, 170), RGB(150, 157, 170), RGB(150, 157, 170),
    RGB(150, 156, 170), RGB(160, 144, 156), RGB(116, 134, 156), RGB(132, 112, 88)
};
static const wchar_t *const SKIN_NAMES[NSKINS] = {
    L"星夜蓝", L"极光青", L"霓虹红", L"琥珀橙", L"萤火绿", L"暮光紫",
    L"月光银", L"玫瑰粉", L"晴空蓝", L"暖阳白"
};
static const wchar_t *const DIR16[16] = {
    L"正北", L"北偏东", L"东北", L"东偏北", L"正东", L"东偏南", L"东南", L"南偏东",
    L"正南", L"南偏西", L"西南", L"西偏南", L"正西", L"西偏北", L"西北", L"北偏西"
};

/* ---------------- 全局 UI 状态 ---------------- */
static HWND s_hwnd = 0;
static HWND s_taskbar = 0;
static HDC s_dcBack = 0, s_dcBg = 0, s_dcSrc = 0;
static HBITMAP s_bmBack = 0, s_bmBackOld = 0, s_bmBg = 0, s_bmBgOld = 0, s_bmBoot = 0;
static int s_backValid = 0;
static int s_winW = APP_W, s_winH = APP_H, s_dstW = APP_W, s_dstH = APP_H, s_offX = 0, s_offY = 0;
static double s_dispScale = 1.0;

static int s_skin = 1;
static COLORREF s_cText = C_WHITE, s_cAccent = RGB(0, 200, 219), s_cTopBar = RGB(126, 224, 240), s_cEn = RGB(182, 190, 202), s_cCn = RGB(202, 208, 218);
static COLORREF s_cYel = C_YELLOW, s_cStar = C_STAR, s_cRing = C_RING, s_cRingIn = C_RING_IN, s_cTick = C_TICK;
static double s_compCrs = 0.0;    /* 平滑后的显示航向 */
static int s_compDir = 0;        /* 带滞回的 16 方位索引 */
static int s_compInit = 0;
static HFONT s_fTop = 0, s_fValue = 0, s_fClock = 0, s_fStatus = 0;
static HFONT s_fAlt = 0, s_fSkin = 0, s_fCoord = 0, s_fLetterCN = 0, s_fLetterEN = 0, s_fBig = 0, s_fUnit = 0;

static int s_splash = 1;
static DWORD s_splashTick = 0;
static DWORD s_lastSec = 0;
static DWORD s_lastSaveTick = 0;
static int s_forceRedraw = 0;

static int s_btnDown = 0, s_btnMoved = 0;
static int s_btnX = 0, s_btnY = 0;
static DWORD s_btnDownTick = 0;
static int s_paused = 0;           /* 主窗口失活（设置在前台）时暂停界面刷新与 sats.txt 心跳 */
static int s_leavingDesktop = 0;   /* 设置页选择“WinCE 桌面”时置位：不再重藏任务栏 */

static BYTE *ReadWholeFile(const WCHAR *path, DWORD *outSize)
{
    HANDLE h;
    DWORD size, n = 0;
    BYTE *buf;
    h = CreateFileW(path, GENERIC_READ, FILE_SHARE_READ, NULL, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, NULL);
    if (h == INVALID_HANDLE_VALUE) return NULL;
    size = GetFileSize(h, NULL);
    if (size == 0 || size == 0xFFFFFFFF) { CloseHandle(h); return NULL; }
    buf = (BYTE *)malloc(size);
    if (!buf) { CloseHandle(h); return NULL; }
    if (!ReadFile(h, buf, size, &n, NULL) || n != size) {
        free(buf); CloseHandle(h); return NULL;
    }
    CloseHandle(h);
    if (outSize) *outSize = size;
    return buf;
}

/* 读取 24/32 位 BMP 到 32bpp(top-down) DIB Section，返回 HBITMAP；
   只接受 800x480 未压缩 24/32 位 BMP，并严格校验文件头与数据边界，损坏/缺失时返回 NULL */
static HBITMAP LoadBmpDib(const WCHAR *path, int *outW, int *outH)
{
    DWORD size = 0;
    BYTE *data = ReadWholeFile(path, &size);
    int w, hraw, h, bpp, topDown = 0, y, x, bytes;
    DWORD offBits, rowSize, comp, hdrSize;
    BITMAPINFO bi;
    void *bits = NULL;
    HBITMAP hb;

    if (!data) return NULL;
    if (size < 54 || data[0] != 'B' || data[1] != 'M') { free(data); return NULL; }
    memcpy(&hdrSize, data + 14, 4);
    memcpy(&offBits, data + 10, 4);
    memcpy(&w, data + 18, 4);
    memcpy(&hraw, data + 22, 4);
    { unsigned short bb; memcpy(&bb, data + 28, 2); bpp = bb; }
    memcpy(&comp, data + 30, 4);
    if (hdrSize < 40 || comp != 0 || (bpp != 24 && bpp != 32) || w != APP_W) {
        free(data); return NULL;
    }
    if (hraw < 0) { topDown = 1; h = -hraw; } else h = hraw;
    if (h != APP_H) { free(data); return NULL; }
    bytes = bpp / 8;
    rowSize = (DWORD)(((w * bpp + 31) / 32) * 4);
    if (offBits < 54 || offBits > size ||
        rowSize > (size - offBits) / (DWORD)h) {
        free(data); return NULL;
    }

    memset(&bi, 0, sizeof(bi));
    bi.bmiHeader.biSize = sizeof(BITMAPINFOHEADER);
    bi.bmiHeader.biWidth = w;
    bi.bmiHeader.biHeight = -h; /* top-down */
    bi.bmiHeader.biPlanes = 1;
    bi.bmiHeader.biBitCount = 32;
    bi.bmiHeader.biCompression = BI_RGB;
    hb = CreateDIBSection(s_dcBack, &bi, DIB_RGB_COLORS, &bits, NULL, 0);
    if (!hb || !bits) {
        if (hb) DeleteObject(hb);
        free(data); return NULL;
    }
    for (y = 0; y < h; y++) {
        const BYTE *src = data + offBits + (topDown ? y : (h - 1 - y)) * rowSize;
        BYTE *dst = (BYTE *)bits + (DWORD)y * (DWORD)w * 4;
        for (x = 0; x < w; x++) {
            dst[x*4 + 0] = src[x*bytes + 0];
            dst[x*4 + 1] = src[x*bytes + 1];
            dst[x*4 + 2] = src[x*bytes + 2];
            dst[x*4 + 3] = 255;
        }
    }
    free(data);
    if (outW) *outW = w;
    if (outH) *outH = h;
    return hb;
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
    lf.lfQuality = ANTIALIASED_QUALITY;   /* 灰度抗锯齿，消除点阵毛边，接近统计模块皮肤字的圆润观感 */
    lf.lfPitchAndFamily = DEFAULT_PITCH | FF_DONTCARE;
    w_copy(lf.lfFaceName, 32, face);
    return CreateFontIndirectW(&lf);
}

/* ================ 抗锯齿点阵文字（font.dat） ================
   WinCE 设备 GDI 字体为 1bit 点阵，中文/数字边缘有毛边；这里改为把 Noto Sans CJK(SC)/
   Liberation Sans(Arial 兼容) 预先渲染成 8bit alpha 字形表，运行时按主题色做 alpha
   混合直接写入后台 DIB，整屏文字都像统计模块皮肤字一样圆润平滑、无锯齿。
   font.dat 缺失或字体句柄未映射时自动退回原 GDI 文字，不影响功能。 */
#define AA_NFONT 10
typedef struct {
    unsigned short cp;
    short adv8;          /* 字宽（8.8 定点） */
    short left, top;     /* 相对基线/笔位的位图偏移 */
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
/* 局部刷新裁剪框（AA 文字直接写 DIB，必须自行按裁剪框限制混合范围） */
static int s_clipL = 0, s_clipT = 0, s_clipR = APP_W, s_clipB = APP_H;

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
    App_MakePath(path, MAX_PATH, L"font.dat");
    buf = (unsigned char *)ReadWholeFile(path, &sz);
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

static int FontId(HFONT f)
{
    if (!f) return -1;
    if (f == s_fTop) return 0;
    if (f == s_fCoord) return 0;   /* 底部经纬度：同顶栏思源黑体粗体 24px 抗锯齿 */
    if (f == s_fBig) return 1;
    if (f == s_fLetterCN) return 2;
    if (f == s_fSkin) return 3;
    if (f == s_fUnit) return 4;
    if (f == s_fClock) return 5;
    if (f == s_fValue) return 6;
    if (f == s_fAlt) return 7;
    if (f == s_fLetterEN) return 8;
    if (f == s_fStatus) return 9;
    return -1;
}

static const AAGlyph *AA_Find(int id, unsigned short cp)
{
    int k;
    AAFont *f = &s_aaf[id];
    for (k = 0; k < f->n; k++) if (f->g[k].cp == cp) return &f->g[k];
    return 0;
}

static int AA_Adv8(int id, unsigned short cp)
{
    const AAGlyph *g = AA_Find(id, cp);
    return g ? g->adv8 : (s_aaf[id].asc * 96);
}

static int AA_Width8(int id, const wchar_t *s)
{
    int w8 = 0;
    while (*s) { w8 += AA_Adv8(id, (unsigned short)*s); s++; }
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

/* 以墨迹包围盒垂直居中，求基线 y（比行框居中更贴合视觉中心） */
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
    if (gx < s_clipL) { int d = s_clipL - gx; if (d > x0) x0 = d; }
    if (gy < s_clipT) { int d = s_clipT - gy; if (d > y0) y0 = d; }
    if (gx + (int)g->w > s_clipR) { int d = s_clipR - gx; if (d < x1) x1 = d; }
    if (gy + (int)g->h > s_clipB) { int d = s_clipB - gy; if (d < y1) y1 = d; }
    if (x0 >= x1 || y0 >= y1) return;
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

/* 以 x8(8.8 定点笔位)、基线 baseY 绘制整串 */
static void AA_DrawBase(int id, const wchar_t *s, int x8, int baseY, COLORREF col)
{
    while (*s) {
        const AAGlyph *g = AA_Find(id, (unsigned short)*s);
        if (g) {
            if (g->w && g->h) AA_BlendGlyph(((x8 + 128) >> 8) + g->left, baseY + g->top, g, col);
            x8 += g->adv8;
        } else {
            x8 += AA_Adv8(id, (unsigned short)*s);
        }
        s++;
    }
}

static void DrawCentered(HDC dc, HFONT f, const wchar_t *s, int cx, int cy, COLORREF color)
{
    SIZE sz;
    int len = w_len(s);
    HFONT of;
    int id;
    if (!s || !s[0]) return;
    id = s_aaReady ? FontId(f) : -1;
    if (id >= 0 && dc == s_dcBack && s_backBits) {
        AA_DrawBase(id, s, cx * 256 - AA_Width8(id, s) / 2, AA_CenterBase(id, s, cy), color);
        return;
    }
    of = (HFONT)SelectObject(dc, f);
    SetTextColor(dc, color);
    SetBkMode(dc, TRANSPARENT);
    GetTextExtentExPointW(dc, s, len, 0, NULL, NULL, &sz);
    ExtTextOutW(dc, cx - sz.cx / 2, cy - sz.cy / 2, 0, NULL, s, len, NULL);
    SelectObject(dc, of);
}

/* 统计数值右对齐：自然数字（无幽灵前导零），数值统一右对齐、单位固定列（与 Android 全平台一致） */
static void DrawStatTextRight(HDC dc, const wchar_t *s, int xr, int cy, COLORREF color)
{
    int len, id;
    if (!s || !s[0]) return;
    len = w_len(s);
    id = (s_aaReady && dc == s_dcBack && s_backBits) ? FontId(s_fValue) : -1;
    if (id >= 0) {
        AA_DrawBase(id, s, xr * 256 - AA_Width8(id, s), AA_CenterBase(id, s, cy), color);
        return;
    }
    {
        SIZE sz;
        HFONT of = (HFONT)SelectObject(dc, s_fValue);
        SetTextColor(dc, color);
        SetBkMode(dc, TRANSPARENT);
        GetTextExtentExPointW(dc, s, len, 0, NULL, NULL, &sz);
        ExtTextOutW(dc, xr - sz.cx, cy - sz.cy / 2, 0, NULL, s, len, NULL);
        SelectObject(dc, of);
    }
}

static void DrawTextLeft(HDC dc, HFONT f, const wchar_t *s, int x, int cy, COLORREF color)
{
    SIZE sz;
    int len = w_len(s);
    HFONT of;
    int id;
    if (!s || !s[0]) return;
    id = s_aaReady ? FontId(f) : -1;
    if (id >= 0 && dc == s_dcBack && s_backBits) {
        AA_DrawBase(id, s, x * 256, AA_CenterBase(id, s, cy), color);
        return;
    }
    of = (HFONT)SelectObject(dc, f);
    SetTextColor(dc, color);
    SetBkMode(dc, TRANSPARENT);
    GetTextExtentExPointW(dc, s, len, 0, NULL, NULL, &sz);
    ExtTextOutW(dc, x, cy - sz.cy / 2, 0, NULL, s, len, NULL);
    SelectObject(dc, of);
}

/* GDI 画刷/画笔缓存（同 CarEntry），避免每帧绘制反复创建销毁 GDI 对象 */
#define GDI_CACHE_N 32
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

/* ---------------- 几何图形抗锯齿（直接 alpha 混合到后台 DIB） ----------------
   主界面底栏齿轮/电源图标、模块小图标、罗盘圆环/刻度/星形/指针、七段速度数字等
   原先用 GDI 画线/椭圆/多边形，边缘没有抗锯齿会出现阶梯锯齿。这里改用像素级覆盖率
   做 alpha 混合并遵守局部刷新裁剪框；后台 DIB 不可用时自动回退原 GDI 绘制。 */
#define AA_MAX_POLY 256
static unsigned char s_aacov[AA_MAX_POLY * AA_MAX_POLY];

static void AA_BlendPixel(int x, int y, int r, int g, int b, int a)
{
    unsigned char *d;
    int ia;
    if (!s_backBits || a <= 0) return;
    if (x < 0 || x >= APP_W || y < 0 || y >= APP_H) return;
    if (x < s_clipL || x >= s_clipR || y < s_clipT || y >= s_clipB) return;
    d = (unsigned char *)s_backBits + (DWORD)y * (DWORD)(APP_W * 4) + (DWORD)x * 4;
    if (a >= 255) { d[0] = (unsigned char)b; d[1] = (unsigned char)g; d[2] = (unsigned char)r; d[3] = 255; return; }
    ia = 255 - a;
    d[0] = (unsigned char)(((int)d[0] * ia + b * a + 127) / 255);
    d[1] = (unsigned char)(((int)d[1] * ia + g * a + 127) / 255);
    d[2] = (unsigned char)(((int)d[2] * ia + r * a + 127) / 255);
    d[3] = 255;
}

static void AA_DrawLine(int x1, int y1, int x2, int y2, int width, COLORREF color)
{
    double hw = (double)width * 0.5;
    double ax = x1 + 0.5, ay = y1 + 0.5, bx = x2 + 0.5, by = y2 + 0.5;
    double dx = bx - ax, dy = by - ay, len2 = dx * dx + dy * dy;
    int m = (int)hw + 2;
    int minx = (x1 < x2 ? x1 : x2) - m, maxx = (x1 > x2 ? x1 : x2) + m;
    int miny = (y1 < y2 ? y1 : y2) - m, maxy = (y1 > y2 ? y1 : y2) + m;
    int x, y, cr = GetRValue(color), cg = GetGValue(color), cb = GetBValue(color);
    if (minx < s_clipL) minx = s_clipL;
    if (maxx >= s_clipR) maxx = s_clipR - 1;
    if (miny < s_clipT) miny = s_clipT;
    if (maxy >= s_clipB) maxy = s_clipB - 1;
    for (y = miny; y <= maxy; y++) {
        for (x = minx; x <= maxx; x++) {
            double px = x + 0.5 - ax, py = y + 0.5 - ay;
            double t = len2 > 0.0 ? (px * dx + py * dy) / len2 : 0.0;
            double qx, qy, d, cov;
            if (t < 0.0) t = 0.0;
            if (t > 1.0) t = 1.0;
            qx = px - t * dx; qy = py - t * dy;
            d = sqrt(qx * qx + qy * qy);
            cov = hw + 0.5 - d;
            if (cov > 0.0) {
                if (cov > 1.0) cov = 1.0;
                AA_BlendPixel(x, y, cr, cg, cb, (int)(cov * 255.0 + 0.5));
            }
        }
    }
}

static void AA_DrawCircle(int cx, int cy, int r, int width, COLORREF color)
{
    double hw = (double)width * 0.5;
    double cxf = cx + 0.5, cyf = cy + 0.5, rf = (double)r;
    double rIn = rf - hw - 1.0, rOut = rf + hw + 1.0;
    int ext = (int)(rf + hw + 2.0);
    int minx = cx - ext, maxx = cx + ext, miny = cy - ext, maxy = cy + ext;
    int x, y, cr = GetRValue(color), cg = GetGValue(color), cb = GetBValue(color);
    if (rIn < 0.0) rIn = 0.0;
    if (minx < s_clipL) minx = s_clipL;
    if (maxx >= s_clipR) maxx = s_clipR - 1;
    if (miny < s_clipT) miny = s_clipT;
    if (maxy >= s_clipB) maxy = s_clipB - 1;
    for (y = miny; y <= maxy; y++) {
        double dy = y + 0.5 - cyf;
        for (x = minx; x <= maxx; x++) {
            double dx = x + 0.5 - cxf;
            double d2 = dx * dx + dy * dy;
            double d, cov;
            if (d2 < rIn * rIn || d2 > rOut * rOut) continue;
            d = sqrt(d2);
            cov = hw + 0.5 - fabs(d - rf);
            if (cov > 0.0) {
                if (cov > 1.0) cov = 1.0;
                AA_BlendPixel(x, y, cr, cg, cb, (int)(cov * 255.0 + 0.5));
            }
        }
    }
}

static void AA_DrawArc(int cx, int cy, double rad, double a0, double a1, double width, COLORREF color)
{
    double cxf = cx + 0.5, cyf = cy + 0.5, hw = width * 0.5;
    int ext = (int)(rad + hw + 2.0);
    int minx = cx - ext, maxx = cx + ext, miny = cy - ext, maxy = cy + ext;
    int x, y, cr = GetRValue(color), cg = GetGValue(color), cb = GetBValue(color);
    const double PI = 3.14159265358979;
    if (a0 < 0) a0 += 360.0;
    if (a1 < 0) a1 += 360.0;
    if (minx < s_clipL) minx = s_clipL;
    if (maxx >= s_clipR) maxx = s_clipR - 1;
    if (miny < s_clipT) miny = s_clipT;
    if (maxy >= s_clipB) maxy = s_clipB - 1;
    for (y = miny; y <= maxy; y++) {
        double dy = y + 0.5 - cyf;
        for (x = minx; x <= maxx; x++) {
            double dx = x + 0.5 - cxf;
            double d, cov, deg;
            int inside;
            d = sqrt(dx * dx + dy * dy);
            cov = hw + 0.5 - fabs(d - rad);
            if (cov <= 0.0) continue;
            deg = atan2(dy, dx) * 180.0 / PI;
            if (deg < 0.0) deg += 360.0;
            inside = (a0 <= a1) ? (deg >= a0 && deg <= a1) : (deg >= a0 || deg <= a1);
            if (!inside) continue;
            if (cov > 1.0) cov = 1.0;
            AA_BlendPixel(x, y, cr, cg, cb, (int)(cov * 255.0 + 0.5));
        }
    }
}

static void AA_FillCircle(int cx, int cy, int r, COLORREF color)
{
    double cxf = cx + 0.5, cyf = cy + 0.5, rf = (double)r;
    int ext = r + 2;
    int minx = cx - ext, maxx = cx + ext, miny = cy - ext, maxy = cy + ext;
    int x, y, cr = GetRValue(color), cg = GetGValue(color), cb = GetBValue(color);
    if (minx < s_clipL) minx = s_clipL;
    if (maxx >= s_clipR) maxx = s_clipR - 1;
    if (miny < s_clipT) miny = s_clipT;
    if (maxy >= s_clipB) maxy = s_clipB - 1;
    for (y = miny; y <= maxy; y++) {
        double dy = y + 0.5 - cyf;
        for (x = minx; x <= maxx; x++) {
            double dx = x + 0.5 - cxf;
            double cov = rf + 0.5 - sqrt(dx * dx + dy * dy);
            if (cov > 0.0) {
                if (cov > 1.0) cov = 1.0;
                AA_BlendPixel(x, y, cr, cg, cb, (int)(cov * 255.0 + 0.5));
            }
        }
    }
}

static double SdRoundRect(double px, double py, double cx, double cy, double hw, double hh, double rad)
{
    double qx = fabs(px - cx) - (hw - rad);
    double qy = fabs(py - cy) - (hh - rad);
    double ax = qx > 0.0 ? qx : 0.0;
    double ay = qy > 0.0 ? qy : 0.0;
    double mx = qx > qy ? qx : qy;
    if (mx > 0.0) mx = 0.0;
    return sqrt(ax * ax + ay * ay) + mx - rad;
}

static void AA_FillRoundRect(int cx, int cy, double hw, double hh, double rad, COLORREF color, int alpha)
{
    double cxf = (double)cx, cyf = (double)cy;
    int minx = (int)(cx - hw - 2), maxx = (int)(cx + hw + 2);
    int miny = (int)(cy - hh - 2), maxy = (int)(cy + hh + 2);
    int x, y, cr = GetRValue(color), cg = GetGValue(color), cb = GetBValue(color);
    if (minx < s_clipL) minx = s_clipL;
    if (maxx >= s_clipR) maxx = s_clipR - 1;
    if (miny < s_clipT) miny = s_clipT;
    if (maxy >= s_clipB) maxy = s_clipB - 1;
    for (y = miny; y <= maxy; y++) {
        for (x = minx; x <= maxx; x++) {
            double cov = 0.5 - SdRoundRect(x + 0.5, y + 0.5, cxf, cyf, hw, hh, rad);
            if (cov > 0.0) {
                if (cov > 1.0) cov = 1.0;
                AA_BlendPixel(x, y, cr, cg, cb, (int)(cov * alpha + 0.5));
            }
        }
    }
}

static void AA_StrokeRoundRect(int cx, int cy, double hw, double hh, double rad, double width, COLORREF color, int alpha)
{
    double cxf = (double)cx, cyf = (double)cy, hwd = width * 0.5;
    int minx = (int)(cx - hw - hwd - 2), maxx = (int)(cx + hw + hwd + 2);
    int miny = (int)(cy - hh - hwd - 2), maxy = (int)(cy + hh + hwd + 2);
    int x, y, cr = GetRValue(color), cg = GetGValue(color), cb = GetBValue(color);
    if (minx < s_clipL) minx = s_clipL;
    if (maxx >= s_clipR) maxx = s_clipR - 1;
    if (miny < s_clipT) miny = s_clipT;
    if (maxy >= s_clipB) maxy = s_clipB - 1;
    for (y = miny; y <= maxy; y++) {
        for (x = minx; x <= maxx; x++) {
            double d = fabs(SdRoundRect(x + 0.5, y + 0.5, cxf, cyf, hw, hh, rad));
            double cov = hwd + 0.5 - d;
            if (cov > 0.0) {
                if (cov > 1.0) cov = 1.0;
                AA_BlendPixel(x, y, cr, cg, cb, (int)(cov * alpha + 0.5));
            }
        }
    }
}

static void AA_DrawLineAlpha(int x1, int y1, int x2, int y2, int width, COLORREF color, int alpha)
{
    double hw = (double)width * 0.5;
    double ax = x1 + 0.5, ay = y1 + 0.5, bx = x2 + 0.5, by = y2 + 0.5;
    double dx = bx - ax, dy = by - ay, len2 = dx * dx + dy * dy;
    int m = (int)hw + 2;
    int minx = (x1 < x2 ? x1 : x2) - m, maxx = (x1 > x2 ? x1 : x2) + m;
    int miny = (y1 < y2 ? y1 : y2) - m, maxy = (y1 > y2 ? y1 : y2) + m;
    int x, y, cr = GetRValue(color), cg = GetGValue(color), cb = GetBValue(color);
    if (minx < s_clipL) minx = s_clipL;
    if (maxx >= s_clipR) maxx = s_clipR - 1;
    if (miny < s_clipT) miny = s_clipT;
    if (maxy >= s_clipB) maxy = s_clipB - 1;
    for (y = miny; y <= maxy; y++) {
        for (x = minx; x <= maxx; x++) {
            double px = x + 0.5 - ax, py = y + 0.5 - ay;
            double t = len2 > 0.0 ? (px * dx + py * dy) / len2 : 0.0;
            double qx, qy, d, cov;
            if (t < 0.0) t = 0.0;
            if (t > 1.0) t = 1.0;
            qx = px - t * dx; qy = py - t * dy;
            d = sqrt(qx * qx + qy * qy);
            cov = hw + 0.5 - d;
            if (cov > 0.0) {
                if (cov > 1.0) cov = 1.0;
                AA_BlendPixel(x, y, cr, cg, cb, (int)(cov * alpha + 0.5));
            }
        }
    }
}

static void FillPoly(HDC dc, const POINT *pts, int n, COLORREF color)
{
    int i, j, k, px, py, sy;
    int minx = 32767, maxx = -32768, miny = 32767, maxy = -32768;
    int w, h, cr = GetRValue(color), cg = GetGValue(color), cb = GetBValue(color);
    if (dc == s_dcBack && s_backBits && n >= 3) {
        for (i = 0; i < n; i++) {
            if (pts[i].x < minx) minx = pts[i].x;
            if (pts[i].x > maxx) maxx = pts[i].x;
            if (pts[i].y < miny) miny = pts[i].y;
            if (pts[i].y > maxy) maxy = pts[i].y;
        }
        minx -= 1; maxx += 1; miny -= 1; maxy += 1;
        if (minx < s_clipL) minx = s_clipL;
        if (maxx >= s_clipR) maxx = s_clipR - 1;
        if (miny < s_clipT) miny = s_clipT;
        if (maxy >= s_clipB) maxy = s_clipB - 1;
        if (minx < 0) minx = 0;
        if (miny < 0) miny = 0;
        if (maxx >= APP_W) maxx = APP_W - 1;
        if (maxy >= APP_H) maxy = APP_H - 1;
        w = maxx - minx + 1; h = maxy - miny + 1;
        if (w > 0 && h > 0 && w <= AA_MAX_POLY && h <= AA_MAX_POLY) {
            memset(s_aacov, 0, (size_t)w * h);
            /* 4× 垂直超采样 + 水平精确覆盖：每个像素中心坐标用 +0.5 与几何坐标对齐 */
            for (py = miny; py <= maxy; py++) {
                unsigned char *row = s_aacov + (py - miny) * w;
                for (sy = 0; sy < 4; sy++) {
                    double ys = py + ((double)sy + 0.5) * 0.25;
                    double xs[24];
                    int nx = 0;
                    for (i = 0; i < n; i++) {
                        double y1, y2, x1, x2, t;
                        j = (i + 1) % n;
                        y1 = pts[i].y + 0.5; y2 = pts[j].y + 0.5;
                        if ((y1 <= ys && y2 > ys) || (y2 <= ys && y1 > ys)) {
                            x1 = pts[i].x + 0.5; x2 = pts[j].x + 0.5;
                            t = (ys - y1) / (y2 - y1);
                            xs[nx++] = x1 + t * (x2 - x1);
                        }
                    }
                    for (i = 1; i < nx; i++) {
                        double v = xs[i];
                        for (j = i - 1; j >= 0 && xs[j] > v; j--) xs[j + 1] = xs[j];
                        xs[j + 1] = v;
                    }
                    for (k = 0; k + 1 < nx; k += 2) {
                        double xa = xs[k], xb = xs[k + 1];
                        int ia, ib;
                        if (xb <= minx || xa >= maxx + 1) continue;
                        if (xa < minx) xa = minx;
                        if (xb > maxx + 1) xb = maxx + 1;
                        ia = (int)xa; if ((double)ia > xa) ia--;
                        ib = (int)xb;
                        if (ia < minx) ia = minx;
                        if (ib > maxx) ib = maxx;
                        for (px = ia; px <= ib; px++) {
                            double rgt, lft;
                            int add, nv;
                            lft = xa > (double)px ? xa : (double)px;
                            rgt = xb < (double)(px + 1) ? xb : (double)(px + 1);
                            if (rgt <= lft) continue;
                            add = (int)((rgt - lft) * 63.0 + 0.5);
                            if (add <= 0) continue;
                            if (add > 63) add = 63;
                            nv = (int)row[px - minx] + add;
                            row[px - minx] = (unsigned char)(nv > 255 ? 255 : nv);
                        }
                    }
                }
            }
            for (py = miny; py <= maxy; py++) {
                unsigned char *row = s_aacov + (py - miny) * w;
                for (px = minx; px <= maxx; px++) {
                    int cv = row[px - minx];
                    if (cv) {
                        int a = cv >= 255 ? 255 : (cv * 255 + 126) / 252;
                        AA_BlendPixel(px, py, cr, cg, cb, a);
                    }
                }
            }
            return;
        }
    }
    {
        HBRUSH ob = (HBRUSH)SelectObject(dc, GetBrushC(color));
        HPEN op = (HPEN)SelectObject(dc, GetStockObject(NULL_PEN));
        Polygon(dc, pts, n);
        SelectObject(dc, op);
        SelectObject(dc, ob);
    }
}

static void DrawLineW(HDC dc, int x1, int y1, int x2, int y2, int width, COLORREF color)
{
    if (dc == s_dcBack && s_backBits) { AA_DrawLine(x1, y1, x2, y2, width, color); return; }
    {
        HPEN op = (HPEN)SelectObject(dc, GetPenC(color, width));
        MoveToEx(dc, x1, y1, NULL);
        LineTo(dc, x2, y2);
        SelectObject(dc, op);
    }
}

static void DrawCircle(HDC dc, int cx, int cy, int r, int width, COLORREF color)
{
    if (dc == s_dcBack && s_backBits) { AA_DrawCircle(cx, cy, r, width, color); return; }
    {
        HPEN op = (HPEN)SelectObject(dc, GetPenC(color, width));
        HBRUSH ob = (HBRUSH)SelectObject(dc, GetStockObject(NULL_BRUSH));
        Ellipse(dc, cx - r, cy - r, cx + r, cy + r);
        SelectObject(dc, ob);
        SelectObject(dc, op);
    }
}

static void DrawRoundBorder(HDC dc, int l, int t, int r, int b, int rad, COLORREF color)
{
    HPEN op = (HPEN)SelectObject(dc, GetPenC(color, 1));
    HBRUSH ob = (HBRUSH)SelectObject(dc, GetStockObject(NULL_BRUSH));
    RoundRect(dc, l, t, r, b, rad, rad);
    SelectObject(dc, ob);
    SelectObject(dc, op);
}

static void DrawVLine(HDC dc, int x, int y0, int y1, int w, COLORREF color)
{
    RECT r;
    r.left = x; r.top = y0; r.right = x + w; r.bottom = y1;
    FillRect(dc, &r, GetBrushC(color));
}

static void DrawHLine(HDC dc, int x0, int x1, int y, int w, COLORREF color)
{
    RECT r;
    r.left = x0; r.top = y; r.right = x1; r.bottom = y + w;
    FillRect(dc, &r, GetBrushC(color));
}

static void DrawDot(HDC dc, int cx, int cy, int r, COLORREF color)
{
    if (dc == s_dcBack && s_backBits) { AA_FillCircle(cx, cy, r, color); return; }
    {
        HBRUSH ob = (HBRUSH)SelectObject(dc, GetBrushC(color));
        HPEN op = (HPEN)SelectObject(dc, GetStockObject(NULL_PEN));
        Ellipse(dc, cx - r, cy - r, cx + r + 1, cy + r + 1);
        SelectObject(dc, op);
        SelectObject(dc, ob);
    }
}

static void DrawRectOutline(HDC dc, int l, int t, int r, int b, int w, COLORREF color)
{
    DrawLineW(dc, l, t, r, t, w, color);
    DrawLineW(dc, r, t, r, b, w, color);
    DrawLineW(dc, r, b, l, b, w, color);
    DrawLineW(dc, l, b, l, t, w, color);
}

/* 模块拟形图案标识（线条风格同统计行小图标） kind: 0卫星 1海拔山 2时钟 3调色板(皮肤) */
static void DrawModuleIcon(HDC dc, int kind, int cx, int cy, COLORREF c)
{
    int w = 2;
    if (kind == 0) {
        /* 卫星：实心机身 + 左右太阳能板 + 天线 */
        RECT rb;
        rb.left = cx - 3; rb.top = cy - 4; rb.right = cx + 4; rb.bottom = cy + 5;
        FillRect(dc, &rb, GetBrushC(c));
        DrawRectOutline(dc, cx - 11, cy - 7, cx - 5, cy + 6, w, c);
        DrawRectOutline(dc, cx + 5, cy - 7, cx + 11, cy + 6, w, c);
        DrawLineW(dc, cx - 5, cy, cx - 3, cy, w, c);
        DrawLineW(dc, cx + 3, cy, cx + 5, cy, w, c);
        DrawLineW(dc, cx + 2, cy - 4, cx + 6, cy - 9, w, c);
    } else if (kind == 1) {
        /* 海拔：双峰山形 */
        DrawLineW(dc, cx - 11, cy + 6, cx - 3, cy - 6, w, c);
        DrawLineW(dc, cx - 3, cy - 6, cx + 1, cy + 1, w, c);
        DrawLineW(dc, cx + 1, cy + 1, cx + 4, cy - 3, w, c);
        DrawLineW(dc, cx + 4, cy - 3, cx + 11, cy + 6, w, c);
    } else if (kind == 2) {
        /* 时间：时钟 */
        DrawCircle(dc, cx, cy, 9, w, c);
        DrawLineW(dc, cx, cy, cx, cy - 5, w, c);
        DrawLineW(dc, cx, cy, cx + 4, cy + 1, w, c);
    } else {
        /* 皮肤：调色板 */
        DrawCircle(dc, cx, cy, 9, w, c);
        DrawDot(dc, cx - 4, cy - 4, 2, c);
        DrawDot(dc, cx + 1, cy - 5, 2, c);
        DrawDot(dc, cx + 5, cy, 2, c);
        DrawCircle(dc, cx - 2, cy + 4, 2, w, c);
    }
}

/* 左栏两行拟形图标：与安卓端一致（卫星碟形 / 双峰山形），绘制位置由居中布局动态计算 */
static void DrawRowSatIcon(int cx, int cy, COLORREF c)
{
    /* 与 Android MainView.drawSatModuleIcon 同几何：圆角卫星主体 + 左右太阳翼（带栅格）+ 顶部天线 */
    double by = cy + 1.0;
    int byc = cy + 1;
    int sgn;
    if (s_backBits) {
        AA_StrokeRoundRect(cx, byc, 4.75, 4.75, 1.8, 2.0, c, 255);
        AA_DrawLine(cx, (int)floor(by - 4.75 + 0.5), cx, (int)floor(cy - 7.2 + 0.5), 2, c);
        AA_FillRoundRect(cx, cy - 8, 1.35, 1.35, 1.35, c, 255);
        for (sgn = -1; sgn <= 1; sgn += 2) {
            int wc = cx + (int)floor(sgn * 9.9 + 0.5);
            AA_StrokeRoundRect(wc, byc, 3.3, 4.2, 1.2, 1.9, c, 255);
            AA_DrawLine(wc, (int)floor(by - 3.5 + 0.5), wc, (int)floor(by + 3.5 + 0.5), 1, c);
            AA_DrawLine(cx + sgn * 5, byc, cx + sgn * 7, byc, 2, c);
        }
    } else {
        DrawCircle(s_dcBack, cx, byc, 5, 2, c);
        DrawLineW(s_dcBack, cx, (int)floor(by - 4.75 + 0.5), cx, (int)floor(cy - 7.2 + 0.5), 2, c);
        DrawDot(s_dcBack, cx, cy - 8, 1, c);
        for (sgn = -1; sgn <= 1; sgn += 2) {
            int wc = cx + (int)floor(sgn * 9.9 + 0.5);
            DrawRectOutline(s_dcBack, wc - 3, byc - 4, wc + 3, byc + 4, 2, c);
            DrawLineW(s_dcBack, wc, byc - 3, wc, byc + 3, 1, c);
            DrawLineW(s_dcBack, cx + sgn * 5, byc, cx + sgn * 7, byc, 2, c);
        }
    }
}

static void DrawRowMountainIcon(int cx, int cy, COLORREF c)
{
    if (s_backBits) {
        AA_DrawLine(cx - 11, cy + 6, cx - 2, cy - 6, 2, c);
        AA_DrawLine(cx - 2, cy - 6, cx + 4, cy + 2, 2, c);
        AA_DrawLine(cx + 4, cy + 2, cx + 8, cy - 3, 2, c);
        AA_DrawLine(cx + 8, cy - 3, cx + 13, cy + 6, 2, c);
        AA_DrawLine(cx - 11, cy + 6, cx + 13, cy + 6, 2, c);
    } else {
        DrawLineW(s_dcBack, cx - 11, cy + 6, cx - 2, cy - 6, 2, c);
        DrawLineW(s_dcBack, cx - 2, cy - 6, cx + 4, cy + 2, 2, c);
        DrawLineW(s_dcBack, cx + 4, cy + 2, cx + 8, cy - 3, 2, c);
        DrawLineW(s_dcBack, cx + 8, cy - 3, cx + 13, cy + 6, 2, c);
        DrawLineW(s_dcBack, cx - 11, cy + 6, cx + 13, cy + 6, 2, c);
    }
}

static int RowFontW8(HDC dc, HFONT f, const wchar_t *s)
{
    int id = (s_aaReady && s_backBits) ? FontId(f) : -1;
    SIZE sz;
    HFONT of;
    if (id >= 0) return AA_Width8(id, s);
    of = (HFONT)SelectObject(dc, f);
    GetTextExtentExPointW(dc, s, w_len(s), 0, NULL, NULL, &sz);
    SelectObject(dc, of);
    return sz.cx * 256;
}

/* 顶栏圆角玻璃胶囊功能入口：与 Android 统一（左设置 / 右退出，与换肤胶囊同底框），比底栏圆钮视觉面积更大且避开底部区域 */
static void AA_FillChamfer(int cx, int cy, double hw, double hh, double ch, COLORREF c, int alpha)
{
    int y, x, y0 = cy - (int)hh - 1, y1 = cy + (int)hh + 1;
    int cr = GetRValue(c), cg = GetGValue(c), cb = GetBValue(c);
    for (y = y0; y <= y1; y++) {
        double dy = fabs((double)y + 0.5 - (double)cy);
        double inset, half;
        int xa, xb;
        if (dy > hh) continue;
        inset = (dy > hh - ch) ? (dy - (hh - ch)) : 0.0;
        half = hw - inset;
        if (half <= 0.0) continue;
        xa = (int)floor((double)cx + 0.5 - half);
        xb = (int)ceil((double)cx + 0.5 + half) - 1;
        for (x = xa; x <= xb; x++) AA_BlendPixel(x, y, cr, cg, cb, alpha);
    }
}

static void DrawChamferOutline(int cx, int cy, double hw, double hh, double ch, int width, COLORREF c, int alpha)
{
    double l = (double)cx + 0.5 - hw, r = (double)cx + 0.5 + hw;
    double t = (double)cy + 0.5 - hh, b = (double)cy + 0.5 + hh;
    int xs[8], ys[8], i;
    xs[0] = (int)floor(l + 0.5); ys[0] = (int)floor(t + ch + 0.5);
    xs[1] = (int)floor(l + ch + 0.5); ys[1] = (int)floor(t + 0.5);
    xs[2] = (int)floor(r - ch + 0.5); ys[2] = (int)floor(t + 0.5);
    xs[3] = (int)floor(r + 0.5); ys[3] = (int)floor(t + ch + 0.5);
    xs[4] = (int)floor(r + 0.5); ys[4] = (int)floor(b - ch + 0.5);
    xs[5] = (int)floor(r - ch + 0.5); ys[5] = (int)floor(b + 0.5);
    xs[6] = (int)floor(l + ch + 0.5); ys[6] = (int)floor(b + 0.5);
    xs[7] = (int)floor(l + 0.5); ys[7] = (int)floor(b - ch + 0.5);
    for (i = 0; i < 8; i++) {
        int j = (i + 1) % 8;
        AA_DrawLineAlpha(xs[i], ys[i], xs[j], ys[j], width, c, alpha);
    }
}

static void DrawGearIcon(HDC dc, int cx, int cy, double scale, COLORREF c)
{
    /* 与 Android MainView.drawGearIcon 同几何：中空圆环 + 8 个梯形齿（旧版中心放射线像太阳，已弃用） */
    static const double RR[4] = { 4.8, 7.8, 7.8, 4.8 };
    static const double HW[4] = { 1.45, 1.25, -1.25, -1.45 };
    const double PI = 3.14159265358979;
    int i, j, sw = (int)(2.0 * scale + 0.5), rr = (int)(4.4 * scale + 0.5);
    if (sw < 2) sw = 2;
    if (rr < 2) rr = 2;
    if (dc == s_dcBack && s_backBits) AA_DrawCircle(cx, cy, rr, sw, c);
    else DrawCircle(dc, cx, cy, rr, sw, c);
    for (i = 0; i < 8; i++) {
        double a = (double)i * PI / 4.0, ca = cos(a), sa = sin(a);
        POINT pts[4];
        for (j = 0; j < 4; j++) {
            double r = RR[j] * scale, hw = HW[j] * scale;
            pts[j].x = cx + (int)floor(r * ca - hw * sa + 0.5);
            pts[j].y = cy + (int)floor(r * sa + hw * ca + 0.5);
        }
        FillPoly(dc, pts, 4, c);
    }
}

static void DrawPowerIcon(HDC dc, int cx, int cy, double scale, COLORREF c)
{
    if (dc == s_dcBack && s_backBits) {
        double PI = 3.14159265358979;
        double cxf = cx + 0.5, cyf = cy + 2.0 * scale + 0.5;
        double R = 8.0 * scale, hw = 0.92 * scale;
        double rIn = R - hw - 0.5, rOut = R + hw + 0.5;
        double sw = 1.85 * scale;
        int x, y, cr = GetRValue(c), cg = GetGValue(c), cb = GetBValue(c);
        int lim = (int)ceil(12.0 * scale) + 2;
        for (y = cy - lim; y <= cy + lim; y++) {
            for (x = cx - lim; x <= cx + lim; x++) {
                double dx = x + 0.5 - cxf, dy = y + 0.5 - cyf;
                double d2 = dx * dx + dy * dy;
                double d, cov, deg;
                if (d2 < rIn * rIn || d2 > rOut * rOut) continue;
                d = sqrt(d2);
                cov = hw + 0.5 - fabs(d - R);
                if (cov <= 0.0) continue;
                deg = atan2(dx, -dy) * 180.0 / PI;
                if (deg < 0.0) deg += 360.0;
                if (deg < 38.0 || deg > 322.0) continue;
                if (cov > 1.0) cov = 1.0;
                AA_BlendPixel(x, y, cr, cg, cb, (int)(cov * 255.0 + 0.5));
            }
        }
        AA_DrawLine(cx, cy - (int)floor(10.0 * scale + 0.5), cx, cy + (int)floor(1.0 * scale + 0.5), sw, c);
        return;
    }
    {
        POINT pts[41];
        int i;
        HPEN op = (HPEN)SelectObject(dc, GetPenC(c, 2));
        double PI = 3.14159265358979;
        for (i = 0; i <= 40; i++) {
            double deg = 38.0 + (322.0 - 38.0) * i / 40.0;
            double rad = deg * PI / 180.0;
            pts[i].x = cx + (int)(8.0 * scale * sin(rad) + 0.5);
            pts[i].y = cy + (int)(2.0 * scale - 8.0 * scale * cos(rad) + 0.5);
        }
        Polyline(dc, pts, 41);
        MoveToEx(dc, cx, cy - (int)(10.0 * scale + 0.5), NULL);
        LineTo(dc, cx, cy + (int)(1.0 * scale + 0.5));
        SelectObject(dc, op);
    }
}

/* 主界面胶囊玻璃三档主题效果：标准（由调用方按原参数绘制）/ 霓虹辉光 / 极简哑光；浅色底霓虹自动收敛外发光。
   返回 1 表示已按主题效果绘制，0 表示走标准玻璃。 */
static int DrawMainGlassEffect(int cx, int cy, double hw, double hh, double rad, COLORREF accent)
{
    int eff = g_cfg.theme_effect;
    int light = (s_skin >= 9);
    int emp, hwi = (int)(hw + 0.5);
    if (eff == 0) return 0;
    emp = (int)((hw * 2.0) * 0.28 + 0.5);
    if (emp > 22) emp = 22;
    if (emp < 4) emp = 4;
    if (eff == 1) {
        if (light) {
            AA_StrokeRoundRect(cx, cy, hw, hh, rad, 6.5, accent, 28);
            AA_StrokeRoundRect(cx, cy, hw, hh, rad, 4.5, accent, 48);
            AA_FillRoundRect(cx, cy, hw, hh, rad, accent, 40);
            AA_StrokeRoundRect(cx, cy, hw, hh, rad, 1.9, accent, 242);
            AA_StrokeRoundRect(cx, cy, hw - 3.5, hh - 3.5, rad > 3 ? rad - 3 : 2, 0.9, accent, 118);
            AA_DrawLineAlpha(cx - hwi + emp, cy - (int)hh + 2, cx + hwi - emp, cy - (int)hh + 2, 1, accent, 152);
        } else {
            AA_StrokeRoundRect(cx, cy, hw, hh, rad, 8.6, accent, 48);
            AA_StrokeRoundRect(cx, cy, hw, hh, rad, 4.5, accent, 78);
            AA_FillRoundRect(cx, cy, hw, hh, rad, accent, 46);
            AA_StrokeRoundRect(cx, cy, hw, hh, rad, 1.8, accent, 246);
            AA_StrokeRoundRect(cx, cy, hw - 3.5, hh - 3.5, rad > 3 ? rad - 3 : 2, 1.0, accent, 128);
            AA_DrawLineAlpha(cx - hwi + emp, cy - (int)hh + 2, cx + hwi - emp, cy - (int)hh + 2, 1, accent, 176);
            AA_DrawLineAlpha(cx - hwi + emp + 6, cy - (int)hh + 4, cx + hwi - emp - 6, cy - (int)hh + 4, 1, accent, 126);
        }
        return 1;
    }
    if (eff == 2) {
        AA_FillRoundRect(cx, cy, hw, hh, rad, accent, 58);
        AA_StrokeRoundRect(cx, cy, hw, hh, rad, 1.3, accent, light ? 190 : 168);
        return 1;
    }
    return 0;
}

/* 顶栏功能入口（左设置 / 右退出）：与右下换肤胶囊同款胶囊玻璃底框（圆角 = 高度的一半），保证主界面按钮形状统一 */
static void DrawTopBadge(int cx, int cy, int isGear, int w, int h, double ch, double iconScale, COLORREF accent)
{
    double hw = w * 0.5, hh = h * 0.5;
    int rad = (int)(h * 0.5 + 0.5);   /* 胶囊：圆角 = 高度的一半 */
    int emp = (int)(w * 0.28 + 0.5);
    if (emp > 22) emp = 22;
    if (emp < 4) emp = 4;
    (void)ch;
    if (!DrawMainGlassEffect(cx, cy, hw, hh, rad, accent)) {
        AA_StrokeRoundRect(cx, cy, hw, hh, rad, 4.5, accent, 26);            /* 外圈柔光 */
        AA_FillRoundRect(cx, cy, hw, hh, rad, accent, 34);                  /* 半透明主题填充 */
        AA_StrokeRoundRect(cx, cy, hw, hh, rad, 1.2, accent, 205);          /* 主边框 */
        AA_StrokeRoundRect(cx, cy, hw - 3.5, hh - 3.5, rad > 3 ? rad - 3 : 2, 0.8, accent, 62); /* 内描边 */
        AA_DrawLineAlpha(cx - (int)hw + emp, cy - (int)hh + 2, cx + (int)hw - emp, cy - (int)hh + 2, 1, accent, 92); /* 顶部高光 */
    }
    /* 图标按内框可用高度收敛：字形总高 20k，需在 36 高按钮内留出上下等距留白，否则顶到内描边显不居中 */
    if (iconScale > h * 0.030) iconScale = h * 0.030;   /* 字形总高 ≈ 0.60h */
    if (isGear) DrawGearIcon(s_dcBack, cx, cy, iconScale, accent);
    else DrawPowerIcon(s_dcBack, cx, cy, iconScale, accent);
}

static BOOL LoadSkin(int idx)
{
    WCHAR name[32], path[MAX_PATH];
    {
        int w = 0, h = 0;
        HBITMAP hb;
        wsprintfW(name, L"skin%d.bmp", idx);
        App_MakePath(path, MAX_PATH, name);
        hb = LoadBmpDib(path, &w, &h);
        if (!hb) return FALSE;
        if (s_bmBg) {
            if (s_bmBgOld) SelectObject(s_dcBg, s_bmBgOld);
            DeleteObject(s_bmBg);
        }
        s_bmBg = hb;
        s_bmBgOld = (HBITMAP)SelectObject(s_dcBg, s_bmBg);
    }
    return TRUE;
}

/* ---------------- 各功能区域绘制 ---------------- */
static const unsigned char SEG_MAP[10] = {
    0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F
};
#define SEG_A 0x01
#define SEG_B 0x02
#define SEG_C 0x04
#define SEG_D 0x08
#define SEG_E 0x10
#define SEG_F 0x20
#define SEG_G 0x40

static void SegH(HDC dc, int xL, int xR, int yC, int t, COLORREF c)
{
    POINT p[6];
    int h = t / 2;
    p[0].x = xL;      p[0].y = yC;
    p[1].x = xL + h;  p[1].y = yC - h;
    p[2].x = xR - h;  p[2].y = yC - h;
    p[3].x = xR;      p[3].y = yC;
    p[4].x = xR - h;  p[4].y = yC + h;
    p[5].x = xL + h;  p[5].y = yC + h;
    FillPoly(dc, p, 6, c);
}

static void SegV(HDC dc, int xC, int yT, int yB, int t, COLORREF c)
{
    POINT p[6];
    int h = t / 2;
    p[0].x = xC;      p[0].y = yT;
    p[1].x = xC + h;  p[1].y = yT + h;
    p[2].x = xC + h;  p[2].y = yB - h;
    p[3].x = xC;      p[3].y = yB;
    p[4].x = xC - h;  p[4].y = yB - h;
    p[5].x = xC - h;  p[5].y = yT + h;
    FillPoly(dc, p, 6, c);
}

static void DrawDigit(HDC dc, int x, int y, int w, int h, int t, int digit, COLORREF c)
{
    unsigned char m = SEG_MAP[digit % 10];
    int g = 3;
    int xL = x + t / 2 + g;
    int xR = x + w - t / 2 - g;
    if (m & SEG_A) SegH(dc, xL, xR, y + t / 2, t, c);
    if (m & SEG_G) SegH(dc, xL, xR, y + h / 2, t, c);
    if (m & SEG_D) SegH(dc, xL, xR, y + h - t / 2, t, c);
    if (m & SEG_F) SegV(dc, x + t / 2, y + t / 2 + g, y + h / 2 - g, t, c);
    if (m & SEG_B) SegV(dc, x + w - t / 2, y + t / 2 + g, y + h / 2 - g, t, c);
    if (m & SEG_E) SegV(dc, x + t / 2, y + h / 2 + g, y + h - t / 2 - g, t, c);
    if (m & SEG_C) SegV(dc, x + w - t / 2, y + h / 2 + g, y + h - t / 2 - g, t, c);
}

static void DrawSpeedDigits(HDC dc, int speed, COLORREF c, COLORREF cdim)
{
    int v = speed;
    if (v < 0) v = 0;
    if (v > 999) v = 999;
    /* 三位数显示：不足 100 时百位前导 0 调暗；不足 10 时十位前导 0 也调暗；个位始终亮色 */
    DrawDigit(dc, DIG_X0, DIG_Y, DIG_W, DIG_H, DIG_T, v / 100, (v < 100) ? cdim : c);
    DrawDigit(dc, DIG_X0 + DIG_PITCH, DIG_Y, DIG_W, DIG_H, DIG_T, (v / 10) % 10, (v < 10) ? cdim : c);
    DrawDigit(dc, DIG_X0 + DIG_PITCH * 2, DIG_Y, DIG_W, DIG_H, DIG_T, v % 10, c);
}

static void FormatLunar(int y, int m, int d, wchar_t *out, int outChars)
{
    static const wchar_t *MON[12] = { L"正", L"二", L"三", L"四", L"五", L"六", L"七", L"八", L"九", L"十", L"冬", L"腊" };
    static const wchar_t *NUM[10] = { L"", L"一", L"二", L"三", L"四", L"五", L"六", L"七", L"八", L"九" };
    int ly, lm, ld, leap;
    wchar_t day[16];
    out[0] = 0;
    if (Astro_SolarToLunar(y, m, d, &ly, &lm, &ld, &leap) != 0) return;
    if (ld == 10) w_copy(day, 16, L"初十");
    else if (ld == 20) w_copy(day, 16, L"二十");
    else if (ld == 30) w_copy(day, 16, L"三十");
    else if (ld < 10) wsprintfW(day, L"初%s", NUM[ld]);
    else if (ld < 20) wsprintfW(day, L"十%s", NUM[ld - 10]);
    else if (ld < 30) wsprintfW(day, L"廿%s", NUM[ld - 20]);
    else day[0] = 0;
    wsprintfW(out, L"%s%s月%s", leap ? L"闰" : L"", MON[lm - 1], day);
    (void)outChars;
}

/* 十二时辰：23:00-00:59 子时，01:00-02:59 丑时 … 每两小时一辰 */
static const wchar_t *ShichenName(int hour)
{
    static const wchar_t *const SHI[12] = {
        L"子时", L"丑时", L"寅时", L"卯时", L"辰时", L"巳时",
        L"午时", L"未时", L"申时", L"酉时", L"戌时", L"亥时"
    };
    if (hour < 0) hour = 0;
    return SHI[((hour + 1) / 2) % 12];
}

static void DrawTopBar(HDC dc, const SYSTEMTIME *st)
{
    static const wchar_t *WD[7] = { L"星期日", L"星期一", L"星期二", L"星期三", L"星期四", L"星期五", L"星期六" };
    wchar_t lunar[32], buf[192], simTag[24];
    FormatLunar(st->wYear, st->wMonth, st->wDay, lunar, 32);
    simTag[0] = 0;
    if (g_cfg.sim) w_copy(simTag, 24, L" · 演示");
    wsprintfW(buf, L"%d年%d月%d日 %s · 农历%s %s · %s%s",
              st->wYear, st->wMonth, st->wDay, WD[st->wDayOfWeek % 7],
              lunar, Astro_SolarTermName(st->wYear, st->wMonth, st->wDay),
              Astro_Constellation(st->wMonth, st->wDay), simTag);
    /* 顶栏日期：按主题调校的柔和高对比色；左右胶囊按钮内缘间距 668px，
       日期串过长（如演示标签/较长农历）时自动降为 22px 常规字重，避免压到按钮 */
    if (s_aaReady && s_backBits && AA_Width8(0, buf) > 668 * 256)
        DrawCentered(dc, s_fStatus, buf, 400, 28, s_cTopBar);
    else
        DrawCentered(dc, s_fTop, buf, 400, 28, s_cTopBar);
}

static void DrawCompass(HDC dc, int fix)
{
    int cx = COMPASS_CX, cy = COMPASS_CY;
    int i;
    double k = (double)COMPASS_R / 104.0;   /* 与 Android legacy 同比例：半径缩放系数 */
    double crs = fix ? s_compCrs : 0.0;
    double PI = 3.14159265358979;
    static const wchar_t *LBL_CN[4] = { L"北", L"东", L"南", L"西" };
    static const wchar_t *LBL_CN8[4] = { L"东北", L"东南", L"西南", L"西北" };
    int dimA = fix ? 255 : 217;   /* 无定位整圈/刻度压暗约 15%，与地球搜索中状态一致 */
    COLORREF bgApprox = (s_skin >= 9) ? RGB(246, 240, 226) : RGB(7, 14, 28);

    while (crs < 0.0) crs += 360.0;
    while (crs >= 360.0) crs -= 360.0;

    /* 与地球同款：主题色外晕 + 1.2px 外缘（无定位收敛，不做呼吸动画避免额外 CPU） */
    if (dc == s_dcBack && s_backBits) {
        AA_StrokeRoundRect(cx, cy, COMPASS_R + 3.0 * k, COMPASS_R + 3.0 * k, COMPASS_R + 3.0 * k,
                           5.5 * k, s_cAccent, fix ? 14 : 6);
        AA_StrokeRoundRect(cx, cy, COMPASS_R + 1.5 * k, COMPASS_R + 1.5 * k, COMPASS_R + 1.5 * k,
                           1.2, s_cAccent, fix ? 84 : 36);
    }
    /* 背后暗色八角星 */
    {
        POINT sp[16];
        COLORREF sc = fix ? s_cStar : BlendColor(s_cStar, bgApprox, dimA);
        for (i = 0; i < 16; i++) {
            double a = (double)i * 22.5 - crs;
            double r = ((i & 1) ? 24.0 : 74.0) * k;
            double rad = a * PI / 180.0;
            sp[i].x = cx + (int)(r * sin(rad));
            sp[i].y = cy - (int)(r * cos(rad));
        }
        FillPoly(dc, sp, 16, sc);
    }
    /* 圆环 */
    {
        COLORREF rc = fix ? s_cRing : BlendColor(s_cRing, bgApprox, dimA);
        COLORREF ric = fix ? s_cRingIn : BlendColor(s_cRingIn, bgApprox, dimA);
        DrawCircle(dc, cx, cy, COMPASS_R, 1, rc);
        DrawCircle(dc, cx, cy, COMPASS_R - 1, 1, rc);
        DrawCircle(dc, cx, cy, COMPASS_R - (int)(7.0 * k + 0.5), 1, ric);
    }
    /* 刻度两级：45° 主刻度（90° 轴位再加长加粗）；15° 普通刻度降低不透明度 */
    for (i = 0; i < 24; i++) {
        double a = (double)i * 15.0 - crs;
        double rad = a * PI / 180.0;
        int m45 = (i % 3 == 0), m90 = (i % 6 == 0);
        int r1 = COMPASS_R - (int)((m90 ? 12.5 : (m45 ? 10.5 : 6.0)) * k + 0.5);
        int r2 = COMPASS_R - 2;
        int x1 = cx + (int)(r1 * sin(rad) + 0.5);
        int y1 = cy - (int)(r1 * cos(rad) + 0.5);
        int x2 = cx + (int)(r2 * sin(rad) + 0.5);
        int y2 = cy - (int)(r2 * cos(rad) + 0.5);
        int talpha = m45 ? dimA : (fix ? 148 : 105);
        if (dc == s_dcBack && s_backBits)
            AA_DrawLineAlpha(x1, y1, x2, y2, m90 ? 2 : 1, s_cTick, talpha);
        else
            DrawLineW(dc, x1, y1, x2, y2, 1, BlendColor(s_cTick, bgApprox, talpha));
    }
    /* 八个方位字母 */
    for (i = 0; i < 8; i++) {
        double a = (double)i * 45.0 - crs;
        double rad = a * PI / 180.0;
        int r = (int)((((i & 1) == 0) ? 82.0 : 70.0) * k + 0.5);   /* 主方位 82k / 斜方位 70k，均完整落在内环以内 */
        int x = cx + (int)(r * sin(rad) + (sin(rad) >= 0 ? 0.5 : -0.5));
        int y = cy - (int)(r * cos(rad) + (cos(rad) >= 0 ? 0.5 : -0.5));
        if ((i & 1) == 0) {
            int kk = i / 2;
            COLORREF col = (kk == 0) ? s_cYel : s_cCn;
            if (!fix) col = BlendColor(col, bgApprox, dimA);
            DrawCentered(dc, s_fLetterCN, LBL_CN[kk], x, y, col);
        } else {
            int kk = i / 2;
            DrawCentered(dc, s_fUnit, LBL_CN8[kk], x, y, fix ? s_cEn : BlendColor(s_cEn, bgApprox, dimA));
        }
    }
    /* 航向指针：柔光箭头 + 暗色描边 + 细尾针 + 中轴高光（与 Android drawCompass 同几何/同描边） */
    {
        COLORREF arrowCol = fix ? C_RED : s_cEn;
        POINT tl[3], tr[3], otl[3], otr[3];
        int tw = (int)(2.0 * k + 0.5); if (tw < 1) tw = 1;
        /* 暗色描边（扩大约 1.3px）：提升亮色皮肤对比 */
        otl[0].x = cx; otl[0].y = cy - (int)(63.4 * k + 0.5);
        otl[1].x = cx - (int)(7.8 * k + 0.5); otl[1].y = cy - (int)(44.4 * k + 0.5);
        otl[2].x = cx; otl[2].y = cy - (int)(48.8 * k + 0.5);
        otr[0].x = otl[0].x; otr[0].y = otl[0].y;
        otr[1].x = otl[2].x; otr[1].y = otl[2].y;
        otr[2].x = cx + (int)(7.8 * k + 0.5); otr[2].y = otl[1].y;
        if (dc == s_dcBack && s_backBits) {
            AA_DrawLineAlpha(cx, cy - (int)(50.0 * k + 0.5), cx, cy - (int)(32.0 * k + 0.5), tw + 2, RGB(0, 0, 0), fix ? 125 : 70);
            AA_DrawLineAlpha(cx, cy - (int)(50.0 * k + 0.5), cx, cy - (int)(32.0 * k + 0.5), tw, arrowCol, fix ? 205 : 150);
        } else {
            DrawLineW(dc, cx, cy - (int)(50.0 * k + 0.5), cx, cy - (int)(32.0 * k + 0.5), tw, arrowCol);
        }
        FillPoly(dc, otl, 3, RGB(20, 16, 20));
        FillPoly(dc, otr, 3, RGB(20, 16, 20));
        tl[0].x = cx; tl[0].y = cy - (int)(62.0 * k + 0.5);
        tl[1].x = cx - (int)(6.5 * k + 0.5); tl[1].y = cy - (int)(45.0 * k + 0.5);
        tl[2].x = cx; tl[2].y = cy - (int)(50.0 * k + 0.5);
        tr[0].x = cx; tr[0].y = tl[0].y;
        tr[1].x = cx; tr[1].y = tl[2].y;
        tr[2].x = cx + (int)(6.5 * k + 0.5); tr[2].y = tl[1].y;
        FillPoly(dc, tl, 3, arrowCol);
        FillPoly(dc, tr, 3, arrowCol);
        if (dc == s_dcBack && s_backBits)
            AA_DrawLineAlpha(cx, cy - (int)(58.0 * k + 0.5), cx, cy - (int)(50.0 * k + 0.5), 1, RGB(255, 255, 255), fix ? 175 : 95);
    }
    /* 中心 16 方位字 + 精确航向角度（幽灵前导零同速度 HUD；无定位显示 -- / ---°） */
    {
        COLORREF dirCol = (s_skin >= 9) ? BlendColor(s_cAccent, RGB(0, 0, 0), 158) : s_cAccent;
        COLORREF dimCol = BlendColor(s_cEn, s_cStar, 97);   /* 38% cEn + 62% cStar，同 Android/preview 幽灵位 */
        wchar_t db[6];
        int degVal = 0, di;
        db[0] = L'0'; db[1] = L'0'; db[2] = L'0'; db[3] = (wchar_t)0x00B0; db[4] = 0;
        if (fix) {
            degVal = ((int)(crs + 0.5)) % 360;
            db[0] = (wchar_t)(L'0' + degVal / 100);
            db[1] = (wchar_t)(L'0' + (degVal / 10) % 10);
            db[2] = (wchar_t)(L'0' + degVal % 10);
            DrawCentered(dc, s_fTop, DIR16[s_compDir & 15], cx, cy - 8, dirCol);
        } else {
            db[0] = L'-'; db[1] = L'-'; db[2] = L'-';
            DrawCentered(dc, s_fTop, L"--", cx, cy - 8, s_cEn);
        }
        if (dc == s_dcBack && s_backBits) {
            int idD = FontId(s_fLetterEN);
            if (idD >= 0) {
                int x8 = cx * 256 - AA_Width8(idD, db) / 2;
                int base = AA_CenterBase(idD, db, cy + 16);
                for (di = 0; di < 4; di++) {
                    wchar_t one[2];
                    COLORREF col = (!fix || (di == 0 && degVal < 100)) ? dimCol : s_cEn;
                    one[0] = db[di]; one[1] = 0;
                    AA_DrawBase(idD, one, x8, base, col);
                    x8 += AA_Width8(idD, one);
                }
            }
        } else {
            DrawCentered(dc, s_fLetterEN, db, cx, cy + 16, fix ? s_cEn : dimCol);
        }
    }
}

/* 地球几何：与 legacy 皮肤烘焙位置一致（earthX=20, earthY=130, earthSize=218，可见球体半径 218*414/1024） */
#define EARTH_CX 129
#define EARTH_CY 239
#define EARTH_R 88

/* 经纬度正射投影到地球位图（中心 25°N / 100°E，与 Android / 离线预览同参数）；背面返回 0 */
static int EarthProjectPoint(double lat, double lon, int *ox, int *oy)
{
    const double D2R = 0.0174532925199433;
    double la0 = 25.0 * D2R, lo0 = 100.0 * D2R;
    double la = lat * D2R, lo = lon * D2R, dl = lo - lo0;
    double cosc = sin(la0) * sin(la) + cos(la0) * cos(la) * cos(dl);
    if (cosc < 0.05) return 0;
    *ox = EARTH_CX + (int)(EARTH_R * cos(la) * sin(dl) + (dl >= 0 ? 0.5 : -0.5));
    *oy = EARTH_CY - (int)(EARTH_R * (cos(la0) * sin(la) - sin(la0) * cos(la) * cos(dl)) + 0.5);
    return 1;
}

/* 地球状态层：边缘光已烘焙在皮肤；无定位时压暗约 15%，定位后绘制当前位置标记（WinCE 保持静态） */
static void DrawEarthStateLayer(const GpsState *g, COLORREF accent)
{
    if (!s_backBits || !g) return;
    if (!g->fix) {
        AA_FillRoundRect(EARTH_CX, EARTH_CY, EARTH_R, EARTH_R, EARTH_R, RGB(0, 0, 0), 38);
        return;
    }
    if (g->lat >= -90.0 && g->lat <= 90.0 && g->lon >= -180.0 && g->lon <= 180.0) {
        int mx = 0, my = 0;
        if (EarthProjectPoint(g->lat, g->lon, &mx, &my)) {
            double mr = 3.8;
            AA_FillRoundRect(mx, my, mr * 2.3, mr * 2.3, mr * 2.3, accent, 64);
            AA_FillRoundRect(mx, my, mr * 1.5, mr * 1.5, mr * 1.5, RGB(0, 0, 0), 145);
            AA_FillRoundRect(mx, my, mr * 1.15, mr * 1.15, mr * 1.15, RGB(255, 255, 255), 245);
            AA_FillRoundRect(mx, my, mr * 0.62, mr * 0.62, mr * 0.62, accent, 255);
        }
    }
}

static void ComposeMain(void)
{
    GpsState g;
    TripStats st;
    SYSTEMTIME now;
    COLORREF accent, labcol, datacol, datadim, statcol;
    wchar_t buf[96];
    int speed, v;

    Gps_Snapshot(&g, &st);
    Gps_DisplayTime(&now);
    accent = SKIN_ACCENT[(s_skin >= 1 && s_skin <= NSKINS) ? s_skin - 1 : 0];
    labcol = SKIN_LABEL_COL[(s_skin >= 1 && s_skin <= NSKINS) ? s_skin - 1 : 0];
    {
        int sk = (s_skin >= 1 && s_skin <= NSKINS) ? s_skin - 1 : 0;
        s_cAccent = accent; s_cTopBar = SKIN_TOPBAR_COL[sk]; s_cText = SKIN_TEXT_COL[sk]; s_cEn = SKIN_EN_COL[sk]; s_cCn = SKIN_CN_COL[sk];
        s_cYel = SKIN_YEL_COL[sk]; s_cStar = SKIN_STAR_COL[sk]; s_cRing = SKIN_RING_COL[sk];
        s_cRingIn = SKIN_RINGIN_COL[sk]; s_cTick = SKIN_TICK_COL[sk];
        datacol = SKIN_SPEED_COL[sk]; datadim = SKIN_SPEED_DIM[sk]; statcol = SKIN_STAT_COL[sk];
    }

    /* 背景 */
    BitBlt(s_dcBack, 0, 0, APP_W, APP_H, s_dcBg, 0, 0, SRCCOPY);

    /* 地球状态层：定位标记 / 无定位压暗（皮肤底图只烘焙统一质感与边缘光，保持静态） */
    DrawEarthStateLayer(&g, accent);

    /* 顶部日期栏 */
    DrawTopBar(s_dcBack, &now);

    /* 左栏两行（分隔线已烘焙在皮肤底图内，与 Android legacy 画布一致）：标签左对齐，海拔 m 右缘与“已定位”的“位”对齐 */
    int satLabelX8 = 0, satRightX8 = 0;
    {
        int ski = (s_skin >= 1 && s_skin <= NSKINS) ? s_skin - 1 : 0;
        COLORREF stcol = SKIN_LABEL_COL[ski];
        int idU = (s_aaReady && s_backBits) ? FontId(s_fUnit) : -1;
        int idN = (s_aaReady && s_backBits) ? FontId(s_fAlt) : -1;
        int idSt = (s_aaReady && s_backBits) ? FontId(s_fStatus) : -1;
        int wLab8 = RowFontW8(s_dcBack, s_fUnit, L"卫星信号");
        int portErr = (!g.port_ok && !g_cfg.sim);
        int noData = (!portErr && !g_cfg.sim && !g.data_ok);
        int connErr = portErr || noData;
        int nsat = g.fix ? (g.sats_used > 0 ? g.sats_used : g.sats_view)
                         : (g.sats_view > 0 ? g.sats_view : g.sats_used);
        const wchar_t *st = g.fix ? L"已定位" : L"搜索中";
        wchar_t nb[8];
        int hasNum = 0, ghost = 0;
        int wSt8, total8, start8, iconCx, labelX8, stX8;
        if (!connErr && nsat > 0) {
            if (nsat > 99) nsat = 99;
            wsprintfW(nb, L"%d", nsat);   /* 自然数字，无前导幽灵零 */
            hasNum = 1; ghost = 0;
        }
        if (portErr) wSt8 = RowFontW8(s_dcBack, s_fStatus, L"端口错误");
        else if (noData) wSt8 = RowFontW8(s_dcBack, s_fUnit, L"无数据");
        else if (hasNum) wSt8 = RowFontW8(s_dcBack, s_fAlt, nb) + 9 * 256 + RowFontW8(s_dcBack, s_fUnit, st);
        else wSt8 = RowFontW8(s_dcBack, s_fUnit, st);
        total8 = 28 * 256 + 6 * 256 + wLab8 + 10 * 256 + wSt8;
        start8 = (128 * 256 + 128) - total8 / 2;
        iconCx = (start8 + 14 * 256 + 128) >> 8;
        DrawRowSatIcon(iconCx, 86, accent);
        labelX8 = start8 + 34 * 256;
        satLabelX8 = labelX8;
        if (idU >= 0) AA_DrawBase(idU, L"卫星信号", labelX8, AA_CenterBase(idU, L"卫星信号", 86), labcol);
        else DrawTextLeft(s_dcBack, s_fUnit, L"卫星信号", (labelX8 + 128) >> 8, 86, labcol);
        stX8 = labelX8 + wLab8 + 10 * 256;
        satRightX8 = stX8 + wSt8;
        if (portErr) {
            COLORREF oc = RGB(255, 130, 96);
            if (idSt >= 0) { AA_DrawBase(idSt, L"端口错误", stX8, AA_CenterBase(idSt, L"端口错误", 86), oc); satRightX8 = stX8 + AA_Width8(idSt, L"端口错误"); }
            else DrawTextLeft(s_dcBack, s_fStatus, L"端口错误", (stX8 + 128) >> 8, 86, oc);
        } else if (noData) {
            COLORREF oc = RGB(255, 130, 96);
            if (idU >= 0) { AA_DrawBase(idU, L"无数据", stX8, AA_CenterBase(idU, L"无数据", 86), oc); satRightX8 = stX8 + AA_Width8(idU, L"无数据"); }
            else DrawTextLeft(s_dcBack, s_fUnit, L"无数据", (stX8 + 128) >> 8, 86, oc);
        } else if (hasNum) {
            int wN8 = RowFontW8(s_dcBack, s_fAlt, nb), gap8 = 9 * 256;
            if (idN >= 0 && idU >= 0) {
                int base = AA_CenterBase(idU, st, 86), k, x = stX8, nl = w_len(nb);
                for (k = 0; k < nl; k++) {
                    wchar_t one[2];
                    one[0] = nb[k]; one[1] = 0;
                    AA_DrawBase(idN, one, x, base, datacol);
                    x += AA_Width8(idN, one);
                }
                AA_DrawBase(idU, st, stX8 + wN8 + gap8, base, stcol);
                satRightX8 = stX8 + wN8 + gap8 + AA_Width8(idU, st);
            } else {
                SIZE szN, szU; HFONT of; int tx, slen = w_len(st), nl = w_len(nb);
                of = (HFONT)SelectObject(s_dcBack, s_fAlt);
                GetTextExtentExPointW(s_dcBack, nb, nl, 0, NULL, NULL, &szN);
                SelectObject(s_dcBack, s_fUnit);
                GetTextExtentExPointW(s_dcBack, st, slen, 0, NULL, NULL, &szU);
                tx = (stX8 + 128) >> 8;
                SelectObject(s_dcBack, s_fAlt);
                SetBkMode(s_dcBack, TRANSPARENT);
                SetTextColor(s_dcBack, datacol);
                ExtTextOutW(s_dcBack, tx, 86 - szN.cy / 2, 0, NULL, nb, nl, NULL);
                SetTextAlign(s_dcBack, TA_LEFT | TA_BASELINE);
                SelectObject(s_dcBack, s_fUnit);
                SetTextColor(s_dcBack, stcol);
                ExtTextOutW(s_dcBack, tx + szN.cx + 9, 93, 0, NULL, st, slen, NULL);
                SetTextAlign(s_dcBack, TA_LEFT | TA_TOP);
                SelectObject(s_dcBack, of);
            }
        } else {
            if (idU >= 0) { AA_DrawBase(idU, st, stX8, AA_CenterBase(idU, st, 86), stcol); satRightX8 = stX8 + AA_Width8(idU, st); }
            else DrawTextLeft(s_dcBack, s_fUnit, st, (stX8 + 128) >> 8, 86, stcol);
        }
    }

    /* 速度大字：超过限速时变红（超速提示音在 Tick 中每 3 秒一次） */
    speed = g.fix ? (int)(g.speed_disp + 0.5) : 0;
    {
        COLORREF spCol = datacol, spDim = datadim;
        if (g_cfg.speed_limit_kmh > 0 && g.fix && g.over_speed) {
            spCol = RGB(255, 74, 74);
            spDim = RGB(60, 22, 24);
        }
        DrawSpeedDigits(s_dcBack, speed, spCol, spDim);
    }

    /* 统计数值（全平台统一）：自然数字无前导幽灵零，数值右对齐（x=466），单位列（x=480 起）已烘焙在皮肤底图内 */
    {
        wchar_t sv[16];
        const int statValRight = 466;

        v = (int)(st.max_speed + 0.5); if (v < 0) v = 0; if (v > 999) v = 999;
        if (g.fix || st.max_speed > 0.5) wsprintfW(sv, L"%d", v); else w_copy(sv, 16, L"--");
        DrawStatTextRight(s_dcBack, sv, statValRight, 287, statcol);

        if (st.moving_s >= 3.0 && st.trip_m > 5.0) {
            double avg = (st.trip_m / 1000.0) / (st.moving_s / 3600.0);
            v = (int)(avg + 0.5); if (v < 0) v = 0; if (v > 999) v = 999;
            wsprintfW(sv, L"%d", v);
        } else w_copy(sv, 16, L"--");
        DrawStatTextRight(s_dcBack, sv, statValRight, 321, statcol);

        v = (int)(st.trip_m / 1000.0); if (v < 0) v = 0; if (v > 9999) v = 9999;
        wsprintfW(sv, L"%d", v);
        DrawStatTextRight(s_dcBack, sv, statValRight, 355, statcol);

        {
            unsigned int sec = (unsigned int)st.moving_s;
            int hh = (int)(sec / 3600), mm = (int)((sec % 3600) / 60);
            if (hh < 0) hh = 0;
            if (mm < 0) mm = 0;
            if (hh > 99) hh = 99;
            if (mm > 99) mm = 99;
            wsprintfW(sv, L"%02d:%02d", hh, mm);
            DrawStatTextRight(s_dcBack, sv, statValRight, 389, statcol);
        }
    }

    /* 海拔：标签与“卫星信号”左对齐，单位 m 右缘与“已定位”的“位”对齐 */
    {
        wchar_t snum[24], sunit[8];
        unsigned char adim[24];
        int ski2 = (s_skin >= 1 && s_skin <= NSKINS) ? s_skin - 1 : 0;
        COLORREF ucol = SKIN_LABEL_COL[ski2];
        int idA = (s_aaReady && s_backBits) ? FontId(s_fAlt) : -1;
        int idU = (s_aaReady && s_backBits) ? FontId(s_fUnit) : -1;
        int n1, n2, k;
        int wLab8, iconCx, labelX8, valX8;
        int wNum8, wUnit8, gap8;
        memset(adim, 0, sizeof(adim));
        if (g.fix) {
            int a = (int)(g.alt_m + (g.alt_m >= 0 ? 0.5 : -0.5));
            wsprintfW(snum, L"%d", a);   /* 自然数字，无前导幽灵零 */
        } else {
            w_copy(snum, 24, L"--");
        }
        w_copy(sunit, 8, L"m");
        n1 = w_len(snum); n2 = w_len(sunit);
        wLab8 = RowFontW8(s_dcBack, s_fUnit, L"海拔高度");
        wNum8 = RowFontW8(s_dcBack, s_fAlt, snum);
        wUnit8 = RowFontW8(s_dcBack, s_fUnit, sunit);
        gap8 = 9 * 256;
        if (satLabelX8 != 0) {
            labelX8 = satLabelX8;   /* 与“卫星信号”左缘对齐 */
        } else {
            int total8 = 24 * 256 + 6 * 256 + wLab8 + 10 * 256 + wNum8 + gap8 + wUnit8;
            int start8 = (128 * 256 + 128) - total8 / 2;
            labelX8 = start8 + 30 * 256;
        }
        iconCx = (labelX8 - 19 * 256 + 128) >> 8;
        DrawRowMountainIcon(iconCx, 392, accent);
        if (idU >= 0) AA_DrawBase(idU, L"海拔高度", labelX8, AA_CenterBase(idU, L"海拔高度", 392), ucol);
        else DrawTextLeft(s_dcBack, s_fUnit, L"海拔高度", (labelX8 + 128) >> 8, 392, ucol);
        valX8 = labelX8 + wLab8 + 10 * 256;
        if (idA >= 0 && idU >= 0) {
            int wN8 = AA_Width8(idA, snum);
            int wU8 = AA_Width8(idU, sunit);
            int base = AA_CenterBase(idA, snum, 392);
            int mX8 = (satRightX8 != 0) ? (satRightX8 - wU8) : (valX8 + wN8 + gap8);
            int valueStart8 = mX8 - gap8 - wN8;
            int x;
            if (valueStart8 < valX8) {
                int minGap8 = 7 * 256;
                valueStart8 = valX8;
                if (mX8 < valueStart8 + wN8 + minGap8) mX8 = valueStart8 + wN8 + minGap8;
            }
            x = valueStart8;
            for (k = 0; k < n1; k++) {
                wchar_t one[2];
                one[0] = snum[k]; one[1] = 0;
                AA_DrawBase(idA, one, x, base, datacol);
                x += AA_Width8(idA, one);
            }
            /* 单位 m 与“已定位”同用 s_fUnit 字体；右缘对齐“位”的右缘；数值在 m 左侧固定间距右对齐 */
            AA_DrawBase(idU, sunit, mX8, base, ucol);
        } else {
            SIZE szNum, szUnit;
            int y0, yU, xVal, xU;
            HFONT of;
            of = (HFONT)SelectObject(s_dcBack, s_fAlt);
            SetBkMode(s_dcBack, TRANSPARENT);
            GetTextExtentExPointW(s_dcBack, snum, n1, 0, NULL, NULL, &szNum);
            SelectObject(s_dcBack, s_fUnit);
            GetTextExtentExPointW(s_dcBack, sunit, n2, 0, NULL, NULL, &szUnit);
            y0 = 392 - szNum.cy / 2;
            yU = 392 - szUnit.cy / 2;
            {
                int minX = (valX8 + 128) >> 8;
                int gapPx = gap8 / 256, minGapPx = 7;
                xU = (satRightX8 != 0) ? (((satRightX8 + 128) >> 8) - szUnit.cx) : (minX + szNum.cx + gapPx);
                xVal = xU - gapPx - szNum.cx;
                if (xVal < minX) {
                    xVal = minX;
                    if (xU < xVal + szNum.cx + minGapPx) xU = xVal + szNum.cx + minGapPx;
                }
            }
            SelectObject(s_dcBack, s_fAlt);
            SetTextColor(s_dcBack, datacol);
            ExtTextOutW(s_dcBack, xVal, y0, 0, NULL, snum, n1, NULL);
            SelectObject(s_dcBack, s_fUnit);
            SetTextColor(s_dcBack, ucol);
            ExtTextOutW(s_dcBack, xU, yU, 0, NULL, sunit, n2, NULL);
            SelectObject(s_dcBack, of);
        }
    }

    /* 时钟 + 十二时辰（去掉原右侧时钟图标，时间与时辰成组居中） */
    wsprintfW(buf, L"%02d:%02d:%02d", now.wHour, now.wMinute, now.wSecond);
    {
        const wchar_t *shichen = ShichenName(now.wHour);
        int gap = 10;
        int idC = s_aaReady ? FontId(s_fClock) : -1;
        int idS = s_aaReady ? FontId(s_fSkin) : -1;
        if (idC >= 0 && idS >= 0 && s_backBits) {
            int wC8 = AA_Width8(idC, buf), wS8 = AA_Width8(idS, shichen);
            int gap8 = gap * 256;
            int x8 = 680 * 256 - (wC8 + gap8 + wS8) / 2;
            int baseC = AA_CenterBase(idC, buf, 86);
            int baseS = AA_CenterBase(idS, shichen, 86);
            /* 右上时间 HH:MM:SS 幽灵位：仅首位（小时十位）为 0 时调暗，其余 5 位数字与冒号保持亮色 */
            unsigned char d[8];
            int k, x;
            d[0] = (buf[0] == L'0'); d[1] = 0; d[2] = 0;
            d[3] = 0; d[4] = 0; d[5] = 0;
            d[6] = 0; d[7] = 0;
            x = x8;
            for (k = 0; k < 8; k++) {
                wchar_t one[2];
                one[0] = buf[k]; one[1] = 0;
                AA_DrawBase(idC, one, x, baseC, d[k] ? datadim : datacol);
                x += AA_Width8(idC, one);
            }
            AA_DrawBase(idS, shichen, x8 + wC8 + gap8, baseS, labcol);
        } else {
            SIZE szC, szS;
            HFONT of;
            int total, tx;
            of = (HFONT)SelectObject(s_dcBack, s_fClock);
            GetTextExtentExPointW(s_dcBack, buf, w_len(buf), 0, NULL, NULL, &szC);
            SelectObject(s_dcBack, s_fSkin);
            GetTextExtentExPointW(s_dcBack, shichen, w_len(shichen), 0, NULL, NULL, &szS);
            total = szC.cx + gap + szS.cx;
            tx = 680 - total / 2;
            SelectObject(s_dcBack, s_fClock);
            SetBkMode(s_dcBack, TRANSPARENT);
            SetTextColor(s_dcBack, datacol);
            ExtTextOutW(s_dcBack, tx, 86 - szC.cy / 2, 0, NULL, buf, w_len(buf), NULL);
            SelectObject(s_dcBack, s_fSkin);
            SetTextColor(s_dcBack, labcol);
            ExtTextOutW(s_dcBack, tx + szC.cx + gap, 86 - szS.cy / 2, 0, NULL, shichen, w_len(shichen), NULL);
            SelectObject(s_dcBack, of);
        }
    }

    /* 罗盘 */
    DrawCompass(s_dcBack, g.fix);

    /* 皮肤名（换肤按钮）：主题色胶囊玻璃底框（圆角 = 高度的一半），点击即可循环切换 8 套皮肤 */
    {
        const wchar_t *nm = SKIN_NAMES[(s_skin >= 1 && s_skin <= NSKINS) ? s_skin - 1 : 0];
        int scx = 680, scy = 392;
        if (!DrawMainGlassEffect(scx, scy, 72, 15, 15, accent)) {
            AA_StrokeRoundRect(scx, scy, 72, 15, 15, 4.5, accent, 26);     /* 外圈柔光（胶囊：圆角 = 高度的一半） */
            AA_FillRoundRect(scx, scy, 72, 15, 15, accent, 34);            /* 半透明主题填充 */
            AA_StrokeRoundRect(scx, scy, 72, 15, 15, 1.2, accent, 205);    /* 主边框 */
            AA_StrokeRoundRect(scx, scy, 68.5, 11.5, 11.5, 0.8, accent, 62); /* 内描边（保持胶囊） */
            AA_DrawLineAlpha(scx - 50, scy - 13, scx + 50, scy - 13, 1, accent, 92); /* 顶部高光 */
        }
        AA_DrawLine(scx - 54, scy - 4, scx - 58, scy, 1, accent);      /* 左箭头 */
        AA_DrawLine(scx - 58, scy, scx - 54, scy + 4, 1, accent);
        AA_DrawLine(scx + 54, scy - 4, scx + 58, scy, 1, accent);      /* 右箭头 */
        AA_DrawLine(scx + 58, scy, scx + 54, scy + 4, 1, accent);
        DrawCentered(s_dcBack, s_fSkin, nm, scx, scy, accent);
    }

    /* 底部经纬度：纬度 / 经度分段居中，中间低亮细竖线分隔（与 Android 一致） */
    {
        wchar_t slat[48], slon[48];
        int wLat8, wLon8, gap8 = 28 * 256, x0_8;
        if (g.fix) {
            double lat = g.lat, lon = g.lon;
            int latU = (int)(fabs(lat) * 1000000.0 + 0.5);
            int lonU = (int)(fabs(lon) * 1000000.0 + 0.5);
            wsprintfW(slat, L"%s %d.%06d°", lat < 0 ? L"南纬" : L"北纬", latU / 1000000, latU % 1000000);
            wsprintfW(slon, L"%s %d.%06d°", lon < 0 ? L"西经" : L"东经", lonU / 1000000, lonU % 1000000);
        } else {
            w_copy(slat, 48, L"北纬 --°");
            w_copy(slon, 48, L"东经 --°");
        }
        {
            /* 经纬度统一轻量常规字重（21px，不再用顶栏粗体 24px），顶栏色 86% 不透明度弱化显示 */
            HFONT cf = s_fSkin;
            COLORREF ccoord = BlendColor(s_cTopBar, (s_skin >= 9) ? RGB(240, 248, 255) : RGB(7, 18, 34), 220);
            wLat8 = RowFontW8(s_dcBack, cf, slat);
            wLon8 = RowFontW8(s_dcBack, cf, slon);
            x0_8 = 400 * 256 - (wLat8 + gap8 + wLon8) / 2;
            DrawCentered(s_dcBack, cf, slat, (x0_8 + wLat8 / 2 + 128) >> 8, 449, ccoord);
            DrawCentered(s_dcBack, cf, slon, (x0_8 + wLat8 + gap8 + wLon8 / 2 + 128) >> 8, 449, ccoord);
        }
        if (s_backBits) AA_DrawLineAlpha(400, 445, 400, 454, 1, accent, 95);
        else DrawVLine(s_dcBack, 400, 445, 454, 1, accent);
    }

    /* 顶栏圆角胶囊功能入口：左设置(36,28) / 右退出(764,28)，44×36、图标 1.45×；点击热区 (12..64 / 736..788, 8..48) */
    DrawTopBadge(36, 28, 1, 44, 36, 7.0, 1.45, accent);
    DrawTopBadge(764, 28, 0, 44, 36, 7.0, 1.45, accent);
}

static void UpdateDisplayMetrics(HWND hwnd)
{
    RECT rc;
    double sx, sy;
    if (!hwnd || !GetClientRect(hwnd, &rc) || rc.right <= 0 || rc.bottom <= 0) {
        s_winW = APP_W; s_winH = APP_H;
    } else {
        s_winW = rc.right - rc.left;
        s_winH = rc.bottom - rc.top;
    }
    sx = (double)s_winW / (double)APP_W;
    sy = (double)s_winH / (double)APP_H;
    s_dispScale = sx < sy ? sx : sy;
    if (s_dispScale <= 0.0) s_dispScale = 1.0;
    /* 屏幕安全边距：适配大 R 角/过扫描工控屏，将整帧等比缩小并居中留边 */
    if (g_cfg.screen_margin > 0) {
        int m = (int)((double)g_cfg.screen_margin * s_dispScale + 0.5);
        double aw = (double)(s_winW - 2 * m) / (double)APP_W;
        double ah = (double)(s_winH - 2 * m) / (double)APP_H;
        double ms = aw < ah ? aw : ah;
        if (ms > 0.0) s_dispScale = ms;
    }
    s_dstW = (int)((double)APP_W * s_dispScale + 0.5);
    s_dstH = (int)((double)APP_H * s_dispScale + 0.5);
    if (s_dstW < 1) s_dstW = 1;
    if (s_dstH < 1) s_dstH = 1;
    s_offX = (s_winW - s_dstW) / 2;
    s_offY = (s_winH - s_dstH) / 2;
}

static void PaintFullDc(HDC dc)
{
    RECT rc;
    HBRUSH br;
    UpdateDisplayMetrics(s_hwnd);
    rc.left = 0; rc.top = 0; rc.right = s_winW; rc.bottom = s_winH;
    br = CreateSolidBrush(RGB(0, 0, 0));
    FillRect(dc, &rc, br);
    DeleteObject(br);
    if (!s_backValid || !s_dcBack) return;
    StretchBlt(dc, s_offX, s_offY, s_dstW, s_dstH, s_dcBack, 0, 0, APP_W, APP_H, SRCCOPY);
}

static void Present(HWND hwnd)
{
    HDC dc = GetDC(hwnd);
    if (dc) {
        PaintFullDc(dc);
        ReleaseDC(hwnd, dc);
    }
}

static void PresentRect(HWND hwnd, int l, int t, int w, int h)
{
    HDC dc;
    if (s_dispScale < 0.999 || s_dispScale > 1.001) {
        Present(hwnd);   /* 高分屏缩放时整帧输出，避免局部缩放接缝 */
        return;
    }
    dc = GetDC(hwnd);
    if (dc) {
        BitBlt(dc, l, t, w, h, s_dcBack, l, t, SRCCOPY);
        ReleaseDC(hwnd, dc);
    }
}

/* 局部重绘：给 GDI 加裁剪区，AA 文字也按裁剪框限制像素混合，只重算并传输变化区域 */
static void ComposeMainRect(int l, int t, int r, int b)
{
    int saved;
    if (l < 0) l = 0;
    if (t < 0) t = 0;
    if (r > APP_W) r = APP_W;
    if (b > APP_H) b = APP_H;
    if (l >= r || t >= b) return;
    s_clipL = l; s_clipT = t; s_clipR = r; s_clipB = b;
    saved = SaveDC(s_dcBack);
    IntersectClipRect(s_dcBack, l, t, r, b);
    ComposeMain();
    RestoreDC(s_dcBack, saved);
    s_clipL = 0; s_clipT = 0; s_clipR = APP_W; s_clipB = APP_H;
}

/* 主界面动态字段缓存：只重绘真正发生变化的区域（区域覆盖对应文字/图形及幽灵位） */
typedef struct {
    int valid;
    int ty, tm, td;
    int port_ok, fix, sat_show;
    int speed;
    int over;
    int max_sp, avg_sp, trip_km, move_hm;
    int alt_key;
    int course_key;
    int lat_u, lon_u;
    int clock_key;
} MainDynCache;
static MainDynCache s_mdc;

static int McSpeed(const GpsState *g)
{
    int s;
    if (!g->fix) return 0;
    s = (int)(g->speed_disp + 0.5);
    if (s < 0) s = 0;
    if (s > 999) s = 999;
    return s;
}
static int McAvg(const TripStats *st)
{
    if (st->moving_s >= 3.0 && st->trip_m > 5.0) {
        double avg = (st->trip_m / 1000.0) / (st->moving_s / 3600.0);
        int v = (int)(avg + 0.5);
        if (v < 0) v = 0;
        if (v > 999) v = 999;
        return v;
    }
    return 0;
}
static int McAlt(const GpsState *g)
{
    if (!g->fix) return -1000000;
    return (int)(g->alt_m + (g->alt_m >= 0 ? 0.5 : -0.5));
}
/* 罗盘航向防抖：低速（<3km/h）保持上一有效航向；行驶中低通滤波，16 方位切换加 ±3° 滞回 */
static void UpdateCompassFilter(const GpsState *g)
{
    double raw, delta, center, diff;
    if (!g->fix) { s_compInit = 0; return; }
    raw = g->course;
    while (raw < 0.0) raw += 360.0;
    while (raw >= 360.0) raw -= 360.0;
    if (!s_compInit) {
        s_compCrs = raw;
        s_compDir = ((int)((raw + 11.25) / 22.5)) & 15;
        s_compInit = 1;
        return;
    }
    if (g->speed_disp < 3.0) return;   /* 静止/极低速：保持上次航向，避免原地乱转与中心字抖动 */
    delta = raw - s_compCrs;
    while (delta > 180.0) delta -= 360.0;
    while (delta < -180.0) delta += 360.0;
    s_compCrs += delta * 0.28;
    while (s_compCrs < 0.0) s_compCrs += 360.0;
    while (s_compCrs >= 360.0) s_compCrs -= 360.0;
    center = s_compDir * 22.5;
    diff = s_compCrs - center;
    while (diff > 180.0) diff -= 360.0;
    while (diff < -180.0) diff += 360.0;
    if (diff > 14.25) s_compDir = (s_compDir + 1) & 15;
    else if (diff < -14.25) s_compDir = (s_compDir + 15) & 15;
}
static int McCourse(const GpsState *g)
{
    int k;
    if (!g->fix) return 0;
    k = ((int)(s_compCrs * 20.0 + 0.5) % 7200) * 16 + (s_compDir & 15);
    return k + 1;   /* 0 保留给未定位 */
}

static int CollectDirtyRects(const GpsState *g, const TripStats *st, const SYSTEMTIME *now,
                             int rects[][4], int max)
{
    MainDynCache c;
    int n = 0, satShow;
    unsigned int sec;
    int hh, mm;
    memset(&c, 0, sizeof(c));
    c.ty = now->wYear; c.tm = now->wMonth; c.td = now->wDay;
    c.port_ok = g->port_ok;
    c.fix = g->fix;
    {
        int portErr = (!g->port_ok && !g_cfg.sim);
        int noData = (!portErr && !g_cfg.sim && !g->data_ok);
        satShow = g->fix ? (g->sats_used > 0 ? g->sats_used : g->sats_view)
                         : (g->sats_view > 0 ? g->sats_view : g->sats_used);
        if (satShow > 99) satShow = 99;
        if (portErr || noData) satShow = 0;
        c.sat_show = (portErr ? 1000 : (noData ? 1500 : (g->fix ? 500 : 0))) + satShow;
    }
    c.speed = McSpeed(g);
    c.over = g->over_speed ? 1 : 0;
    c.max_sp = (int)(st->max_speed + 0.5); if (c.max_sp < 0) c.max_sp = 0; if (c.max_sp > 999) c.max_sp = 999;
    c.avg_sp = McAvg(st);
    c.trip_km = (int)(st->trip_m / 1000.0); if (c.trip_km < 0) c.trip_km = 0; if (c.trip_km > 9999) c.trip_km = 9999;
    sec = (unsigned int)st->moving_s;
    hh = (int)(sec / 3600); if (hh > 99) hh = 99;
    mm = (int)((sec % 3600) / 60);
    c.move_hm = hh * 100 + mm;
    c.alt_key = McAlt(g);
    c.course_key = McCourse(g);
    if (g->fix) {
        c.lat_u = (int)(fabs(g->lat) * 1000000.0 + 0.5);
        c.lon_u = (int)(fabs(g->lon) * 1000000.0 + 0.5);
        if (g->lat < 0) c.lat_u = -c.lat_u;
        if (g->lon < 0) c.lon_u = -c.lon_u;
    } else {
        c.lat_u = -2000000000;
        c.lon_u = -2000000000;
    }
    c.clock_key = now->wHour * 3600 + now->wMinute * 60 + now->wSecond;

    if (!s_mdc.valid) { s_mdc = c; s_mdc.valid = 1; return 0; }

#define ADD_RECT(L, T, R, B) do { if (n < max) { rects[n][0] = (L); rects[n][1] = (T); rects[n][2] = (R); rects[n][3] = (B); n++; } } while (0)
    if (c.ty != s_mdc.ty || c.tm != s_mdc.tm || c.td != s_mdc.td)
        ADD_RECT(0, 0, APP_W, 60);
    if (c.port_ok != s_mdc.port_ok || c.fix != s_mdc.fix || c.sat_show != s_mdc.sat_show)
        ADD_RECT(12, 64, 400, 112);
    if (c.speed != s_mdc.speed || c.over != s_mdc.over)
        ADD_RECT(268, 112, 540, 230);
    if (c.max_sp != s_mdc.max_sp || c.avg_sp != s_mdc.avg_sp ||
        c.trip_km != s_mdc.trip_km || c.move_hm != s_mdc.move_hm)
        ADD_RECT(256, 268, 552, 418);
    if (c.alt_key != s_mdc.alt_key)
        ADD_RECT(10, 360, 260, 420);
    if (c.clock_key != s_mdc.clock_key)
        ADD_RECT(550, 56, 800, 122);
    if (c.course_key != s_mdc.course_key || c.fix != s_mdc.fix)
        ADD_RECT(548, 122, 800, 416);
    if (c.lat_u != s_mdc.lat_u || c.lon_u != s_mdc.lon_u || c.fix != s_mdc.fix)
        ADD_RECT(120, 428, 680, 478);
#undef ADD_RECT
    s_mdc = c;
    return n;
}

static void SyncDynCache(void)
{
    GpsState g;
    TripStats st;
    SYSTEMTIME now;
    int dummy[1][4];
    Gps_Snapshot(&g, &st);
    Gps_DisplayTime(&now);
    s_mdc.valid = 0;
    CollectDirtyRects(&g, &st, &now, dummy, 1);
}

static void ComposeSplash(void)
{
    RECT r;
    HBRUSH br;
    r.left = 0; r.top = 0; r.right = APP_W; r.bottom = APP_H;
    br = CreateSolidBrush(RGB(0, 0, 0));
    FillRect(s_dcBack, &r, br);
    DeleteObject(br);
    if (s_bmBoot) {
        HBITMAP old = (HBITMAP)SelectObject(s_dcSrc, s_bmBoot);
        BitBlt(s_dcBack, 0, 0, APP_W, APP_H, s_dcSrc, 0, 0, SRCCOPY);
        SelectObject(s_dcSrc, old);
    }
    s_backValid = 1;
}

static void NextSkin(void)
{
    int next = SkinNext(s_skin), tries;
    for (tries = 0; tries < NSKIN_ACTIVE; tries++) {
        if (LoadSkin(next)) { s_skin = next; break; }
        next = SkinNext(next);
    }
    g_cfg.skin = s_skin;
    App_SaveUserConfig();
    s_forceRedraw = 1;
}

/* 打开设置入口 CarEntry.exe（同目录，找不到时尝试“设置入口.exe”） */
static int LaunchCarEntry(void)
{
    WCHAR path[MAX_PATH];
    WCHAR cmd[MAX_PATH + 8];
    STARTUPINFOW si;
    PROCESS_INFORMATION pi;
    App_MakePath(path, MAX_PATH, L"CarEntry.exe");
    if (GetFileAttributesW(path) == 0xFFFFFFFF) {
        App_MakePath(path, MAX_PATH, L"设置入口.exe");
        if (GetFileAttributesW(path) == 0xFFFFFFFF) return 0;
    }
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

static int InRect(int x, int y, int l, int t, int r, int b)
{
    return x >= l && x <= r && y >= t && y <= b;
}

/* 把当前搜到的卫星写入 sats.txt（同目录），供“设置→卫星状态”页读取显示；
   内容变化立即写，未变化每 3 秒写一次心跳（T <tick>）用于判断测速是否仍在运行 */
static DWORD s_satFileTick = 0;
static char s_satFileSig[384] = "";
static void SaveSatFile(DWORD now)
{
    static DWORD s_satIoBlock = 0;
    SatItem arr[32];
    char body[384], full[448];
    int n, i, len = 0;
    /* 卫星快照最多每 2 秒写一次卡：既能让设置页读到实时搜星，也避免每秒截断写 SD 卡拖慢行车界面 */
    if (s_satIoBlock != 0 && (DWORD)(now - s_satIoBlock) < 2000) return;
    n = Gps_GetSats(arr, 32);
    for (i = 0; i < n; i++)
        len += sprintf(body + len, "%c,%u,%u\n", arr[i].sys, (unsigned)arr[i].prn, (unsigned)arr[i].snr);
    body[len] = 0;
    if (s_satFileTick != 0 && strcmp(body, s_satFileSig) == 0 && (DWORD)(now - s_satFileTick) < 3000) return;
    strcpy(s_satFileSig, body);
    s_satFileTick = now;
    {
        int hdp = (int)(g_gps.hdop * 100.0 + 0.5);
        if (hdp < 0) hdp = 0;
        if (hdp > 9999) hdp = 9999;
        len = sprintf(full, "T %lu H %d U %d\n%s", (unsigned long)now, hdp, g_gps.sats_used, body);
    }
    {
        WCHAR path[MAX_PATH];
        HANDLE h;
        App_MakePath(path, MAX_PATH, L"sats.txt");
        h = CreateFileW(path, GENERIC_WRITE, 0, NULL, CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, NULL);
        if (h != INVALID_HANDLE_VALUE) {
            DWORD wr = 0;
            WriteFile(h, full, (DWORD)len, &wr, NULL);
            CloseHandle(h);
            s_satIoBlock = now ? now : 1;
        }
    }
}

static DWORD s_lastBeepTick = 0;
static int s_alarmActive = 0;

/* 播放程序目录内的报警 WAV（异步、失败不弹系统默认音）；返回 1 成功，0 失败由调用方兜底 */
static int PlayAlarmFile(const WCHAR *name)
{
    WCHAR path[MAX_PATH];
    App_MakePath(path, MAX_PATH, name);
    if (GetFileAttributesW(path) == 0xFFFFFFFF) return 0;
    return PlaySoundW(path, NULL, SND_FILENAME | SND_ASYNC | SND_NODEFAULT) ? 1 : 0;
}

static void StopAlarmSound(void)
{
    if (s_alarmActive) {
        PlaySoundW(NULL, NULL, 0);
        s_alarmActive = 0;
    }
}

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
    GpsState cg;
    { static DWORD s_awLast = 0; if ((DWORD)(now - s_awLast) >= 10000) { s_awLast = now; KeepAwake(); } }

    if (s_paused) return;   /* 设置程序在前台：暂停主界面重绘与 sats.txt 心跳，降低 CPU 占用并避免写出过期搜星 */
    if (s_splash) {
        if ((DWORD)(now - s_splashTick) >= (DWORD)g_cfg.splash_ms) {
            s_splash = 0;
            if (s_bmBoot) {
                DeleteObject(s_bmBoot);
                s_bmBoot = 0;
            }
            LoadSkin(s_skin);
            ComposeMain();
            s_backValid = 1;
            Present(hwnd);
            s_lastSec = now / 1000;
            s_lastSaveTick = now;
            SyncDynCache();
        }
        return;
    }

    Gps_Tick();
    Gps_Snapshot(&cg, NULL);
    UpdateCompassFilter(&cg);

    /* 超速报警：每 3 秒按设置播放蜂鸣脉冲或语音播报；关闭音频时仅保留红字提示 */
    {
        int over = (g_cfg.speed_limit_kmh > 0 && cg.over_speed);
        if (!over) {
            if (s_alarmActive || s_lastBeepTick != 0) {
                StopAlarmSound();
                s_lastBeepTick = 0;
            }
        } else if (s_lastBeepTick == 0 || (DWORD)(now - s_lastBeepTick) >= 3000) {
            s_lastBeepTick = now;
            if (g_cfg.alarm_sound != 2) {
                s_alarmActive = 1;
                if (g_cfg.alarm_sound == 1) {
                    if (!PlayAlarmFile(L"alarm_voice.wav")) {
                        if (!PlayAlarmFile(L"alarm_beep.wav")) MessageBeep(0x00000030);
                    }
                } else {
                    if (!PlayAlarmFile(L"alarm_beep.wav")) MessageBeep(0x00000030);
                }
            }
        }
    }

    {
        int full = 0, nr = 0, i;
        int rects[8][4];
        int needSatFile = 0;
        if (s_forceRedraw) { full = 1; s_forceRedraw = 0; }
        if (now / 1000 != s_lastSec) {
            s_lastSec = now / 1000;
            needSatFile = 1;           /* sats.txt 放到界面刷新之后写，避免卡写阻塞当前帧 */
        }
        if (full) {
            ComposeMain();
            s_backValid = 1;
            Present(hwnd);
            SyncDynCache();
        } else {
            GpsState g;
            TripStats st;
            SYSTEMTIME nowst;
            Gps_Snapshot(&g, &st);
            Gps_DisplayTime(&nowst);
            nr = CollectDirtyRects(&g, &st, &nowst, rects, 8);
            if (nr > 0) {
                /* 同一帧多个变化区域合并成一次重绘（取并集）：减少慢速 ARMv4 车机上重复整屏构图的次数 */
                int l = rects[0][0], t = rects[0][1], r = rects[0][2], b = rects[0][3];
                for (i = 1; i < nr; i++) {
                    if (rects[i][0] < l) l = rects[i][0];
                    if (rects[i][1] < t) t = rects[i][1];
                    if (rects[i][2] > r) r = rects[i][2];
                    if (rects[i][3] > b) b = rects[i][3];
                }
                ComposeMainRect(l, t, r, b);
                PresentRect(hwnd, l, t, r - l, b - t);
                s_backValid = 1;
            }
        }
        if (needSatFile) SaveSatFile(now);
    }

    if ((DWORD)(now - s_lastSaveTick) >= 10000) {
        s_lastSaveTick = now;
        Gps_SaveStats();
    }
}

/* 皮肤缺失/损坏时的 800x480 纯黑兜底背景，避免 BitBlt 空背景 */
static void CreateBgFallback(void)
{
    BITMAPINFO bi;
    void *bits = NULL;
    if (s_bmBg || !s_dcBg) return;
    memset(&bi, 0, sizeof(bi));
    bi.bmiHeader.biSize = sizeof(BITMAPINFOHEADER);
    bi.bmiHeader.biWidth = APP_W;
    bi.bmiHeader.biHeight = -APP_H;
    bi.bmiHeader.biPlanes = 1;
    bi.bmiHeader.biBitCount = 32;
    bi.bmiHeader.biCompression = BI_RGB;
    s_bmBg = CreateDIBSection(s_dcBg, &bi, DIB_RGB_COLORS, &bits, NULL, 0);
    if (s_bmBg && bits) {
        memset(bits, 0, (size_t)APP_W * APP_H * 4);
        s_bmBgOld = (HBITMAP)SelectObject(s_dcBg, s_bmBg);
    } else if (s_bmBg) {
        DeleteObject(s_bmBg);
        s_bmBg = 0;
    }
}

static void CreateFonts(void)
{
    s_fTop      = MakeFont(L"宋体", 24, FW_BOLD);   /* 与底栏经纬度同字体同字号 */
    s_fValue    = MakeFont(L"Arial", 24, FW_BOLD);
    s_fClock    = MakeFont(L"Arial", 38, FW_BOLD);
    s_fStatus   = MakeFont(L"宋体", 22, FW_NORMAL);
    s_fAlt      = MakeFont(L"Arial", 22, FW_BOLD);
    s_fSkin     = MakeFont(L"宋体", 21, FW_NORMAL);
    s_fCoord    = MakeFont(L"宋体", 24, FW_BOLD);
    s_fLetterCN = MakeFont(L"宋体", 21, FW_BOLD);
    s_fLetterEN = MakeFont(L"Arial", 18, FW_BOLD);
    s_fBig      = MakeFont(L"宋体", 46, FW_BOLD);
    s_fUnit     = MakeFont(L"宋体", 17, FW_BOLD);   /* “颗”字，字号字重同“卫星信号”标签 */
}

static void InitUi(HWND hwnd)
{
    WCHAR path[MAX_PATH];
    HDC scr;

    s_hwnd = hwnd;
    UpdateDisplayMetrics(hwnd);
    /* 隐藏系统任务栏，全屏显示（找不到则忽略） */
    s_taskbar = FindWindowW(L"HHTaskBar", NULL);
    if (s_taskbar) ShowWindow(s_taskbar, SW_HIDE);
    s_skin = App_NormalizeSkin(g_cfg.skin);
    g_cfg.skin = s_skin;

    s_dcBack = CreateCompatibleDC(NULL);
    scr = GetDC(NULL);
    {
        BITMAPINFO bmi;
        memset(&bmi, 0, sizeof(bmi));
        bmi.bmiHeader.biSize = sizeof(BITMAPINFOHEADER);
        bmi.bmiHeader.biWidth = APP_W;
        bmi.bmiHeader.biHeight = -APP_H;   /* top-down，抗锯齿文字可直接 alpha 混合进像素 */
        bmi.bmiHeader.biPlanes = 1;
        bmi.bmiHeader.biBitCount = 32;
        bmi.bmiHeader.biCompression = BI_RGB;
        s_backBits = NULL;
        s_bmBack = CreateDIBSection(s_dcBack, &bmi, DIB_RGB_COLORS, &s_backBits, NULL, 0);
    }
    ReleaseDC(NULL, scr);
    if (s_bmBack) s_bmBackOld = (HBITMAP)SelectObject(s_dcBack, s_bmBack);

    s_dcBg = CreateCompatibleDC(NULL);
    s_dcSrc = CreateCompatibleDC(NULL);
    CreateBgFallback();

    CreateFonts();
    LoadAAText();

    {
        WCHAR bname[32];
        wsprintfW(bname, L"boot%d.bmp", s_skin);
        App_MakePath(path, MAX_PATH, bname);
        s_bmBoot = LoadBmpDib(path, NULL, NULL);
        if (!s_bmBoot) {
            App_MakePath(path, MAX_PATH, L"boot.bmp");
            s_bmBoot = LoadBmpDib(path, NULL, NULL);
        }
    }
    s_splashTick = GetTickCount();
    if (g_cfg.splash_ms <= 0) {
        /* splash_ms=0：按配置跳过开机画面，直接进入主界面 */
        s_splash = 0;
        if (s_bmBoot) { DeleteObject(s_bmBoot); s_bmBoot = 0; }
        LoadSkin(s_skin);
        ComposeMain();
        s_backValid = 1;
        Present(hwnd);
        s_lastSec = s_splashTick / 1000;
        s_lastSaveTick = s_splashTick;
    } else {
        s_splash = 1;
        ComposeSplash();
        Present(hwnd);
    }

    Gps_Start();
    SetTimer(hwnd, TIMER_ID, TIMER_MS, NULL);
}

static void CleanupUi(HWND hwnd)
{
    int i;
    KillTimer(hwnd, TIMER_ID);
    StopAlarmSound();
    if (s_taskbar) { ShowWindow(s_taskbar, SW_SHOW); s_taskbar = 0; }
    Gps_SaveStats();
    Gps_Stop();
    if (s_dcSrc) {
        SelectObject(s_dcSrc, GetStockObject(NULL_BRUSH));
        DeleteDC(s_dcSrc); s_dcSrc = 0;
    }
    if (s_dcBg) {
        if (s_bmBg && s_bmBgOld) SelectObject(s_dcBg, s_bmBgOld);
        if (s_bmBg) DeleteObject(s_bmBg);
        s_bmBg = 0;
        DeleteDC(s_dcBg); s_dcBg = 0;
    }
    if (s_dcBack) {
        if (s_bmBack && s_bmBackOld) SelectObject(s_dcBack, s_bmBackOld);
        if (s_bmBack) DeleteObject(s_bmBack);
        s_bmBack = 0;
        DeleteDC(s_dcBack); s_dcBack = 0;
    }
    if (s_bmBoot) { DeleteObject(s_bmBoot); s_bmBoot = 0; }
    {
        HFONT fs[11];
        fs[0]=s_fTop; fs[1]=s_fValue; fs[2]=s_fClock; fs[3]=s_fStatus; fs[4]=s_fAlt;
        fs[5]=s_fSkin; fs[6]=s_fCoord; fs[7]=s_fLetterCN; fs[8]=s_fLetterEN; fs[9]=s_fBig;
        fs[10]=s_fUnit;
        for (i = 0; i < 11; i++) if (fs[i]) DeleteObject(fs[i]);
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
    case WM_ACTIVATE: {
        int active = (LOWORD(wParam) != WA_INACTIVE);
        if (active) {
            s_paused = 0;
            /* 从设置页/后台返回：重新隐藏系统任务栏保持全屏（去桌面退出时不隐藏） */
            if (s_taskbar && !s_leavingDesktop) ShowWindow(s_taskbar, SW_HIDE);
            if (!s_splash && !s_leavingDesktop) {
                /* 重读 config.ini（设置页可能改了端口/波特率），再重启 GPS 线程 */
                App_LoadConfig();
                g_cfg.skin = App_NormalizeSkin(g_cfg.skin);
                if (g_cfg.skin != s_skin) {
                    s_skin = g_cfg.skin;
                    LoadSkin(s_skin);
                }
                Gps_Start();
                s_forceRedraw = 1;
            }
        } else {
            /* 失去焦点（打开设置等）：先保存统计，再暂停界面刷新、停掉 GPS 线程并释放 COM 口 */
            s_paused = 1;
            s_btnDown = 0;
            StopAlarmSound();
            s_lastBeepTick = 0;
            if (!s_splash) { Gps_SaveStats(); Gps_Stop(); }
        }
        return 0;
    }
    case WM_CAPTURECHANGED:
        s_btnDown = 0;
        return 0;
    case WM_APP + 1:
        /* 设置页点了「WinCE 桌面」：保存统计、退出测速，保留系统任务栏让桌面显示 */
        s_leavingDesktop = 1;
        Gps_SaveStats();
        PostMessage(hwnd, WM_CLOSE, 0, 0);
        return 0;
    case WM_TIMER:
        if (wParam == TIMER_ID) Tick(hwnd);
        return 0;
    case WM_PAINT: {
        PAINTSTRUCT ps;
        HDC dc = BeginPaint(hwnd, &ps);
        PaintFullDc(dc);
        EndPaint(hwnd, &ps);
        return 0;
    }
    case WM_SIZE:
        UpdateDisplayMetrics(hwnd);
        s_forceRedraw = 1;
        return 0;
    case WM_LBUTTONDOWN:
        s_btnDown = 1; s_btnMoved = 0;
        s_btnX = (int)(short)LOWORD(lParam);
        s_btnY = (int)(short)HIWORD(lParam);
        s_btnDownTick = GetTickCount();
        SetCapture(hwnd);
        return 0;
    case WM_MOUSEMOVE:
        if (s_btnDown) {
            int x = (int)(short)LOWORD(lParam), y = (int)(short)HIWORD(lParam);
            if (x - s_btnX > 24 || s_btnX - x > 24 || y - s_btnY > 24 || s_btnY - y > 24)
                s_btnMoved = 1;
        }
        return 0;
    case WM_LBUTTONUP: {
        int rx = (int)(short)LOWORD(lParam), ry = (int)(short)HIWORD(lParam);
        int x = 0, y = 0;
        int wasDown = s_btnDown;
        s_btnDown = 0;
        ReleaseCapture();
        if (s_dispScale > 0.0001) {
            x = (int)((rx - s_offX) / s_dispScale + (rx >= s_offX ? 0.5 : -0.5));
            y = (int)((ry - s_offY) / s_dispScale + (ry >= s_offY ? 0.5 : -0.5));
        }
        if (wasDown && !s_btnMoved && !s_splash) {
            if (InRect(x, y, 12, 8, 64, 48)) {
                /* 左上角设置入口：打开设置；先保存统计并停 GPS 线程释放串口，供设置页检测 */
                Gps_SaveStats();
                Gps_Stop();
                if (!LaunchCarEntry()) Gps_Start();   /* 设置程序缺失/启动失败则立即恢复测速 */

            } else if (InRect(x, y, 736, 8, 788, 48)) {
                /* 右上角电源入口：退出当前程序 */
                PostMessage(hwnd, WM_CLOSE, 0, 0);
            } else if (InRect(x, y, 604, 373, 756, 411)) {
                /* 右下角皮肤名底框内单击：一键换肤（8 套循环） */
                NextSkin();
            } else if (InRect(x, y, 268, 110, 542, 262)) {
                /* 长按速度区 1.2 秒：清零统计，避免行车误触 */
                if ((DWORD)(GetTickCount() - s_btnDownTick) >= 1200) {
                    Gps_ResetTrip();
                    s_forceRedraw = 1;
                }
            }
        }
        return 0;
    }
    case WM_KEYDOWN:
        if (wParam == VK_ESCAPE) PostMessage(hwnd, WM_CLOSE, 0, 0);
        return 0;
    case WM_CLOSE:
        Gps_SaveStats();
        DestroyWindow(hwnd);
        return 0;
    case WM_DESTROY:
        CleanupUi(hwnd);
        PostQuitMessage(0);
        return 0;
    }
    return DefWindowProcW(hwnd, msg, wParam, lParam);
}

int Ui_Run(HINSTANCE hInst)
{
    WNDCLASSW wc;
    MSG msg;
    memset(&wc, 0, sizeof(wc));
    wc.style = 0;
    wc.lpfnWndProc = WndProc;
    wc.hInstance = hInst;
    wc.hCursor = NULL;
    wc.hbrBackground = (HBRUSH)GetStockObject(BLACK_BRUSH);
    wc.lpszClassName = L"GPSSpeedMainWnd";
    RegisterClassW(&wc);
    {
        int sw = GetSystemMetrics(SM_CXSCREEN);
        int sh = GetSystemMetrics(SM_CYSCREEN);
        if (sw < 1) sw = APP_W;
        if (sh < 1) sh = APP_H;
        s_hwnd = CreateWindowW(L"GPSSpeedMainWnd", L"GPS测速", WS_POPUP | WS_VISIBLE,
                               0, 0, sw, sh, NULL, NULL, hInst, NULL);
    }
    if (!s_hwnd) return 1;
    ShowWindow(s_hwnd, SW_SHOW);
    UpdateDisplayMetrics(s_hwnd);
    UpdateWindow(s_hwnd);
    while (GetMessageW(&msg, NULL, 0, 0) > 0) {
        TranslateMessage(&msg);
        DispatchMessageW(&msg);
    }
    return 0;
}