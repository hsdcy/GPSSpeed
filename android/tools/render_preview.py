# -*- coding: utf-8 -*-
"""响应式界面像素校验渲染器：按 Java 端相同布局坐标 / AAFN 字库 / 主题色直接渲染 3200×1440、
2800×1260、2400×1080（手机 20:9）与 1920×1080（车机 16:9）预览图。
CPU 同源码离线复核（主机无 KVM，无法启动 Android 模拟器）。"""
import math, os, struct, sys
import numpy as np
from PIL import Image, ImageDraw

BASE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(BASE, 'app', 'src', 'main', 'assets')
FONT_SCALE = 3.2
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_responsive_skins import phone_layout, portrait_layout

class AAFont:
    def __init__(self, path):
        d = open(path, 'rb').read()
        ver, nf = struct.unpack_from('<HH', d, 4)
        p = 8; self.fonts = []
        for i in range(nf):
            px, asc, desc, ng = struct.unpack_from('<HhhH', d, p); p += 8
            g = {}
            for k in range(ng):
                cp = struct.unpack_from('<H', d, p)[0]
                advH, leftH, topH = struct.unpack_from('<iii', d, p + 2)
                w = d[p + 14]; h = d[p + 15]; p += 16
                g[cp] = (round(advH / FONT_SCALE), leftH / FONT_SCALE, topH / FONT_SCALE,
                         w / FONT_SCALE, h / FONT_SCALE, w, h, None)
                sz = w * h
                g[cp] = g[cp][:7] + (d[p:p + sz],)
                p += sz
            self.fonts.append({'asc': asc / FONT_SCALE, 'desc': desc / FONT_SCALE, 'g': g})
    def width8(self, fid, s):
        f = self.fonts[fid]; w = 0
        miss = max(1, round(f['asc'] * 0.62)) * 256
        for ch in s:
            g = f['g'].get(ord(ch))
            w += g[0] if g else miss
        return int(w)
    def center_base(self, fid, s, cy):
        f = self.fonts[fid]; top = 1e9; bot = -1e9; any_ = False
        for ch in s:
            g = f['g'].get(ord(ch))
            if g and g[5] > 0 and g[6] > 0:
                top = min(top, g[2]); bot = max(bot, g[2] + g[4]); any_ = True
        if any_: return round(cy - (top + bot) / 2)
        return round(cy + (f['asc'] - f['desc']) / 2)

class Canvas:
    def __init__(self, W, H, dw, dh, bg=None, top=None, bottom=None):
        self.W, self.H, self.dw, self.dh = W, H, dw, dh
        self.S = W / float(dw)
        if top is not None:
            y = np.linspace(0, 1, H, dtype=np.float32)[:, None, None]
            t = np.array(top, dtype=np.float32)[None, None, :]
            b = np.array(bottom, dtype=np.float32)[None, None, :]
            arr = np.repeat(t * (1 - y) + b * y, W, axis=1).astype(np.uint8)
            self.im = Image.fromarray(arr, 'RGB').convert('RGBA')
        else:
            self.im = Image.new('RGBA', (W, H), (bg or (0, 0, 0)) + (255,))
        self.dr = ImageDraw.Draw(self.im)
        self.fonts = {}
        self.gcache = {}
    def font(self, name):
        if name not in self.fonts:
            self.fonts[name] = AAFont(os.path.join(ASSETS, name))
        return self.fonts[name]
    def x(self, v): return int(round(v * self.S))
    def rect(self, l, t, r, b, c):
        self.dr.rectangle([self.x(l), self.x(t), self.x(r) - 1, self.x(b) - 1],
                          fill=tuple(c) + ((255,) if len(c) == 3 else ()))
    def round_box(self, l, t, r, b, rad, fillc, framec, fw=1, fill_alpha=255, frame_alpha=255):
        self.dr.rounded_rectangle([self.x(l), self.x(t), self.x(r), self.x(b)], radius=max(1, self.x(rad)),
                                  fill=tuple(fillc) + (fill_alpha,), outline=tuple(framec) + (frame_alpha,),
                                  width=max(1, int(round(fw * self.S))))
    def hline(self, x0, x1, y, c, w=1, alpha=255):
        col = tuple(c) if len(c) == 4 else tuple(c) + (alpha,)
        X0 = int(round(self.x(x0))); X1 = int(round(self.x(x1)))
        ww = max(1, int(round(w * self.S)))
        yc = self.x(y)
        Y0 = int(round(yc - ww / 2.0))
        if X1 <= X0: return
        Y0 = max(0, Y0); Y1 = min(self.H, Y0 + ww)
        if Y1 <= Y0: return
        patch = Image.new('RGBA', (X1 - X0, Y1 - Y0), col)
        self.im.alpha_composite(patch, (X0, Y0))
    def aa_round_rect(self, l, t, r, b, rad, fill=None, outline=None, width=1):
        X0, Y0, X1, Y1 = self.x(l), self.x(t), self.x(r), self.x(b)
        ww = max(1, int(round(width * self.S)))
        pad = ww + 2
        rr = max(1, int(round(rad * self.S)))
        def paint(d, ox, oy, ss):
            d.rounded_rectangle([(X0 - ox) * ss, (Y0 - oy) * ss, (X1 - ox) * ss, (Y1 - oy) * ss],
                                radius=rr * ss, fill=fill, outline=outline, width=ww * ss)
        self._aa_shape(X0 - pad, Y0 - pad, X1 + pad, Y1 + pad, paint)
    def aa_arc(self, l, t, r, b, start, end, fill, width=1):
        X0, Y0, X1, Y1 = self.x(l), self.x(t), self.x(r), self.x(b)
        ww = max(1, int(round(width * self.S)))
        pad = ww + 2
        def paint(d, ox, oy, ss):
            d.arc([(X0 - ox) * ss, (Y0 - oy) * ss, (X1 - ox) * ss, (Y1 - oy) * ss],
                  start=start, end=end, fill=fill, width=ww * ss)
        self._aa_shape(X0 - pad, Y0 - pad, X1 + pad, Y1 + pad, paint)
    def _aa_shape(self, l, t, r, b, paint):
        """局部 3× 超采样后 LANCZOS 缩小，模拟 Android Canvas ANTI_ALIAS 平滑边缘。"""
        W, H = self.im.size
        x0 = max(0, int(math.floor(l)) - 1); y0 = max(0, int(math.floor(t)) - 1)
        x1 = min(W, int(math.ceil(r)) + 1); y1 = min(H, int(math.ceil(b)) + 1)
        if x1 <= x0 or y1 <= y0: return
        ss = 3
        layer = Image.new('RGBA', ((x1 - x0) * ss, (y1 - y0) * ss), (0, 0, 0, 0))
        d = ImageDraw.Draw(layer)
        paint(d, x0, y0, ss)
        layer = layer.resize((x1 - x0, y1 - y0), Image.LANCZOS)
        self.im.alpha_composite(layer, (x0, y0))
    def line(self, x1, y1, x2, y2, w, c):
        X1, Y1, X2, Y2 = self.x(x1), self.x(y1), self.x(x2), self.x(y2)
        ww = max(1, int(round(w * self.S))); pad = ww * 0.5 + 2
        col = tuple(c) if len(c) == 4 else tuple(c) + (255,)
        def paint(d, ox, oy, ss):
            d.line([(X1 - ox) * ss, (Y1 - oy) * ss, (X2 - ox) * ss, (Y2 - oy) * ss], fill=col, width=ww * ss)
            rr = ww * ss * 0.5
            for X, Y in ((X1, Y1), (X2, Y2)):
                cx = (X - ox) * ss; cy = (Y - oy) * ss
                d.ellipse([cx - rr, cy - rr, cx + rr, cy + rr], fill=col)
        self._aa_shape(min(X1, X2) - pad, min(Y1, Y2) - pad, max(X1, X2) + pad, max(Y1, Y2) + pad, paint)
    def circle(self, cx, cy, r, w, c):
        X0, Y0, X1, Y1 = self.x(cx - r), self.x(cy - r), self.x(cx + r), self.x(cy + r)
        ww = max(1, int(round(w * self.S))); pad = ww * 0.5 + 2
        col = tuple(c) if len(c) == 4 else tuple(c) + (255,)
        def paint(d, ox, oy, ss):
            d.ellipse([(X0 - ox) * ss, (Y0 - oy) * ss, (X1 - ox) * ss, (Y1 - oy) * ss], outline=col, width=ww * ss)
        self._aa_shape(X0 - pad, Y0 - pad, X1 + pad, Y1 + pad, paint)
    def dot(self, cx, cy, r, c):
        X0, Y0, X1, Y1 = self.x(cx - r), self.x(cy - r), self.x(cx + r), self.x(cy + r)
        col = tuple(c) if len(c) == 4 else tuple(c) + (255,)
        def paint(d, ox, oy, ss):
            d.ellipse([(X0 - ox) * ss, (Y0 - oy) * ss, (X1 - ox) * ss, (Y1 - oy) * ss], fill=col)
        self._aa_shape(X0 - 1, Y0 - 1, X1 + 1, Y1 + 1, paint)
    def poly(self, pts, c):
        XY = [(self.x(pts[i]), self.x(pts[i + 1])) for i in range(0, len(pts), 2)]
        xs = [p[0] for p in XY]; ys = [p[1] for p in XY]
        col = tuple(c) + (255,)
        def paint(d, ox, oy, ss):
            d.polygon([((p[0] - ox) * ss, (p[1] - oy) * ss) for p in XY], fill=col)
        self._aa_shape(min(xs) - 1, min(ys) - 1, max(xs) + 1, max(ys) + 1, paint)
    def aa_poly(self, pts, fill=None, outline=None, width=1.0):
        XY = [(self.x(px), self.x(py)) for px, py in pts]
        xs = [p[0] for p in XY]; ys = [p[1] for p in XY]
        ww = max(1, int(round(width * self.S))) if outline is not None else 0
        pad = ww + 3
        def paint(d, ox, oy, ss):
            sp = [((p[0] - ox) * ss, (p[1] - oy) * ss) for p in XY]
            if fill is not None:
                d.polygon(sp, fill=fill)
            if outline is not None:
                d.line(sp + [sp[0]], fill=outline, width=ww * ss, joint='curve')
        self._aa_shape(min(xs) - pad, min(ys) - pad, max(xs) + pad, max(ys) + pad, paint)
    def glyph_mask(self, name, fid, ch, g):
        key = (name, fid, ch)
        if key in self.gcache: return self.gcache[key]
        w, h = g[5], g[6]
        if w <= 0 or h <= 0:
            self.gcache[key] = None; return None
        raw = g[7]
        im = Image.frombytes('L', (w, h), raw)
        tw = max(1, int(round(g[3] * self.S))); th = max(1, int(round(g[4] * self.S)))
        if (tw, th) != (w, h):
            im = im.resize((tw, th), Image.LANCZOS)
        self.gcache[key] = im
        return im
    def draw_base8(self, fontname, fid, s, x8, baseY, c):
        af = self.font(fontname); f = af.fonts[fid]
        col = tuple(c)[:3]
        for ch in s:
            g = f['g'].get(ord(ch))
            if g:
                mask = self.glyph_mask(fontname, fid, ch, g)
                if mask is not None:
                    x = int(round((x8 / 256.0 + g[1]) * self.S))
                    y = int(round((baseY + g[2]) * self.S))
                    if len(c) == 4 and c[3] < 255:
                        mask = mask.point(lambda v, a=c[3]: (v * a) // 255)
                    self.im.paste(col, (x, y), mask)
                x8 += g[0]
            else:
                x8 += max(1, round(f['asc'] * 0.62)) * 256
    def draw_base(self, fontname, fid, s, x, baseY, c):
        self.draw_base8(fontname, fid, s, round(x * 256), baseY, c)
    def draw_centered(self, fontname, fid, s, cx, cy, c):
        af = self.font(fontname); w8 = af.width8(fid, s)
        self.draw_base8(fontname, fid, s, round(cx * 256) - w8 // 2, af.center_base(fid, s, cy), c)
    def draw_left(self, fontname, fid, s, x, cy, c):
        af = self.font(fontname); self.draw_base(fontname, fid, s, x, af.center_base(fid, s, cy), c)
    def draw_right(self, fontname, fid, s, xr, cy, c):
        af = self.font(fontname); w = (af.width8(fid, s) + 128) >> 8
        self.draw_base(fontname, fid, s, xr - w, af.center_base(fid, s, cy), c)
    def trunc(self, fontname, fid, s, maxW):
        af = self.font(fontname)
        if af.width8(fid, s) <= maxW * 256: return s
        ell = '…' if ord('…') in af.fonts[fid]['g'] else ''
        ew = af.width8(fid, ell); n = len(s)
        while n > 0 and af.width8(fid, s[:n]) + ew > maxW * 256: n -= 1
        return s[:n] + ell
    def draw_left_trunc(self, fontname, fid, s, x, cy, maxW, c):
        self.draw_left(fontname, fid, self.trunc(fontname, fid, s, maxW), x, cy, c)

SKIN_ACCENT = [(0,200,219),(0,203,181),(255,72,72),(224,148,56),(88,184,92),(216,128,255),(144,166,198),(236,100,144),(0,103,186),(169,80,15)]
SKIN_ACCENT_DIM = [(0,40,44),(0,41,36),(51,14,14),(45,30,11),(18,37,18),(43,26,51),(29,33,40),(47,20,29),(165,203,235),(232,199,166)]
# 主时速及其他数字读数固定高对比中性色；幽灵位为同色系低亮中性灰，不随主题色变化
SKIN_SPEED_COL = [(242,247,255)]*8 + [(16,28,40)]*2
SKIN_SPEED_DIM = [(34,44,57)]*8 + [(206,213,221)]*2
SKIN_STAT_COL = [(212,224,239)]*8 + [(48,69,92)]*2
# 顶栏日期：按主题单独调校的高可读柔和色调
SKIN_TOPBAR = [(126,224,240),(126,230,212),(255,158,164),(247,205,146),(158,224,164),(231,180,255),(200,214,234),(255,176,198),(22,78,124),(122,66,20)]
SKIN_LABEL = [(106,148,189),(113,177,161),(218,107,112),(177,141,114),(88,165,106),(191,119,214),(138,154,176),(210,121,150),(52,88,130),(128,64,22)]
SKIN_FRAME = [(76,117,158),(64,158,143),(193,27,32),(132,91,61),(58,135,76),(170,105,191),(104,120,143),(170,72,104),(60,98,142),(138,72,26)]
SKIN_TEXT = [(238,243,249)]*7 + [(245,233,238),(16,40,68),(52,36,20)]
SKIN_TEXT_DIM = [(32,38,50),(29,41,46),(45,25,26),(39,34,31),(27,37,31),(42,30,53),(32,39,57),(36,36,52),(204,219,228),(226,218,196)]
SKIN_EN = [(182,190,202)]*6 + [(176,186,202),(206,176,188),(74,98,128),(110,86,58)]
SKIN_CN = [(202,208,218)]*6 + [(196,204,218),(224,190,202),(52,76,104),(74,54,32)]
SKIN_YEL = [(248,214,30)]*6 + [(236,206,120),(250,190,84),(141,91,0),(211,47,47)]
SKIN_STAR = [(22,27,38)]*6 + [(30,34,44),(34,24,32),(204,218,236),(232,220,198)]
SKIN_RING = [(112,118,130)]*6 + [(116,122,136),(126,110,120),(98,116,138),(128,108,82)]
SKIN_RINGIN = [(70,78,92)]*6 + [(74,80,94),(84,68,78),(158,174,194),(182,166,142)]
SKIN_TICK = [(150,157,170)]*6 + [(150,156,170),(160,144,156),(116,134,156),(132,112,88)]
SKIN_NAMES = ['星夜蓝','极光青','霓虹红','琥珀橙','萤火绿','暮光紫','月光银','玫瑰粉','晴空蓝','暖阳白']
# 8 套启用皮肤（0 基旧索引；保留原文件编号，旧 2 极光青 / 旧 8 玫瑰粉已精简）
ACTIVE_SKINS = [0, 2, 3, 4, 5, 6, 8, 9]
ACTIVE_SKINS_1 = [1, 3, 4, 5, 6, 7, 9, 10]   # 1 基文件编号（与 Android/WinCE 资源一致）
MAIN_EFFECT = 0   # 主界面预览主题效果：0 标准 / 1 霓虹 / 2 哑光
CURRENT_SKIN = 0  # 0..9，晴空蓝/暖阳白(8/9)为浅色底
SETTING_EFFECT = 0  # 设置页/弹窗预览主题效果
DIR16 = ['正北','北偏东','东北','东偏北','正东','东偏南','东南','南偏东','正南','南偏西','西南','西偏南','正西','西偏北','西北','北偏西']

PHONE = dict(dw=1000, dh=450, topH=46, topBarCy=23, leftMargin=14, rightMargin=986,
    labelX=48, satLabCy=73, satStatusX=163, satStatusCy=73, satStatusBase=80,
    satLineY=96, satLineX0=14, satLineX1=312, earthX=42, earthY=103, earthSize=228,
    altLabCy=361, altLineY=338, altValCx=163, altValCy=361,
    speedCardX1=312, speedCardX2=672, speedCenterX=492, speedTitleY=74, speedUnitY=97,
    digX0=356, digY=114, digW=80, digH=104, digT=15, digPitch=96,
    statLabelX=366, statUnitX=648, statCx=500, statRows=[254,286,318,350],
    statInsetX=16, statPadY=23,
    timeHhCx=476, timeMmCx=524, timeColonCy=350,
    clockCx=838, clockCy=73, clockLineX1=672, clockLineY=96,
    compCx=838, compCy=217, compR=94, skinLineY=338, skinNameCy=361,
    coordCx=500, coordCy=424, bottomY=398, gearCx=36, powerCx=964, btnCy=23, btnW=38, btnH=38, btnIcon=1.44)
CAR = dict(dw=960, dh=540, topH=56, topBarCy=28, leftMargin=16, rightMargin=944,
    labelX=52, satLabCy=86, satStatusX=166, satStatusCy=86, satStatusBase=93,
    satLineY=112, satLineX0=16, satLineX1=332, earthX=36, earthY=121, earthSize=262,
    altLabCy=418, altLineY=392, altValCx=166, altValCy=418,
    speedCardX1=332, speedCardX2=636, speedCenterX=484, speedTitleY=88, speedUnitY=112,
    digX0=357, digY=122, digW=74, digH=108, digT=16, digPitch=90,
    statLabelX=382, statUnitX=614, statCx=508, statRows=[286,320,354,388],
    statInsetX=12, statPadY=23,
    timeHhCx=484, timeMmCx=532, timeColonCy=388,
    clockCx=798, clockCy=86, clockLineX1=636, clockLineY=112,
    compCx=798, compCy=252, compR=102, skinLineY=392, skinNameCy=418,
    coordCx=480, coordCy=512, bottomY=484, gearCx=40, powerCx=920, btnCy=28, btnW=42, btnH=42, btnIcon=1.52)
WIDE = dict(dw=1200, dh=450, topH=46, topBarCy=23, leftMargin=16, rightMargin=1184,
    labelX=50, satLabCy=73, satStatusX=191, satStatusCy=73, satStatusBase=80,
    satLineY=96, satLineX0=16, satLineX1=380, earthX=77, earthY=103, earthSize=228,
    altLabCy=361, altLineY=338, altValCx=191, altValCy=361,
    speedCardX1=380, speedCardX2=820, speedCenterX=600, speedTitleY=74, speedUnitY=97,
    digX0=456, digY=114, digW=80, digH=104, digT=15, digPitch=104,
    statLabelX=436, statUnitX=796, statCx=600, statRows=[254,286,318,350],
    statInsetX=16, statPadY=23,
    timeHhCx=576, timeMmCx=624, timeColonCy=350,
    clockCx=1010, clockCy=73, clockLineX1=820, clockLineY=96,
    compCx=1010, compCy=217, compR=100, skinLineY=338, skinNameCy=361,
    coordCx=600, coordCy=424, bottomY=398, gearCx=38, powerCx=1162, btnCy=23, btnW=38, btnH=38, btnIcon=1.44)
MID = dict(dw=1024, dh=600, topH=56, topBarCy=28, leftMargin=16, rightMargin=1008,
    labelX=52, satLabCy=88, satStatusX=177, satStatusCy=88, satStatusBase=95,
    satLineY=116, satLineX0=16, satLineX1=342, earthX=27, earthY=127, earthSize=300,
    altLabCy=466, altLineY=438, altValCx=177, altValCy=466,
    speedCardX1=352, speedCardX2=672, speedCenterX=512, speedTitleY=92, speedUnitY=118,
    digX0=376, digY=136, digW=80, digH=146, digT=16, digPitch=96,
    statLabelX=402, statUnitX=650, statCx=540, statRows=[332,374,416,458],
    statInsetX=12, statPadY=24,
    timeHhCx=520, timeMmCx=560, timeColonCy=458,
    clockCx=848, clockCy=88, clockLineX1=672, clockLineY=116,
    compCx=848, compCy=277, compR=118, skinLineY=438, skinNameCy=466,
    coordCx=512, coordCy=571, bottomY=542, gearCx=40, powerCx=984, btnCy=28, btnW=42, btnH=42, btnIcon=1.52)
LEGACY = dict(dw=800, dh=480, topH=56, topBarCy=28, leftMargin=12, rightMargin=788,
    labelX=48, satLabCy=86, satStatusX=166, satStatusCy=86, satStatusBase=93,
    satLineY=112, satLineX0=12, satLineX1=259, earthX=20, earthY=130, earthSize=218,
    altLabCy=392, altLineY=366, altValCx=182, altValCy=392,
    speedCardX1=259, speedCardX2=547, speedCenterX=403, speedTitleY=80, speedUnitY=100,
    digX0=286, digY=121, digW=68, digH=103, digT=15, digPitch=81,
    statLabelX=304, statUnitX=526, statCx=445, statRows=[287,321,355,389],
    statInsetX=12, statPadY=20,
    timeHhCx=426, timeMmCx=473, timeColonCy=389,
    clockCx=680, clockCy=86, clockLineX1=547, clockLineY=112,
    compCx=680, compCy=239, compR=96, skinLineY=366, skinNameCy=392,
    coordCx=400, coordCy=449, bottomY=438, gearCx=36, powerCx=764, btnCy=28, btnW=38, btnH=38, btnIcon=1.44)
LAYOUTS = {
    'legacy': LEGACY,
    'phone': PHONE, 'car': CAR, 'wide': WIDE, 'mid': MID,
    'phone189': phone_layout(900), 'phone199': phone_layout(950),
    'phone195': phone_layout(975), 'phone219': phone_layout(1050),
    'p169': portrait_layout(800), 'p189': portrait_layout(900),
    'p199': portrait_layout(950), 'p195': portrait_layout(975),
    'p209': portrait_layout(1000), 'p219': portrait_layout(1050),
}

TARGETS = {
    '2k':    ('phone', 3200, 1440, 'skin_phone_3200_%d.webp'),
    '1.5k':  ('phone', 2800, 1260, 'skin_phone_2800_%d.webp'),
    'p1080': ('phone', 2400, 1080, 'skin_phone_2400_%d.webp'),
    'car':   ('car',   1920, 1080, 'skin_car_%d.webp'),
    'wide':  ('wide',  1920, 720,  'skin_wide_%d.webp'),
    'mid':   ('mid',   1024, 600,  'skin_mid_%d.webp'),
    'phone18':  ('phone189', 2700, 1350, 'skin_phone189_%d.webp'),
    'phone19':  ('phone199', 2850, 1350, 'skin_phone199_%d.webp'),
    'phone195': ('phone195', 2925, 1350, 'skin_phone195_%d.webp'),
    'phone21':  ('phone219', 3150, 1350, 'skin_phone219_%d.webp'),
    'p169': ('p169', 1080, 1920, 'skin_p169_%d.webp'),
    'p189': ('p189', 1080, 2160, 'skin_p189_%d.webp'),
    'p199': ('p199', 1080, 2280, 'skin_p199_%d.webp'),
    'p195': ('p195', 1350, 2925, 'skin_p195_%d.webp'),
    'legacy': ('legacy', 800, 480, 'skin_legacy_%d.webp'),
    'p209': ('p209', 1080, 2400, 'skin_p209_%d.webp'),
    'p219': ('p219', 1080, 2520, 'skin_p219_%d.webp'),
}
SET_MODE = {
    '2k':    ('phone', 3200, 1440),
    '1.5k':  ('phone', 2800, 1260),
    'p1080': ('phone', 2400, 1080),
    'car':   ('car',   1920, 1080),
    'wide':  ('wide',  1920, 720),
    'mid':   ('mid',   1024, 600),
}

SEG_MAP = [0x3F,0x06,0x5B,0x4F,0x66,0x6D,0x7D,0x07,0x7F,0x6F]
def seg_h(cv, xL, xR, yC, t, c):
    h = t/2; cv.poly([xL,yC,xL+h,yC-h,xR-h,yC-h,xR,yC,xR-h,yC+h,xL+h,yC+h], c)
def seg_v(cv, xC, yT, yB, t, c):
    h = t/2; cv.poly([xC,yT,xC+h,yT+h,xC+h,yB-h,xC,yB,xC-h,yB-h,xC-h,yT+h], c)
def draw_digit(cv, x, y, w, h, t, d, c):
    m = SEG_MAP[d % 10]; g = 3
    xL = x + t/2 + g; xR = x + w - t/2 - g
    if m & 0x01: seg_h(cv, xL, xR, y + t/2, t, c)
    if m & 0x40: seg_h(cv, xL, xR, y + h/2, t, c)
    if m & 0x08: seg_h(cv, xL, xR, y + h - t/2, t, c)
    if m & 0x20: seg_v(cv, x + t/2, y + t/2 + g, y + h/2 - g, t, c)
    if m & 0x02: seg_v(cv, x + w - t/2, y + t/2 + g, y + h/2 - g, t, c)
    if m & 0x10: seg_v(cv, x + t/2, y + h/2 + g, y + h - t/2 - g, t, c)
    if m & 0x04: seg_v(cv, x + w - t/2, y + h/2 + g, y + h - t/2 - g, t, c)

def draw_fixed_digits(cv, buf, dims, cx, cy, c, cdim):
    af = cv.font('font.dat'); w8 = af.width8(6, buf)
    base = af.center_base(6, buf, cy)
    x8 = round(cx * 256) - w8 // 2
    for i,ch in enumerate(buf):
        cv.draw_base8('font.dat', 6, ch, x8, base, cdim if dims[i] else c)
        x8 += af.width8(6, ch)

def chamfer_pts(cx, cy, w, h, c):
    l=cx-w/2.0; r=cx+w/2.0; t=cy-h/2.0; b=cy+h/2.0
    return [(l,t+c),(l+c,t),(r-c,t),(r,t+c),(r,b-c),(r-c,b),(l+c,b),(l,b-c)]

def draw_gear(cv, cx, cy, c, k=1.0):
    # 中空齿轮：圆环 + 8 个梯形齿，避免旧版中心放射线看起来像太阳/亮度图标
    col = tuple(c) + (255,)
    cv.circle(cx, cy, 4.4*k, 2.0*k, c)
    for i in range(8):
        a = i * math.pi / 4.0
        ca, sa = math.cos(a), math.sin(a)
        pts = []
        for r, hw in ((4.8*k, 1.45*k), (7.8*k, 1.25*k), (7.8*k, -1.25*k), (4.8*k, -1.45*k)):
            pts.append((cx + r*ca - hw*sa, cy + r*sa + hw*ca))
        cv.aa_poly(pts, fill=col)

def draw_power(cv, cx, cy, c, k=1.0):
    pts=[]
    for i in range(41):
        deg = 38 + (322-38)*i/40.0; rad = deg*math.pi/180
        pts.append((cx + 8*k*math.sin(rad), cy + 2*k - 8*k*math.cos(rad)))
    for a,b in zip(pts,pts[1:]): cv.line(a[0],a[1],b[0],b[1],1.85*k,c)
    cv.line(cx, cy-10*k, cx, cy+1*k, 1.85*k, c)

def draw_main_glass_effect(cv, cx, cy, hw, hh, rad, accent):
    """主界面胶囊玻璃三档效果（与 MainView.drawGlassFrame 同步）；标准档由调用方按原参数绘制。"""
    eff = MAIN_EFFECT
    light = (CURRENT_SKIN >= 8)
    emp = min(22.0, max(4.0, hw * 2.0 * 0.28))
    A = lambda a: tuple(accent) + (a,)
    if eff == 1:
        if light:
            cv.aa_round_rect(cx-hw, cy-hh, cx+hw, cy+hh, rad, outline=A(28), width=6.5)
            cv.aa_round_rect(cx-hw, cy-hh, cx+hw, cy+hh, rad, outline=A(48), width=4.5)
            cv.aa_round_rect(cx-hw, cy-hh, cx+hw, cy+hh, rad, fill=A(40))
            cv.aa_round_rect(cx-hw, cy-hh, cx+hw, cy+hh, rad, outline=A(242), width=1.9)
            cv.aa_round_rect(cx-hw+3.5, cy-hh+3.5, cx+hw-3.5, cy+hh-3.5, max(2.0, rad-3), outline=A(118), width=0.9)
            cv.line(cx-hw+emp, cy-hh+2, cx+hw-emp, cy-hh+2, 1.3, A(152))
        else:
            cv.aa_round_rect(cx-hw, cy-hh, cx+hw, cy+hh, rad, outline=A(48), width=8.6)
            cv.aa_round_rect(cx-hw, cy-hh, cx+hw, cy+hh, rad, outline=A(78), width=4.5)
            cv.aa_round_rect(cx-hw, cy-hh, cx+hw, cy+hh, rad, fill=A(46))
            cv.aa_round_rect(cx-hw, cy-hh, cx+hw, cy+hh, rad, outline=A(246), width=1.8)
            cv.aa_round_rect(cx-hw+3.5, cy-hh+3.5, cx+hw-3.5, cy+hh-3.5, max(2.0, rad-3), outline=A(128), width=1.0)
            cv.line(cx-hw+emp, cy-hh+2, cx+hw-emp, cy-hh+2, 1.4, A(176))
            cv.line(cx-hw+emp+6, cy-hh+4.2, cx+hw-emp-6, cy-hh+4.2, 0.7, A(126))
        return
    if eff == 2:
        cv.aa_round_rect(cx-hw, cy-hh, cx+hw, cy+hh, rad, fill=A(58), outline=A(190 if light else 168), width=1.3)
        return


def draw_top_badge(cv, cx, cy, kind, accent, w, h, k):
    # 顶栏设置/退出入口：与右下换肤胶囊同款圆角玻璃底框（形状统一）
    A = lambda a: tuple(accent) + (a,)
    bw, bh = w + 6.0, h - 2.0
    x0, y0, x1, y1 = cx - bw / 2.0, cy - bh / 2.0, cx + bw / 2.0, cy + bh / 2.0
    rad = bh / 2.0   # 胶囊：圆角 = 高度的一半
    if MAIN_EFFECT != 0:
        draw_main_glass_effect(cv, cx, cy, bw / 2.0, bh / 2.0, rad, accent)
    else:
        emp = min(22.0, max(4.0, bw * 0.28))
        cv.aa_round_rect(x0, y0, x1, y1, rad, outline=A(26), width=4.5)
        cv.aa_round_rect(x0, y0, x1, y1, rad, fill=A(34), outline=A(205), width=1.2)
        cv.aa_round_rect(x0 + 3.5, y0 + 3.5, x1 - 3.5, y1 - 3.5, max(2.0, rad - 3.0), outline=A(62), width=0.8)
        cv.line(x0 + emp, y0 + 1.8, x1 - emp, y0 + 1.8, 0.8, A(92))
    ik = min(k, bh * 0.030)   # 字形总高 ≈ 0.60h，四周留出等距呼吸位
    if kind == 'gear': draw_gear(cv, cx, cy, accent, ik)
    else: draw_power(cv, cx, cy, accent, ik)

def draw_sat_icon(cv, cx, cy, c):
    # 卫星信号图标：圆角卫星主体 + 左右太阳能板（带栅格）+ 顶部天线；加粗到与山峰图标同视觉重量
    col = tuple(c) + (255,)
    by = cy + 1.0
    cv.aa_round_rect(cx - 4.75, by - 4.75, cx + 4.75, by + 4.75, 1.8, outline=col, width=2.0)
    cv.line(cx, by - 4.75, cx, cy - 7.2, 1.9, c)
    cv.dot(cx, cy - 8.3, 1.35, c)
    for sgn in (-1, 1):
        x0 = cx + sgn * 6.6; x1 = cx + sgn * 13.2
        l, r = min(x0, x1), max(x0, x1)
        cv.aa_round_rect(l, by - 4.2, r, by + 4.2, 1.2, outline=col, width=1.9)
        xm = (l + r) / 2.0
        cv.line(xm, by - 3.5, xm, by + 3.5, 1.2, c)
        cv.line(cx + sgn * 4.75, by, cx + sgn * 6.6, by, 2.0, c)
def draw_mount_icon(cv, cx, cy, c):
    cv.line(cx - 11, cy + 7, cx - 2, cy - 7, 2, c); cv.line(cx - 2, cy - 7, cx + 4, cy + 2, 2, c)
    cv.line(cv, cx + 4, cy + 2, cx + 8, cy - 3, 2, c) if False else None
    cv.line(cx + 4, cy + 2, cx + 8, cy - 3, 2, c); cv.line(cx + 8, cy - 3, cx + 13, cy + 7, 2, c)
    cv.line(cx - 11, cy + 7, cx + 13, cy + 7, 2, c)
def draw_stat_icon(cv, kind, cx, cy, c):
    if kind == 0:
        pts=[]
        for i in range(17):
            deg = math.radians(150 + 240*i/16.0)
            pts.append((cx + 8*math.cos(deg), cy + 1 + 8*math.sin(deg)))
        for a,b in zip(pts,pts[1:]): cv.line(a[0],a[1],b[0],b[1],1.8,c)
        cv.line(cx, cy+1, cx+4, cy-5, 1.8, c); cv.dot(cx, cy+1, 1.5, c)
    elif kind == 1:
        cv.circle(cx, cy, 8, 1.8, c); cv.line(cx, cy, cx, cy-5, 1.8, c); cv.line(cx, cy, cx+4, cy+2, 1.8, c)
    elif kind == 2:
        cv.line(cx-8, cy+6, cx, cy-7, 1.8, c); cv.line(cx, cy-7, cx+8, cy+6, 1.8, c)
        cv.line(cx-2.5, cy+6, cx, cy+2, 1.8, c); cv.line(cx+2.5, cy+6, cx, cy+2, 1.8, c)
    else:
        cv.circle(cx, cy, 8, 1.8, c); cv.poly([cx-2.5,cy-4,cx+4,cy,cx-2.5,cy+4], c)

def draw_compass(cv, L, course, fix, sk, scale_k=1.0):
    cx, cy, R = L['compCx'], L['compCy'], L['compR']; k = R / 104.0
    crs = course if fix else 0.0
    while crs < 0: crs += 360.0
    while crs >= 360.0: crs -= 360.0
    dimA = 255 if fix else 217   # 无定位整圈/刻度压暗约 15%，同地球搜索中状态
    acc = SKIN_ACCENT[sk]
    def rgba(c, a):
        return tuple(c[:3]) + (a,)
    def mix(a, b, t):
        return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))
    # 与地球同款的主题色外晕 + 1.2px 外缘（无定位收敛，不做呼吸动画）
    cv.circle(cx, cy, R + 3.0 * k, 5.5 * k, rgba(acc, 14 if fix else 6))
    cv.circle(cx, cy, R + 1.5 * k, 1.2, rgba(acc, 84 if fix else 36))
    sp = []
    for i in range(16):
        a = i * 22.5 - crs; r = (24.0 if i & 1 else 74.0) * k; rad = a * math.pi / 180
        sp += [cx + r * math.sin(rad), cy - r * math.cos(rad)]
    cv.aa_poly([(sp[i], sp[i + 1]) for i in range(0, 32, 2)], fill=rgba(SKIN_STAR[sk], dimA))
    cv.circle(cx, cy, R, 1, rgba(SKIN_RING[sk], dimA))
    cv.circle(cx, cy, R - 1, 1, rgba(SKIN_RING[sk], dimA))
    cv.circle(cx, cy, R - 7 * k, 1, rgba(SKIN_RINGIN[sk], dimA))
    # 刻度两级：45° 主刻度（90° 轴位再加长加粗）；15° 普通刻度降低不透明度
    for i in range(24):
        a = i * 15.0 - crs; rad = a * math.pi / 180
        m45 = (i % 3 == 0); m90 = (i % 6 == 0)
        r1 = R - int((12.5 if m90 else (10.5 if m45 else 6.0)) * k + 0.5); r2 = R - 2
        tw = 1.5 if m90 else (1.15 if m45 else 1.0)
        alpha = dimA if m45 else (148 if fix else 105)
        cv.line(cx + int(r1 * math.sin(rad) + 0.5), cy - int(r1 * math.cos(rad) + 0.5),
                cx + int(r2 * math.sin(rad) + 0.5), cy - int(r2 * math.cos(rad) + 0.5),
                tw, rgba(SKIN_TICK[sk], alpha))
    LBL_CN = ['北', '东', '南', '西']; LBL_CN8 = ['东北', '东南', '西南', '西北']
    for i in range(8):
        a = i * 45.0 - crs; rad = a * math.pi / 180
        # 主方位 82k / 斜方位 70k：均完整落在内环以内（斜方位两字更宽，略向内收），不与环线/刻度重叠
        r = (82.0 if i % 2 == 0 else 70.0) * k
        x = cx + int(r * math.sin(rad) + (0.5 if math.sin(rad) >= 0 else -0.5))
        y = cy - int(r * math.cos(rad) + (0.5 if math.cos(rad) >= 0 else -0.5))
        if i % 2 == 0:
            kk = i // 2; col = SKIN_YEL[sk] if kk == 0 else SKIN_CN[sk]
            cv.draw_centered('font.dat', 2, LBL_CN[kk], x, y, rgba(col, dimA))
        else:
            kk = i // 2; cv.draw_centered('font.dat', 4, LBL_CN8[kk], x, y, rgba(SKIN_EN[sk], dimA))
    # 航向指针：柔光箭头 + 1px 暗色描边 + 细尾针 + 中轴高光（与 Android/WinCE 同几何）
    acol = (232, 44, 52) if fix else SKIN_EN[sk]
    if fix:
        cv.aa_poly([(cx, cy - 64 * k), (cx - 8.5 * k, cy - 45 * k), (cx, cy - 50 * k), (cx + 8.5 * k, cy - 45 * k)], fill=rgba(acol, 52))
    cv.line(cx, cy - 50 * k, cx, cy - 32 * k, 3.4 * k, (0, 0, 0, 125 if fix else 70))
    cv.aa_poly([(cx, cy - 63.4 * k), (cx - 7.8 * k, cy - 44.4 * k), (cx, cy - 48.8 * k), (cx + 7.8 * k, cy - 44.4 * k)],
               fill=(0, 0, 0, 145 if fix else 90))
    cv.line(cx, cy - 50 * k, cx, cy - 32 * k, 2.0 * k, rgba(acol, 205 if fix else 150))
    cv.aa_poly([(cx, cy - 62 * k), (cx - 6.5 * k, cy - 45 * k), (cx, cy - 50 * k), (cx + 6.5 * k, cy - 45 * k)], fill=rgba(acol, 255))
    cv.line(cx, cy - 58 * k, cx, cy - 50 * k, 1.2 * k, (255, 255, 255, 175 if fix else 95))
    # 中心 16 方位字 + 精确角度（幽灵前导零同速度 HUD；无定位 -- / ---°）
    dir_fid = 1 if (L.get('isPortrait') and R >= 118) else 0
    fdeg = 7 if dir_fid == 1 else 8
    dir_cy = cy - 14 if dir_fid == 1 else cy - 8
    deg_cy = cy + 29 if dir_fid == 1 else cy + 16
    dir_col = mix(SKIN_ACCENT[sk], (0, 0, 0), 0.38) if sk >= 8 else SKIN_ACCENT[sk]
    idx = int((crs + 11.25) / 22.5) & 15
    if fix:
        cv.draw_centered('font.dat', dir_fid, DIR16[idx], cx, dir_cy, rgba(dir_col, 255))
    else:
        cv.draw_centered('font.dat', dir_fid, '--', cx, dir_cy, rgba(SKIN_EN[sk], 255))
    deg_val = 0
    if fix:
        deg_val = int(round(crs)) % 360
        deg_str = '%03d°' % deg_val
    else:
        deg_str = '---°'
    ghost = mix(SKIN_EN[sk], SKIN_STAR[sk], 0.62)
    af = cv.font('font.dat')
    x8 = int(round(cx * 256)) - af.width8(fdeg, deg_str) // 2
    base = af.center_base(fdeg, deg_str, deg_cy)
    for i, ch in enumerate(deg_str):
        col = ghost if ((not fix) or (i == 0 and deg_val < 100)) else SKIN_EN[sk]
        cv.draw_base8('font.dat', fdeg, ch, x8, base, rgba(col, 255))
        x8 += af.width8(fdeg, ch)

def load_earth():
    try:
        return Image.open(os.path.join(ASSETS, 'earth.png')).convert('RGBA')
    except Exception:
        return None

# 地球统一质感：8 套皮肤都做轻度去饱和（10%）+ 压暗（7%）；暖/紫/暖白再叠主题色柔光并略降饱和。
# 全部皮肤统一加 1.4px 主题色边缘光与柔和外晕；无定位时整体压暗约 15%，定位后在当前位置绘制标记。
EARTH_TINT = {
    3: (0.24, 0.85, 0.96, (224, 148, 56)),   # 琥珀橙：权重, 饱和保留, 亮度, 主题色
    5: (0.15, 0.90, 0.96, (216, 128, 255)),  # 暮光紫
    9: (0.20, 0.84, 0.96, (169, 80, 15)),    # 暖阳白（降饱和 + 暖棕柔光）
}
EARTH_COLD = (0.0, 0.90, 0.93)              # 其余皮肤：去饱和 10% + 压暗 7%
EARTH_CENTER_LAT = 25.0                     # 地球图正射投影中心（图像以亚太为中心）
EARTH_CENTER_LON = 100.0
EARTH_GLOBE_RATIO = 414.0 / 1024.0
EARTH = None
_EARTH_CACHE = {}

def earth_apply(cv, lat, lon, ex, ey, size):
    """将经纬度按正射投影投到地球位图上；不可见（背面）返回 None。"""
    R = size * EARTH_GLOBE_RATIO
    cx, cy = ex + size / 2.0, ey + size / 2.0
    lam, phi = math.radians(lat), math.radians(lon)
    lam0, phi0 = math.radians(EARTH_CENTER_LAT), math.radians(EARTH_CENTER_LON)
    dl = phi - phi0
    cosc = math.sin(lam0) * math.sin(lam) + math.cos(lam0) * math.cos(lam) * math.cos(dl)
    if cosc < 0.05:
        return None
    x = cx + R * math.cos(lam) * math.sin(dl)
    y = cy - R * (math.cos(lam0) * math.sin(lam) - math.sin(lam0) * math.cos(lam) * math.cos(dl))
    return (x, y)

def earth_for_skin(sk, size):
    key = (sk, int(size))
    if key in _EARTH_CACHE:
        return _EARTH_CACHE[key]
    base = load_earth()
    if base is None:
        return None
    im = base.resize((int(size), int(size)), Image.BICUBIC)
    import numpy as _np
    spec = EARTH_TINT.get(sk)
    if spec:
        w, sat, bright, acc = spec
    else:
        w, sat, bright = EARTH_COLD
        acc = None
    arr = _np.asarray(im.convert('RGB'), dtype=_np.float32)
    alpha = im.getchannel('A')
    gray = arr @ _np.array([0.299, 0.587, 0.114], _np.float32)
    des = gray[..., None] * (1.0 - sat) + arr * sat
    if w > 0.0 and acc is not None:
        tinted = des * (_np.array(acc, _np.float32) / 255.0)
        des = des * (1.0 - w) + tinted * w
    out = des * bright
    rgb = Image.fromarray(_np.clip(out + 0.5, 0, 255).astype(_np.uint8), 'RGB').convert('RGBA')
    rgb.putalpha(alpha)
    _EARTH_CACHE[key] = rgb
    return rgb

def draw_main_earth(cv, sk, L, fix=True, lat=30.123466, lon=120.512767):
    if L.get('isPortrait'):
        return
    ew = int(round(L.get('earthSize', 218) * cv.S))
    earth = earth_for_skin(sk, ew)
    if earth is None:
        return
    ex, ey = cv.x(L['earthX']), cv.x(L['earthY'])
    acc = SKIN_ACCENT[sk]
    ecx, ecy = ex + ew / 2.0, ey + ew / 2.0
    rad = ew * EARTH_GLOBE_RATIO
    halo = ew * 0.05
    ov = Image.new('RGBA', cv.im.size, (0, 0, 0, 0))
    od = ImageDraw.Draw(ov)
    od.ellipse([ecx - rad - halo, ecy - rad - halo, ecx + rad + halo, ecy + rad + halo], fill=acc + (20,))
    od.ellipse([ecx - rad, ecy - rad, ecx + rad, ecy + rad], outline=acc + ((92 if fix else 48),),
               width=max(1, int(round(1.4 * cv.S))))
    cv.im.alpha_composite(ov)
    cv.im.alpha_composite(earth, (ex, ey))
    ov2 = Image.new('RGBA', cv.im.size, (0, 0, 0, 0))
    od2 = ImageDraw.Draw(ov2)
    if not fix:
        # 无定位：球体压暗约 15%，与「搜索中」状态呼应
        od2.ellipse([ecx - rad, ecy - rad, ecx + rad, ecy + rad], fill=(0, 0, 0, 38))
    else:
        pt = earth_apply(cv, lat, lon, ex, ey, ew)
        if pt is not None:
            mx, my = pt
            mr = ew * 0.017
            od2.ellipse([mx - mr * 2.3, my - mr * 2.3, mx + mr * 2.3, my + mr * 2.3], fill=acc + (70,))
            od2.ellipse([mx - mr * 1.5, my - mr * 1.5, mx + mr * 1.5, my + mr * 1.5], fill=(0, 0, 0, 145))
            od2.ellipse([mx - mr * 1.15, my - mr * 1.15, mx + mr * 1.15, my + mr * 1.15], fill=(255, 255, 255, 245))
            od2.ellipse([mx - mr * 0.62, my - mr * 0.62, mx + mr * 0.62, my + mr * 0.62], fill=acc + (255,))
    cv.im.alpha_composite(ov2)

def draw_skin_button(cv, L, accent):
    cx, cy = L.get('skinCx', L['compCx']), L['skinNameCy']
    hw, hh, rad = 72, 15, 15   # 胶囊：圆角 = 高度的一半
    A = lambda a: tuple(accent) + (a,)
    if MAIN_EFFECT != 0:
        draw_main_glass_effect(cv, cx, cy, hw, hh, rad, accent)
    else:
        cv.aa_round_rect(cx - hw, cy - hh, cx + hw, cy + hh, rad, outline=A(26), width=4.5)
        cv.aa_round_rect(cx - hw, cy - hh, cx + hw, cy + hh, rad, fill=A(34), outline=A(205), width=1.2)
        cv.aa_round_rect(cx - hw + 3.5, cy - hh + 3.5, cx + hw - 3.5, cy + hh - 3.5, rad - 3, outline=A(62), width=0.8)
        cv.line(cx - hw + 22, cy - hh + 1.8, cx + hw - 22, cy - hh + 1.8, 0.8, A(92))
    cv.line(cx - hw + 18, cy - 4, cx - hw + 14, cy, 1.45, A(225))
    cv.line(cx - hw + 14, cy, cx - hw + 18, cy + 4, 1.45, A(225))
    cv.line(cx + hw - 18, cy - 4, cx + hw - 14, cy, 1.45, A(225))
    cv.line(cx + hw - 14, cy, cx + hw - 18, cy + 4, 1.45, A(225))

def draw_left_rows(cv, L, accent, lab, numcol, numdim):
    af = cv.font('font.dat')
    panel_cx = L.get('panelCx', (L['leftMargin'] + (L['speedCardX1'] - 14)) / 2.0)
    # 卫星信号行：图标(28) + 6 + 标签 + 10 + 状态组（自然数字，无前导幽灵零）
    num='9'; st='已定位'; gap8=9*256
    w_lab=af.width8(4,'卫星信号'); w_n=af.width8(7,num); w_u=af.width8(4,st)
    total8=28*256 + 6*256 + w_lab + 10*256 + w_n + gap8 + w_u
    start8=round(panel_cx*256 - total8/2)
    draw_sat_icon(cv, (start8 + 14*256)/256.0, L['satLabCy'], accent)
    lab_x8=start8 + 34*256
    cv.draw_base8('font.dat', 4, '卫星信号', lab_x8, af.center_base(4, '卫星信号', L['satLabCy']), lab)
    st_x8=lab_x8 + w_lab + 10*256
    base_st=L['satStatusBase']
    xx=st_x8
    for ch in num:
        cv.draw_base8('font.dat', 7, ch, xx, base_st, numcol)
        xx += af.width8(7, ch)
    sat_right_x8 = st_x8 + w_n + gap8 + w_u
    cv.draw_base8('font.dat', 4, st, st_x8 + w_n + gap8, base_st, lab)
    # 海拔高度行：标签与“卫星信号”左对齐；数值右对齐到单位 m 左侧固定间距；m 右缘对齐“已定位”右缘
    snum='128'; sunit='m'
    w_lab2=af.width8(4,'海拔高度'); w_snum=af.width8(7,snum); w_unit=af.width8(4,sunit); gap8=9*256
    lab2_x8=lab_x8
    draw_mount_icon(cv, (lab2_x8 - 19*256)/256.0, L['altLabCy'], accent)
    cv.draw_base8('font.dat', 4, '海拔高度', lab2_x8, af.center_base(4, '海拔高度', L['altLabCy']), lab)
    val_x8=lab2_x8 + w_lab2 + 10*256
    base=af.center_base(7, snum, L['altValCy'])
    m_x8 = sat_right_x8 - w_unit
    draw_x8 = m_x8 - gap8 - w_snum
    if draw_x8 < val_x8:
        draw_x8 = val_x8
        min_gap8 = 7*256
        if m_x8 < draw_x8 + w_snum + min_gap8: m_x8 = draw_x8 + w_snum + min_gap8
    xx=draw_x8
    for ch in snum:
        cv.draw_base8('font.dat', 7, ch, xx, base, numcol)
        xx += af.width8(7, ch)
    cv.draw_base8('font.dat', 4, sunit, m_x8, base, lab)

# 预览统一示例日期（与 WinCE 实拍/当前版本发布日一致，2026-12-24 星期四 · 农历冬月十六 冬至 · 摩羯座）
DEMO_DATE = '2026年12月24日 星期四'
DEMO_LUNAR = '农历冬月十六 冬至 · 摩羯座'

def render_main(sk=0, out='preview_main.png', target='2k', date_str=DEMO_DATE + ' · ' + DEMO_LUNAR, effect=0, fix=True):
    global EARTH, MAIN_EFFECT, CURRENT_SKIN
    MAIN_EFFECT = effect; CURRENT_SKIN = sk
    mode_name, W, H, asset_fmt = TARGETS[target]
    L = dict(LAYOUTS[mode_name])
    cv = Canvas(W, H, L['dw'], L['dh'])
    skin = Image.open(os.path.join(ASSETS, asset_fmt % (sk + 1))).convert('RGBA').resize((W, H), Image.LANCZOS)
    cv.im.alpha_composite(skin, (0, 0))
    draw_main_earth(cv, sk, L, fix=fix)
    accent=SKIN_ACCENT[sk]; lab=SKIN_LABEL[sk]; frame=SKIN_FRAME[sk]; ctext=SKIN_TEXT[sk]; spd=SKIN_SPEED_COL[sk]; spddim=SKIN_SPEED_DIM[sk]; statcol=SKIN_STAT_COL[sk]
    sep_rgb = tuple(round(frame[i] + (accent[i] - frame[i]) * 0.20) for i in range(3))
    sep_col = sep_rgb + (155 if sk >= 8 else 170,)
    # static decor
    cv.draw_centered('font.dat', 8, 'S P E E D', L['speedCenterX'], L['speedTitleY'], accent)
    cv.draw_centered('font.dat', 4, 'KM/H', L['speedCenterX'], L['speedUnitY'], accent)
    labels = ['最高时速', '平均时速', '本次里程', '行驶时间']
    for i in range(4):
        draw_stat_icon(cv, i, L['statLabelX'] - 20, L['statRows'][i], accent)
        cv.draw_left('font.dat', 3, labels[i], L['statLabelX'], L['statRows'][i], accent)
    if L.get('isPortrait'):
        stat_val_r, stat_unit_x = 330, 344
    else:
        stat_unit_x = L['statUnitX'] - 46
        stat_val_r = stat_unit_x - 14
    # top bar
    if L.get('isPortrait'):
        cv.draw_centered('font.dat', 0, DEMO_DATE, L['dw'] // 2, L['topBarCy'], SKIN_TOPBAR[sk])
        cv.draw_centered('font.dat', 4, DEMO_LUNAR, L['dw'] // 2, L['topBar2Cy'], SKIN_TOPBAR[sk])
    else:
        cv.draw_centered('font.dat', 0, date_str, L['dw'] // 2, L['topBarCy'], SKIN_TOPBAR[sk])
    # 分隔线已烘焙在皮肤底图内（严格内缩于圆角面板内），此处不再叠加绘制，避免越界/双线
    draw_left_rows(cv, L, accent, lab, spd, spddim)
    af = cv.font('font.dat')
    # speed 33
    draw_digit(cv, L['digX0'], L['digY'], L['digW'], L['digH'], L['digT'], 0, spddim)
    draw_digit(cv, L['digX0'] + L['digPitch'], L['digY'], L['digW'], L['digH'], L['digT'], 3, spd)
    draw_digit(cv, L['digX0'] + 2*L['digPitch'], L['digY'], L['digW'], L['digH'], L['digT'], 3, spd)
    # 统计模块（全平台统一）：自然数字、数值右对齐、单位固定列
    _r = L['statRows']
    cv.draw_right('font.dat', 6, '80', stat_val_r, _r[0], statcol); cv.draw_left('font.dat', 8, 'KM/H', stat_unit_x, _r[0], accent)
    cv.draw_right('font.dat', 6, '47', stat_val_r, _r[1], statcol); cv.draw_left('font.dat', 8, 'KM/H', stat_unit_x, _r[1], accent)
    cv.draw_right('font.dat', 6, '7', stat_val_r, _r[2], statcol); cv.draw_left('font.dat', 8, 'KM', stat_unit_x, _r[2], accent)
    cv.draw_right('font.dat', 6, '00:09', stat_val_r, _r[3], statcol); cv.draw_left('font.dat', 4, '时:分', stat_unit_x, _r[3], accent)
    # clock 08:12:33 辰时
    tbuf='08:12:33'; shichen='辰时'; gap8=10*256
    wC=af.width8(5,tbuf); wS=af.width8(3,shichen)
    xc8 = round(L['clockCx']*256) - (wC+gap8+wS)//2
    baseC=af.center_base(5,tbuf,L['clockCy']); baseS=af.center_base(3,shichen,L['clockCy'])
    xc=xc8
    for k,ch in enumerate(tbuf):
        cv.draw_base8('font.dat',5,ch,xc,baseC,spddim if (k==0 and tbuf[0]=='0') else spd); xc += af.width8(5,ch)
    cv.draw_base8('font.dat',3,shichen,xc8+wC+gap8,baseS,lab)
    draw_compass(cv, L, 15.0, fix, sk)
    draw_skin_button(cv, L, accent)
    cv.draw_centered('font.dat', 3, SKIN_NAMES[sk], L.get('skinCx', L['compCx']), L['skinNameCy'], accent)
    # 底部经纬度：纬度/经度分段居中，中间低亮细竖线分隔
    cfid = 3   # 经纬度统一轻量常规字重（较原横屏粗体小一档），降低视觉抢眼度
    clat = '北纬 30.123466°'; clon = '东经 120.512767°'; cgap = 28.0
    cw_lat = af.width8(cfid, clat) / 256.0; cw_lon = af.width8(cfid, clon) / 256.0
    cx0 = L['coordCx'] - (cw_lat + cw_lon + cgap) / 2.0
    ccol = SKIN_TOPBAR[sk] + (220,)
    cv.draw_centered('font.dat', cfid, clat, round(cx0 + cw_lat / 2.0), L['coordCy'], ccol)
    cv.draw_centered('font.dat', cfid, clon, round(cx0 + cw_lat + cgap + cw_lon / 2.0), L['coordCy'], ccol)
    cv.line(L['coordCx'], L['coordCy'] - 5.5, L['coordCx'], L['coordCy'] + 5.5, 1.0, tuple(SKIN_ACCENT[sk]) + (95,))
    draw_top_badge(cv, L['gearCx'], L['btnCy'], 'gear', accent, L['btnW'], L['btnH'], L['btnIcon'])
    draw_top_badge(cv, L['powerCx'], L['btnCy'], 'power', accent, L['btnW'], L['btnH'], L['btnIcon'])
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

def render_main_magic9(sk=0, out='preview_magic9.png', portrait=False):
    """荣耀 Magic9 标准版实机分辨率预览：以 19.5:9 画布渲染后缩放到 1236×2664 / 2664×1236，
    与 README 标注的设备分辨率一致（与 Android 端等比缩放后的实机观感相同）。"""
    tmp = out + '.raw.png'
    render_main(sk, tmp, 'p195' if portrait else 'phone195')
    im = Image.open(tmp).convert('RGB')
    size = (1236, 2664) if portrait else (2664, 1236)
    im.resize(size, Image.LANCZOS).save(out, optimize=True)
    try:
        os.remove(tmp)
    except OSError:
        pass
    print('saved', out, size)

# ---------------- 设置页响应式预览 ----------------
C_BG=(5,11,21); C_PANEL=(10,22,38); C_ROW=(9,19,33); C_BTN=(13,27,44); C_BTNHI=(17,42,64)
C_FRAME=(42,84,120); C_FRAME_D=(26,48,70); C_ACCENT=(0,200,219); C_ACC_DIM=(0,118,134)
C_TEXT=(232,240,248); C_SUB=(150,176,214); C_LABEL=(84,126,162); C_YEL=(244,202,64); C_GREEN=(72,208,128)
C_RED=(240,84,84); C_LINE=(24,44,64); C_TOPBAR=(7,15,28)

def glass_pill(cv, l, t, r, b, accent, fillA=34, glowA=26, borderA=205, innerA=62, hiA=92):
    """胶囊玻璃底框：三档主题效果（SETTING_EFFECT 0 标准 / 1 霓虹 / 2 哑光）；与 EntryView/WinCE 同款。"""
    rad = (b - t) / 2.0
    emp = min(22.0, max(4.0, (r - l) * 0.28))
    A = lambda a: tuple(accent) + (a,)
    eff = SETTING_EFFECT
    muted = borderA <= 140
    if eff != 0 and muted:
        eff = 0
    if eff == 1:
        cv.aa_round_rect(l, t, r, b, rad, outline=A(min(255, glowA + 12)), width=8.6)
        cv.aa_round_rect(l, t, r, b, rad, outline=A(min(255, glowA * 2 + 18)), width=4.5)
        cv.aa_round_rect(l, t, r, b, rad, fill=A(min(255, fillA + 12)), outline=A(min(255, borderA + 35)), width=1.8)
        cv.aa_round_rect(l + 3.5, t + 3.5, r - 3.5, b - 3.5, max(2.0, rad - 3.5), outline=A(min(255, innerA + 68)), width=1.0)
        cv.line(l + emp, t + 1.8, r - emp, t + 1.8, 1.4, A(min(255, hiA + 80)))
        cv.line(l + emp + 6, t + 4.2, r - emp - 6, t + 4.2, 0.7, A(min(255, hiA + 30)))
    elif eff == 2:
        cv.aa_round_rect(l, t, r, b, rad, fill=A(min(255, fillA + 26)), outline=A(min(255, min(borderA, 170))), width=1.3)
    else:
        cv.aa_round_rect(l, t, r, b, rad, outline=A(glowA), width=4.5)
        cv.aa_round_rect(l, t, r, b, rad, fill=A(fillA), outline=A(borderA), width=1.2)
        cv.aa_round_rect(l + 3.5, t + 3.5, r - 3.5, b - 3.5, max(2.0, rad - 3.5), outline=A(innerA), width=0.8)
        cv.line(l + emp, t + 1.8, r - emp, t + 1.8, 0.8, A(hiA))


def theme_effect_label(e):
    return '霓虹辉光' if e == 1 else ('极简哑光' if e == 2 else '标准玻璃')


def theme_effect_desc(e):
    return ('加强外圈辉光与描边，适合深色皮肤' if e == 1
            else ('去外发光与高光，扁平哑光更省性能' if e == 2 else '均衡：柔光 + 双层描边 + 顶部高光'))


def display_mode_label(dm):
    return 'HUD 镜像' if dm == 2 else ('开启（35%）' if dm == 1 else '标准')


def draw_opt_chip(cv, l, t, r, b, txt, active):
    if active:
        glass_pill(cv, l, t, r, b, C_ACCENT, 70, 46, 235, 92, 130)
    else:
        glass_pill(cv, l, t, r, b, C_ACCENT, 30, 22, 190, 56, 82)
    cv.draw_centered('entry_font.dat', 4, txt, (l + r) / 2.0, (t + b) / 2.0, C_ACCENT if active else C_SUB)


def draw_disp_modal(cv, dv, dh, dm_idx=0, theme=0, auto=False):
    mw = min(dv - 40, 560); mh = 350
    l = (dv - mw) // 2; t = (dh - mh) // 2; r = l + mw; b = t + mh
    ov = Image.new('RGBA', (cv.W, cv.H), (3, 7, 13, 204))
    cv.im.alpha_composite(ov)
    cv.round_box(l, t, r, b, 16, C_PANEL, C_ACCENT, 2)
    cv.draw_left('entry_font.dat', 0, '显示与主题', l + 24, t + 28, C_TEXT)
    glass_pill(cv, r - 154, t + 8, r - 12, t + 46, C_ACCENT, 34, 26, 205, 62, 92)
    cv.draw_centered('entry_font.dat', 4, '自动夜间：' + ('开' if auto else '关'), r - 83, t + 27, C_ACCENT if auto else C_SUB)
    modes = ['标准', '夜间 35%', 'HUD 镜像']
    effs = ['标准玻璃', '霓虹辉光', '极简哑光']
    mx = l + 16; mw2 = (r - l - 32 - 16) // 3
    cv.draw_left('entry_font.dat', 4, '显示模式', l + 20, t + 56, C_SUB)
    for i in range(3):
        x = mx + i * (mw2 + 8)
        draw_opt_chip(cv, x, t + 70, x + mw2, t + 112, modes[i], dm_idx == i)
    cv.draw_left('entry_font.dat', 4, '主题效果', l + 20, t + 130, C_SUB)
    pw = min(220, mw - 100); px = (dv - pw) // 2
    glass_pill(cv, px, t + 144, px + pw, t + 186, C_ACCENT, 34, 26, 205, 62, 92)
    cv.draw_centered('entry_font.dat', 4, '胶囊玻璃预览', dv / 2.0, t + 165, C_ACCENT)
    for i in range(3):
        x = mx + i * (mw2 + 8)
        draw_opt_chip(cv, x, t + 198, x + mw2, t + 240, effs[i], theme == i)
    cv.draw_centered('entry_font.dat', 4, theme_effect_desc(theme), dv / 2.0, t + 258, C_SUB)
    glass_pill(cv, l + 16, t + 270, r - 16, t + 314, C_ACCENT, 34, 26, 205, 62, 92)
    cv.draw_centered('entry_font.dat', 2, '完成', dv / 2.0, t + 292, C_TEXT)

def new_setting_canvas(target='2k'):
    mode_name, W, H = SET_MODE[target]
    L = LAYOUTS[mode_name]
    cv = Canvas(W, H, L['dw'], L['dh'])
    if target == '2k': bgname = 'entry_phone_3200.webp'
    elif target == '1.5k': bgname = 'entry_phone_2800.webp'
    elif target == 'p1080': bgname = 'entry_phone_2400.webp'
    elif target == 'wide': bgname = 'entry_wide.webp'
    elif target == 'mid': bgname = 'entry_mid.webp'
    else: bgname = 'entry_car.webp'
    bg = Image.open(os.path.join(ASSETS, bgname)).convert('RGBA').resize((W, H), Image.LANCZOS)
    cv.im.alpha_composite(bg, (0, 0))
    return cv, L

def glass_circle(cv, cx, cy, r, accent, kind=0):
    # 胶囊玻璃图标按钮（返回 / 刷新 / 搜索）：与主界面顶栏胶囊同形同光
    bw, bh = 2.0 * r + 6.0, 2.0 * r - 2.0
    glass_pill(cv, cx - bw / 2.0, cy - bh / 2.0, cx + bw / 2.0, cy + bh / 2.0, accent)
    if kind == 0:
        cv.line(cx + 7, cy, cx - 7, cy, 2.4, accent)
        cv.line(cx - 7, cy, cx, cy - 7, 2.4, accent)
        cv.line(cx - 7, cy, cx, cy + 7, 2.4, accent)
    elif kind == 1:
        cv.aa_arc(cx - 7.5, cy - 7.5, cx + 7.5, cy + 7.5, -55, 230, tuple(accent) + (255,), 2.2)
        cv.line(cx + 5.2, cy - 8.4, cx + 8.4, cy - 3.0, 2.2, accent)
        cv.line(cx + 8.4, cy - 3.0, cx + 2.6, cy - 3.4, 2.2, accent)
    else:
        cv.circle(cx - 1.5, cy - 1.5, 6.0, 2.2, accent)
        cv.line(cx + 3.2, cy + 3.2, cx + 8.2, cy + 8.2, 2.2, accent)

def compose_header(cv, L, title, refresh=False):
    dv = L['dw']
    cv.rect(0, 0, dv, 56, (8, 17, 29))
    cv.hline(0, dv, 56, C_FRAME_D)
    glass_circle(cv, 30, 28, 19, C_ACCENT, 0)
    cv.draw_left('entry_font.dat', 0, title, 62, 28, C_TEXT)
    if refresh:
        glass_circle(cv, dv - 30, 28, 19, C_ACCENT, 1)

def button(cv, l, t, r, b, txt, enabled=True):
    if enabled: glass_pill(cv, l, t, r, b, C_ACCENT)
    else: glass_pill(cv, l, t, r, b, C_SUB, 22, 10, 110, 30, 40)
    cv.draw_centered('entry_font.dat', 2, txt, (l + r) / 2.0, (t + b) / 2.0, C_TEXT if enabled else C_LABEL)

def draw_icon(cv, kind, cx, cy, c):
    """设置首页 8 个矢量图标：与 Android EntryView.iconChip/iconFolder/iconSignal/
    iconWifi/iconSim/iconStats/iconTune/iconInfo 同一几何（预览=实机，避免文档失真）。"""
    if kind == 0:  # 硬件信息：圆角芯片外框 + 内方框 + 四边各 5 根引脚
        cv.aa_round_rect(cx - 20, cy - 20, cx + 20, cy + 20, 6, outline=tuple(c) + (255,), width=2)
        cv.line(cx - 8, cy - 8, cx + 8, cy - 8, 2, c); cv.line(cx + 8, cy - 8, cx + 8, cy + 8, 2, c)
        cv.line(cx + 8, cy + 8, cx - 8, cy + 8, 2, c); cv.line(cx - 8, cy + 8, cx - 8, cy - 8, 2, c)
        for k in range(-2, 3):
            o = k * 8
            cv.line(cx + o, cy - 28, cx + o, cy - 20, 2, c); cv.line(cx + o, cy + 20, cx + o, cy + 28, 2, c)
            cv.line(cx - 28, cy + o, cx - 20, cy + o, 2, c); cv.line(cx + 20, cy + o, cx + 28, cy + o, 2, c)
    elif kind == 1:  # 文件管理：2.4px 黄色线框文件夹（与其余 7 个线框图标统一）
        cv.aa_round_rect(cx - 25, cy - 11, cx + 25, cy + 18, 5, fill=None, outline=tuple(c) + (255,), width=2.4)
        cv.line(cx - 25, cy - 11, cx - 25, cy - 19, 2.4, c)
        cv.line(cx - 25, cy - 19, cx - 11, cy - 19, 2.4, c)
        cv.line(cx - 11, cy - 19, cx - 5, cy - 11, 2.4, c)
    elif kind == 2:  # GNSS 检测：四格递增信号柱
        for k in range(4):
            x = cx - 22 + k * 12
            bh = 10 + k * 9
            cv.round_box(x, cy + 22 - bh, x + 9, cy + 22, 2, c, c, 1)
    elif kind == 3:  # WiFi 检测
        for k, rr in enumerate([10, 19, 28]):
            cv.dr.arc([cv.x(cx - rr), cv.x(cy - rr + 8), cv.x(cx + rr), cv.x(cy + rr + 8)], -132, -48,
                      fill=tuple(c) + (255,), width=max(1, int(round(3 * cv.S))))
        cv.dot(cx, cy + 6, 3.2, c)
    elif kind == 4:  # SIM 卡检测
        pts = [(cx - 18, cy - 24), (cx + 8, cy - 24), (cx + 20, cy - 12), (cx + 20, cy + 24), (cx - 18, cy + 24)]
        cv.dr.line([(cv.x(a), cv.x(b)) for a, b in pts + [pts[0]]], fill=tuple(c) + (255,), width=max(1, int(round(2.4 * cv.S))))
        cv.round_box(cx - 8, cy - 6, cx + 10, cy + 14, 2, C_BTN, c, 2)
        cv.line(cx - 8, cy + 2, cx + 10, cy + 2, 2, c); cv.line(cx + 1, cy - 6, cx + 1, cy + 14, 2, c)
    elif kind == 5:  # 统计设置：圆环仪表 + 指针 + 底部双刻度
        cv.circle(cx, cy, 23, 2.6, c)
        cv.line(cx, cy, cx - 7, cy - 9, 2.8, c)
        cv.dot(cx, cy, 3.2, c)
        cv.line(cx - 13, cy + 15, cx - 5, cy + 10, 2.2, c)
        cv.line(cx + 13, cy + 15, cx + 5, cy + 10, 2.2, c)
    elif kind == 7:  # 高级设置：三条滑杆
        for k in (-1, 0, 1):
            yy = cy + k * 14
            cv.line(cx - 23, yy, cx + 23, yy, 2, c)
            kx = cx + (-9 if k == -1 else (6 if k == 0 else -2))
            cv.dot(kx, yy, 4, c)
    else:  # 关于详情：圆环 info「i」
        cv.circle(cx, cy, 24, 2.6, c)
        cv.dot(cx, cy - 11, 3.0, c)
        cv.line(cx, cy - 3, cx, cy + 13, 3.2, c)

def draw_chevron_right(cv, cx, cy, c, half=6.5, halfw=3.6, w=1.9):
    """设置卡片右侧统一描边箭头：与左上返回箭头同笔触（替代字库字符 '>'）。"""
    cv.line(cx - halfw, cy - half, cx + halfw, cy, w, c)
    cv.line(cx + halfw, cy, cx - halfw, cy + half, w, c)

def sys_text(cv, text, x, cy, maxW, size, color, align='left', ttf=None):
    """系统矢量字体绘制（与 EntryView sysBody 一致），按逻辑坐标自动省略"""
    from PIL import ImageFont
    if ttf is None:
        ttf = '/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc'
    ft = ImageFont.truetype(ttf, max(8, int(round(size * cv.S))))
    maxPx = cv.x(maxW)
    out = text
    if ft.getlength(out) > maxPx:
        ell = '…'
        lo, hi = 0, len(out)
        while lo < hi:
            mid = (lo + hi + 1) // 2
            if ft.getlength(out[:mid]) + ft.getlength(ell) <= maxPx: lo = mid
            else: hi = mid - 1
        out = out[:lo] + ell
    xpx = cv.x(x)
    if align == 'right': xpx -= ft.getlength(out)
    elif align == 'center': xpx -= ft.getlength(out) / 2.0
    cv.dr.text((xpx, cv.x(cy)), out, font=ft, fill=tuple(color)[:3] + (255,), anchor='lm')

def _sys_font(cv, size, ttf=None):
    from PIL import ImageFont
    if ttf is None:
        ttf = '/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc'
    return ImageFont.truetype(ttf, max(8, int(round(size * cv.S))))

def sys_text_auto(cv, text, x, cy, maxW, sizes, color, align='left'):
    """长文本自动降一档字号（对应 EntryView detRow 横屏 wrap 逻辑），优先完整显示事实"""
    chosen = sizes[-1]
    for sz in sizes:
        if _sys_font(cv, sz).getlength(text) <= cv.x(maxW) + 1:
            chosen = sz
            break
    sys_text(cv, text, x, cy, maxW, chosen, color, align=align)
    return chosen

def wrap_text_lines(cv, text, maxW, size):
    """按宽度贪心折行，超过 2 行时把余下内容省略到第 2 行（对应 EntryView 关于页竖屏折行）"""
    ft = _sys_font(cv, size)
    maxPx = cv.x(maxW)
    lines, cur = [], ''
    for ch in text:
        if not cur or ft.getlength(cur + ch) <= maxPx:
            cur += ch
        else:
            lines.append(cur)
            cur = ch
    if cur: lines.append(cur)
    if len(lines) > 2:
        rest = ''.join(lines[1:])
        ell = '…'
        while rest and ft.getlength(rest + ell) > maxPx:
            rest = rest[:-1]
        lines = [lines[0], rest + ell]
    return lines

def render_settings_home(out='preview_settings_home.png', target='2k'):
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    cv.rect(0, 0, dv, 72, (8, 17, 29))
    cv.hline(0, dv, 72, C_FRAME_D)
    glass_circle(cv, 34, 36, 20, C_ACCENT, 0)
    cv.draw_left('entry_font.dat', 0, '设置', 68, 36, C_TEXT)
    cv.draw_right('entry_font.dat', 4, 'GPSSpeed · 系统与设备', dv - 24, 36, C_LABEL)
    titles = ['统计设置', 'GNSS 检测', '高级设置', '文件管理', '硬件信息', 'WiFi 检测', 'SIM 卡检测', '关于详情']
    descs = ['本次行程 · 累计统计', '定位 · NMEA · 卫星状态', '超速 · 滤波 · 校准 · 显示 · 语言',
             '浏览存储 · 文本查看 · 搜索', '系统 · SoC · 电池 · 传感器', 'WLAN · 信号 · IP · MAC',
             'SIM 状态 · 运营商 · 信号', '版本 · 功能 · 隐私说明']
    icon_kinds = [5, 2, 7, 1, 0, 3, 4, 6]
    cols = [C_GREEN, C_ACCENT, C_ACCENT, C_YEL, C_ACCENT, C_ACCENT, C_YEL, C_ACCENT]
    gapY = 10 if dh >= 500 else 8
    cardH = min(92, (dh - 72 - 12 - gapY * 3) // 4)
    total = cardH * 4 + gapY * 3
    top = 72 + max(6, (dh - 72 - total) // 2)
    cw = (dv - 60) // 2
    for i in range(8):
        col, row = i % 2, i // 2
        l = 20 + col * (cw + 20); t = top + row * (cardH + gapY); r = l + cw; b = t + cardH
        icx = l + 46; icy = (t + b) // 2; hh = b - t
        cv.aa_round_rect(l, t, r, b, 14, fill=(11, 29, 47, 255), outline=tuple(C_FRAME) + (255,), width=1)
        cv.hline(l + 18, r - 18, t + 1, (48, 166, 196), 1, 70)
        draw_icon(cv, icon_kinds[i], icx, icy, cols[i])
        cv.draw_left('entry_font.dat', 0, titles[i], l + 88, t + hh * 40 // 100, C_TEXT)
        cv.draw_left_trunc('entry_font.dat', 4, descs[i], l + 88, t + hh * 69 // 100, r - l - 108, C_SUB)
        draw_chevron_right(cv, r - 20, icy, C_FRAME)
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

def render_hw_detail(out='preview_hw.png', target='2k'):
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    compose_header(cv, L, '硬件信息', refresh=True)
    bt = dh - 62
    gapY = 7 if dh >= 500 else 4
    rowH = max(40, (bt - 20 - 68 - gapY * 5) // 6)
    colW = (dv - 40 - 16) // 2
    items = [
        ('SoC 平台', 'Qualcomm Snapdragon 8 Gen 1'), ('处理器厂商', 'Qualcomm'),
        ('CPU 型号', 'SM8450'), ('CPU 核心数', '8 核'),
        ('CPU 频率簇', '8 核（4×3.00 GHz + 4×2.40 GHz）'), ('系统主 ABI', 'arm64-v8a'),
        ('支持 ABI', 'arm64-v8a / armeabi-v7a / armeabi'), ('运行内存', '8.0 GB（已用 4.6 GB / 可用 3.4 GB）'),
        ('内部存储', '118.2 GB（可用 52.4 GB）'), ('外部存储', '24.0 GB（可用 18.1 GB）'),
        ('GPU / 图形', 'adreno · OpenGL ES 3.2'), ('已运行时间', '1 天 03:24:18')
    ]
    for i, (lab, val) in enumerate(items):
        col, row = i % 2, i // 2
        l = 20 + col * (colW + 16); r = l + colW; y = 68 + row * (rowH + gapY)
        cv.round_box(l, y, r, y + rowH, 9, C_ROW, C_FRAME_D, 1)
        cv.rect(l + 8, y + 10, l + 11, y + rowH - 10, C_ACCENT if i % 2 == 0 else C_ACC_DIM)
        cv.draw_left('entry_font.dat', 4, lab, l + 22, y + max(14, rowH * 29 // 100), C_SUB)
        sys_text(cv, val, l + 22, y + max(34, rowH * 70 // 100), r - l - 34, 21, C_TEXT)
    bw = 160 if dv >= 1000 else 140
    button(cv, 16, bt, 16 + bw, bt + 46, '上一页', True)
    button(cv, dv - 16 - bw, bt, dv - 16, bt + 46, '下一页', True)
    cv.draw_centered('entry_font.dat', 4, '第 2 / 3 页 · 共 36 项', dv / 2, bt + 23, C_SUB)
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

def row_val_x(cv, label, dv):
    lw = cv.font('entry_font.dat').width8(4, label) / 256.0
    return min(max(158, int(38 + lw + 14)), max(158, dv // 3))

def render_det_page(title, status, right, sc, labels, values, btn0, btn1, out, target='2k', accent_rows=(), btn_left=None):
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    compose_header(cv, L, title)
    cv.round_box(16, 64, dv - 16, 100, 14, C_PANEL, C_FRAME, 1)
    cv.dot(36, 82, 5, sc)
    cv.draw_left('entry_font.dat', 2, status, 50, 82, sc)
    sys_text(cv, right, dv - 32, 82, max(160, dv - 420), 17, C_SUB, align='right')
    n = len(labels)
    rh = max(24, (dh - 72 - 8 - 104 - (n - 1) * 2) // n)
    for i in range(n):
        y = 104 + i * (rh + 2); cy = y + rh / 2.0
        cv.round_box(16, y, dv - 16, y + rh, 8, C_ROW, C_FRAME_D, 1)
        cv.rect(24, y + 6, 27, y + rh - 6, C_ACCENT if i % 2 == 0 else C_ACC_DIM)
        cv.draw_left('entry_font.dat', 4, labels[i], 38, cy, C_SUB)
        vx = row_val_x(cv, labels[i], dv)
        sys_text_auto(cv, values[i], vx, cy, dv - vx - 34, (21, 17), C_ACCENT if i in accent_rows else C_TEXT)
    bt = dh - 72
    if btn_left is not None:
        gap = 8; bw = (dv - 32 - gap * 2) // 3
        for k, txt in enumerate((btn_left, btn0, btn1)):
            l = 16 + k * (bw + gap); rr = dv - 16 if k == 2 else l + bw
            button(cv, l, bt, rr, bt + 52, txt, True)
    else:
        mid = dv // 2
        button(cv, 16, bt, mid - 4, bt + 52, btn0, True)
        button(cv, mid + 4, bt, dv - 16, bt + 52, btn1, True)
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

def render_wifi_preview(out='preview_wifi.png', target='2k'):
    render_det_page('WiFi 检测', '已连接 WLAN', '-52 dBm', C_GREEN,
        ['无线状态', '网络名称', '信号质量', '频段协议', '链路速率', 'IP / 网关', 'DNS / 掩码', 'MAC / 接口', '无线能力'],
        ['已开启 · 已连接', 'GPS测速-5G', '-52 dBm · 等级 4/4 · 极佳', '5 GHz · 信道 36 · 5180 MHz · Wi-Fi 5 (802.11ac)',
         '433 Mbps（当前） · 最大 866 Mbps', '192.168.1.23 / 192.168.1.1', '192.168.1.1, 8.8.8.8 / 255.255.255.0',
         'wlan0 · A4:5E:60:12:34:56', '2.4G / 5G · 无6G · 支持直连'],
        '打开 WLAN 设置', '刷新检测', out, target)

def render_sim_preview(out='preview_sim.png', target='2k'):
    render_det_page('SIM 卡检测', 'SIM 就绪', '中国移动 · 信号等级 4/4', C_GREEN,
        ['SIM 卡状态', 'SIM 运营商', '网络注册', '网络制式', '信号强度', '移动数据', '多卡订阅', '电话类型', '硬件特性'],
        ['就绪', '中国移动 · MCC/MNC 460/00 · 国家 CN', 'CHINA MOBILE · 460/00 · CN · 非漫游',
         '数据 5G NR · 语音 4G LTE', '-78 dBm · ASU 15 · 等级 4/4', '开 · 飞行模式：关',
         '活跃订阅 2 张 · 卡1：中国移动 / 卡2：中国联通', 'GSM · SIM 已就绪',
         '硬件支持：GSM / LTE / eSIM'],
        '打开网络设置', '刷新检测', out, target)

def render_about_preview(out='preview_about.png', target='2k'):
    render_det_page('关于详情', '安卓版', 'v2.3.4 · 无联网上传', C_GREEN,
        ['应用名称', '当前版本', '应用包名', '适配平台', '界面主题', '核心功能', '隐私说明', '制作信息', 'GitHub 仓库'],
        ['GPS测速（GPSSpeed）', 'v2.3.4 · Build 35', 'io.github.hsdcy.gpsspeed',
         'Android 6.0 – 17（minSdk 23 / targetSdk 36）', '8 套主题 · 手机 16:9–21:9 横竖屏（含 720p/1.5K/2K）· 车机 16:9 / 8:3 / 5:3',
         'GPS 测速 · 统计 · 硬件/WiFi/SIM · GNSS与卫星 · 文件管理',
         '不联网、不上传；不读 IMEI/IMSI/短信/通讯录；电话权限仅读 SIM 状态/信号', 'GPS测速 · Java 原生 · 3.2× 抗锯齿字库 · 离线渲染校验',
         'https://github.com/hsdcy/GPSSpeed'],
        '刷新信息', '返回设置首页', out, target, accent_rows=(8,), btn_left='问题反馈')

def render_sat(n=24, out='preview_sat.png', target='2k', total_found=None):
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    compose_header(cv, L, '卫星状态')
    af = cv.font('entry_font.dat')
    def tw(fid, s): return (af.width8(fid, s) + 255) >> 8
    specs = [('G',5,42),('G',12,38),('G',18,34),('G',24,29),('G',31,25),('G',7,18),
             ('B',6,44),('B',9,40),('B',16,36),('B',21,31),('B',27,24),('B',41,15),
             ('R',3,39),('R',11,33),('R',14,27),('R',19,20),
             ('E',4,35),('E',9,30),('E',21,22),('E',30,12),
             ('Q',2,41),('Q',4,26),('Q',193,14),('G',29,9),
             ('G',15,37),('B',13,28),('R',8,23),('E',2,19),('G',21,11),('B',33,16),('R',5,7),('Q',1,21)]
    sats = specs[:n]
    totalFound = n if total_found is None else total_found
    def sidx(s): return {'B':1,'R':2,'E':3,'Q':4}.get(s,0)
    live = [0]*5
    for s,p,snr in sats: live[sidx(s)] += 1
    valid = n > 0

    # 与 EntryView.composeSat 同步的纵向节奏
    axisY = dh - 38
    rowH = 21 if dh <= 460 else (24 if dh <= 500 else (34 if dh >= 580 else 27))
    rowStep = rowH + 2
    rowsBottom = axisY - 30
    rowsY0 = rowsBottom - (5 * rowStep - 2)
    tableTitleCy = rowsY0 - 13
    chartTop = 106
    chartBottom = tableTitleCy - 16
    chartTitleCy = chartTop + 15
    bandCy = chartBottom - 13
    codeCy = bandCy - 15
    baseY = codeCy - 13
    maxH = max(22, min(120, baseY - chartTitleCy - 38))

    # 1) 摘要卡
    cv.round_box(16, 64, dv - 16, 100, 14, C_PANEL, C_FRAME, 1)
    cv.dot(36, 82, 5, C_GREEN if valid else C_YEL)
    bandTxt = '主搜频段 L1 1575.42 MHz'
    bandW = tw(4, bandTxt)
    cv.draw_right('entry_font.dat', 4, bandTxt, dv - 30, 82, C_LABEL)
    rightLimit = dv - 30 - bandW - 14
    x = 50
    if valid:
        cv.draw_left('entry_font.dat', 4, '实时搜到', x, 82, C_SUB); x += tw(4, '实时搜到') + 6
        num = str(totalFound)
        cv.draw_left('entry_font.dat', 0, num, x, 82, C_ACCENT); x += tw(0, num) + 5
        cv.draw_left('entry_font.dat', 4, '颗', x, 82, C_SUB); x += tw(4, '颗') + 10
    else:
        cv.draw_left('entry_font.dat', 2, '未读取到实时搜星', x, 82, C_YEL); x += tw(2, '未读取到实时搜星') + 12
    cv.draw_left_trunc('entry_font.dat', 4, '· 在轨约 136 颗（公开约值）', x, 82, max(80, rightLimit - x), C_LABEL)

    # 2) 实时搜星柱状图卡
    cv.round_box(16, chartTop, dv - 16, chartBottom, 14, C_PANEL, C_FRAME, 1)
    cv.rect(28, chartTitleCy - 8, 31, chartTitleCy + 8, C_ACCENT)
    cv.draw_left('entry_font.dat', 2, '实时搜到的卫星', 40, chartTitleCy, C_TEXT)
    helper = '显示最强 32 颗 · 柱高 = 信噪比 0~50 dB-Hz' if totalFound > 32 else '柱高 = 信噪比 0~50 dB-Hz'
    cv.draw_right('entry_font.dat', 4, helper, dv - 30, chartTitleCy, C_LABEL)
    if not valid:
        midY = (chartTitleCy + 14 + chartBottom) / 2.0
        cv.draw_centered('entry_font.dat', 3, '未获取到实时搜星数据', dv/2, midY - 10, C_SUB)
        cv.draw_centered('entry_font.dat', 4, '请打开 GPS 测速并到窗边/户外，搜到卫星后这里会并列显示代号 · 频段 · 信号强度', dv/2, midY + 20, C_LABEL)
    else:
        totalW = dv - 60
        big = n <= 18
        fCode = 2 if big else (4 if n <= 24 else 10)
        fNum = 7 if big else 8
        fBand = 4 if n <= 24 else 10
        numOff = 13 if big else 11
        cv.hline(30, dv - 30, baseY - maxH, C_LINE); cv.hline(30, dv - 30, baseY - maxH//2, C_LINE)
        cv.hline(30, dv - 30, baseY + 1, C_FRAME_D)
        gapCol = 2 if big else 4
        codes=[]; minW=[]
        for _pass in range(2):
            sumw=0; codes=[]; minW=[]
            for (s,p,snr) in sats:
                code = (f'{s}{p:02d}' if p < 100 else f'{s}{p}') if big else f'{s}{p}'
                codes.append(code)
                cp=tw(fCode,code); bp=tw(fBand,{'B':'B1','R':'G1','E':'E1'}.get(s,'L1')); np=tw(fNum,'50')
                cw=max(8,cp,bp,np)+gapCol; minW.append(cw); sumw+=cw
            if sumw <= totalW: break
            if gapCol > 1: gapCol=1; continue
            if fCode != 10 or fBand != 10: fCode=10; fBand=10; gapCol=2; continue
            break
        sumMin=sum(minW); extra=min(8,(totalW-sumMin)//n) if sumMin<totalW else 0
        used=sumMin+extra*n; x0=30+max(0,(totalW-used)//2)
        for i,(s,p,snr) in enumerate(sats):
            cw=minW[i]+extra; cx=x0+cw/2.0; x0+=cw
            bw=min(26,max(6,int(round(cw-10))))
            sc = {'B':C_YEL,'R':C_GREEN,'E':C_SUB,'Q':C_SUB}.get(s,C_ACCENT)
            sn=max(0,min(50,snr)); bh=maxH*sn//50
            if bh < 2 and sn > 0: bh = 2
            cv.rect(cx-bw/2, baseY-maxH, cx+bw/2, baseY, C_ROW)
            bar_top = baseY - bh
            if bh>0: cv.rect(cx-bw/2, bar_top, cx+bw/2, baseY, sc)
            label_half = 8 if fNum == 7 else 7
            plot_top = baseY - maxH
            if bar_top - numOff - label_half >= plot_top + 2:
                label_cy = bar_top - numOff; label_col = C_TEXT
            elif bh >= 2 * label_half + 3:
                label_cy = bar_top + label_half + 1; label_col = C_BG
            else:
                label_cy = plot_top + label_half + 2
                label_col = C_TEXT if (label_cy + label_half <= bar_top + 1) else C_BG
            cv.draw_centered('entry_font.dat', fNum, str(min(50, snr)), cx, label_cy, label_col)
            cv.draw_centered('entry_font.dat', fCode, codes[i], cx, codeCy, sc)
            cv.draw_centered('entry_font.dat', fBand, {'B':'B1','R':'G1','E':'E1'}.get(s,'L1'), cx, bandCy, C_SUB)

    # 3) 星座与频段表
    cv.rect(18, tableTitleCy - 9, 21, tableTitleCy + 9, C_ACCENT)
    cv.draw_left('entry_font.dat', 2, '星座 · 频段分布', 30, tableTitleCy, C_TEXT)
    cv.draw_right('entry_font.dat', 4, '高亮 = 车机常用主搜频段 · 搜到 = 实时', dv - 26, tableTitleCy, C_LABEL)
    names=['GPS','北斗','GLONASS','Galileo','QZSS']
    ctrys=['美国','中国','俄罗斯','欧盟','日本']
    cnts=['31 颗','48 颗','24 颗','28 颗','5 颗']
    bands=['L1 1575.42 · L2 1227.60 · L5 1176.45','B1I 1561.10 · B1C 1575.42 · B2 1176.45 · B3 1268.52',
           'L1 1602.00 · L2 1246.00','E1 1575.42 · E5 1176.45 · E6 1278.75','L1 1575.42 · L2 1227.60 · L5 1176.45']
    cols=[C_ACCENT,C_YEL,C_GREEN,C_SUB,C_SUB]
    bandMax = max(240, dv - 376)
    for i in range(5):
        y = rowsY0 + i * rowStep; cy = y + rowH / 2.0
        cv.round_box(16, y, dv - 16, y + rowH, 6, C_ROW, C_FRAME_D, 1)
        cv.draw_left('entry_font.dat', 3, names[i], 30, cy, cols[i])
        cv.draw_right('entry_font.dat', 4, ctrys[i], 186, cy, C_LABEL)
        cv.draw_right('entry_font.dat', 3, cnts[i], 248, cy, cols[i])
        cv.draw_left_trunc('entry_font.dat', 4, bands[i], 262, cy, bandMax, C_SUB)
        cv.draw_right('entry_font.dat', 4, f'搜到 {live[i]}', dv - 26, cy, cols[i] if live[i] > 0 else C_LABEL)

    # 4) 频段分布轴
    cv.hline(30, dv - 30, axisY, C_FRAME)
    ticks=['1176','1227','1269','1561','1575.42','1602']; tickf=[1176,1228,1269,1561,1575,1602]; tickup=[1,1,1,0,1,0]
    axisW = dv - 60
    for i in range(6):
        x = 30 + (tickf[i] - 1170) * axisW // 440; hi = (i == 4)
        cv.rect(x - 1, axisY - 9, x + (2 if hi else 1), axisY + 9, C_ACCENT if hi else C_FRAME)
        cv.draw_centered('entry_font.dat', 8, ticks[i], x, axisY - 18 if tickup[i] else axisY + 19, C_ACCENT if hi else C_SUB)
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

def render_gnss(out='preview_gnss.png', target='2k'):
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    compose_header(cv, L, 'GNSS 检测')
    cv.round_box(16, 64, dv - 16, 100, 14, C_PANEL, C_FRAME, 1)
    cv.dot(36, 82, 5, C_GREEN); cv.draw_left('entry_font.dat', 2, '已定位', 50, 82, C_GREEN)
    cv.draw_right('entry_font.dat', 4, '卫星 可见 24 · 参与 12    更新 0 秒前', dv - 32, 82, C_SUB)
    if L['dh'] >= 520:
        rowh = max(28, (dh - 72 - 8 - 104 - 14) // 8); btn_top = dh - 72
    else:
        rowh = max(28, (dh - 72 - 8 - 104 - 14) // 8); btn_top = dh - 72
    def ry(idx): return 104 + idx * (rowh + 2)
    def row(idx, label, val, col, fid=3, maxW=None):
        y = ry(idx); cy = y + rowh / 2.0
        vx = row_val_x(cv, label, dv)
        avail = dv - vx - 34
        mw = min(avail, max(80, (maxW or (dv - 158 - 34)) - (vx - 158)))
        cv.round_box(16, y, dv - 16, y + rowh, 8, C_ROW, C_FRAME_D, 1)
        cv.rect(24, y + 8, 27, y + rowh - 8, C_ACCENT if idx % 2 == 0 else C_ACC_DIM)
        cv.draw_left('entry_font.dat', 4, label, 38, cy, C_SUB)
        cv.draw_left_trunc('entry_font.dat', fid, val, vx, cy, mw, col)
    row(0, '定位权限', '已授权（精确位置）', C_GREEN)
    row(1, '位置服务', 'GPS 已开启', C_GREEN)
    row(2, '数据来源', '内置 GNSS · NMEA + GnssStatus', C_SUB)
    row(3, '定位状态', '已定位（3D Fix） · 可见 24 / 参与 12 颗', C_GREEN)
    y4 = ry(4); cy4 = y4 + rowh / 2.0
    cv.round_box(16, y4, dv - 16, y4 + rowh, 7, C_ROW, C_LINE, 1)
    cv.rect(24, y4 + 8, 27, y4 + rowh - 8, C_ACCENT)
    cv.draw_left('entry_font.dat', 4, '经纬度', 38, cy4, C_SUB)
    coord_vx = row_val_x(cv, '经纬度', dv)
    cv.draw_left_trunc('entry_font.dat', 3, '北纬 30.123466°   东经 120.512767°', coord_vx, cy4, max(120, dv - coord_vx - 32 - max(100, dv // 10)), C_ACCENT)
    cv.draw_right('entry_font.dat', 4, 'HDOP 1.2', dv - 32, cy4, C_SUB)
    row(5, '海拔 / 速度', '128 m   ·   33.1 km/h（显示 37）', C_TEXT)
    row(6, '航向', '15°', C_TEXT)
    row(7, '最近 NMEA', '$GNRMC,081233.00,A,3007.4080,N,12030.7660,E,17.9,15.0,211226,,,A*7C', C_SUB, 4)
    mid = dv // 2
    button(cv, 16, btn_top, mid - 4, btn_top + 52, 'NMEA 日志')
    button(cv, mid + 4, btn_top, dv - 16, btn_top + 52, '卫星状态')
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

def render_textview(out='preview_text.png', target='2k'):
    from PIL import ImageFont
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    compose_header(cv, L, '文本查看')
    ttf = '/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc'
    if not os.path.exists(ttf):
        ttf = '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
    ft = ImageFont.truetype(ttf, max(8, int(round(17 * cv.S))))
    fb = ImageFont.truetype(ttf, max(8, int(round(20 * cv.S))))
    cv.dr.text((cv.x(18), cv.x(72)), 'GPS配置说明.txt', font=fb, fill=C_ACCENT + (255,), anchor='lm')
    cv.draw_right('entry_font.dat', 4, 'UTF-8 · 1.2 KB · 38 行', dv - 18, 72, C_SUB)
    cv.hline(16, dv - 16, 88, C_FRAME_D)
    lines = ['波特率：9600', '端口：COM2', '坐标格式：度分', '速度单位：km/h', '时区：UTC+8',
             '【说明】', '1. 打开应用后请允许精确位置权限；', '2. 建议到窗边或户外等待卫星定位；',
             '3. 点击主界面左下角齿轮进入设置；', '4. 在「卫星状态」可查看搜星柱状图；', '5. 设置页支持文件浏览与文本查看。']
    for i, ln in enumerate(lines):
        cv.dr.text((cv.x(20), cv.x(104 + i * 22)), ln, font=ft, fill=C_TEXT + (255,), anchor='lm')
    bt = dh - 82; gap = 8; x0 = 16; pageW = 140
    bw = (dv - 32 - pageW - gap * 2) // 3
    for i, (txt, en) in enumerate([('上页', False), ('下页', True), ('返回列表', True)]):
        l = x0 + i * (bw + gap); button(cv, l, bt, l + bw, bt + 54, txt, en)
    cv.draw_right('entry_font.dat', 4, '第 1 / 3 页', dv - 18, bt + 27, C_SUB)
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

def render_stats_preview(out='preview_stats.png', target='2k', empty=False):
    """统计设置页：响应式仪表卡片布局（与 EntryView.composeStats / statsMetrics 同步）"""
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    compose_header(cv, L, '统计设置')
    af = cv.font('entry_font.dat')
    def tw(fid, s): return (af.width8(fid, s) + 128) >> 8
    top, bt = 64, dh - 62
    tgH = 48
    gap = 10 if dh >= 520 else 8
    avail = bt - 10 - top
    cards = max(228, avail - tgH - gap * 3)
    extra = max(0, cards - 252)
    h0 = 114 + extra * 48 // 100
    h1 = 70 + extra * 24 // 100
    h2 = max(68, cards - h0 - h1)
    y0 = top; y1 = y0 + h0 + gap; y2 = y1 + h1 + gap; y3 = y2 + h2 + gap
    innerL, innerR = 26, dv - 26
    def card(y, h, fillc=C_PANEL, framec=C_FRAME):
        cv.aa_round_rect(16, y, dv - 16, y + h, 10, fill=tuple(fillc) + (255,), outline=tuple(framec) + (255,), width=1)
    def card_title(y, title, right=None):
        cv.rect(28, y + 11, 31, y + 29, C_ACCENT)
        cv.draw_left('entry_font.dat', 0, title, 40, y + 20, C_TEXT)
        if right:
            cv.draw_right('entry_font.dat', 4, right, dv - 30, y + 20, C_SUB)
    # 1) 本次行程：4 个指标瓦片
    card(y0, h0)
    card_title(y0, '本次行程')
    area_top, area_bot = y0 + 32, y0 + h0 - 28
    tileH = max(40, min(74, area_bot - area_top))
    tt = area_top + (area_bot - area_top - tileH) // 2
    tw4 = (innerR - innerL - gap * 3) // 4
    tiles = [
        ('最高时速', '0' if empty else '68', 'KM/H', C_ACCENT),
        ('平均时速', '--' if empty else '42', 'KM/H', C_TEXT),
        ('本次里程', '0.0' if empty else '12.4', 'KM', C_TEXT),
        ('行驶时间', '00:00' if empty else '00:17', '', C_TEXT),
    ]
    for i, (lab, val, unit, col) in enumerate(tiles):
        l = innerL + i * (tw4 + gap); r = l + tw4
        cv.aa_round_rect(l, tt, r, tt + tileH, 7, fill=tuple(C_ROW) + (255,), outline=tuple(C_FRAME_D) + (255,), width=1)
        cv.rect(l + 12, tt + 10, l + 15, tt + tileH - 10, C_ACCENT if i == 0 else C_ACC_DIM)
        labCy = tt + max(13, tileH * 26 // 100)
        valCy = tt + tileH - max(17, tileH * 30 // 100)
        cv.draw_left('entry_font.dat', 4, lab, l + 22, labCy, C_SUB)
        cv.draw_left('entry_font.dat', 6, val, l + 22, valCy, col)
        if unit:
            cv.draw_left('entry_font.dat', 4, unit, l + 22 + tw(6, val) + 5, valCy, C_LABEL)
    gapLine = 'GPS 信号正常 · 无丢失记录' if empty else 'GPS 丢失 1 次 · 累计 14 秒（丢失期间已冻结里程/计时）'
    cv.draw_left('entry_font.dat', 4, gapLine, 30, y0 + h0 - 11, C_LABEL if empty else C_YEL)
    # 2) 累计统计：两个横向指标格
    card(y1, h1)
    card_title(y1, '累计统计', ('共 0 次行程' if empty else '共 3 次行程'))
    ctop, cbot = y1 + 30, y1 + h1 - 8
    ch = max(24, min(42, cbot - ctop)); ct = ctop + (cbot - ctop - ch) // 2
    cw2 = (innerR - innerL - gap) // 2
    total_cells = [('总里程', '0.0 KM' if empty else '128.6 KM'), ('总行驶时间', '00:00' if empty else '02:45')]
    for i, (lab, val) in enumerate(total_cells):
        l = innerL + i * (cw2 + gap); r = l + cw2; cy = ct + ch / 2.0
        cv.aa_round_rect(l, ct, r, ct + ch, 7, fill=tuple(C_ROW) + (255,), outline=tuple(C_FRAME_D) + (255,), width=1)
        cv.rect(l + 12, ct + 8, l + 15, ct + ch - 8, C_ACC_DIM)
        cv.draw_left('entry_font.dat', 4, lab, l + 22, cy, C_SUB)
        cv.draw_right('entry_font.dat', 6, val, r - 14, cy, C_ACCENT)
    # 3) 最近行程：三格或空状态（点按卡片切换最近 5 次）
    card(y2, h2)
    card_title(y2, '上次行程' if empty else '最近行程', None if empty else '第 1/3 次 · 点按切换')
    ctop, cbot = y2 + 30, y2 + h2 - 5
    ch = max(24, min(40, cbot - ctop)); ct = ctop + (cbot - ctop - ch) // 2
    if empty:
        cv.draw_left('entry_font.dat', 4, '暂无已归档行程（设备重启/断电后自动归档上次行程）', 30, y2 + 30 + (h2 - 30) / 2.0, C_LABEL)
    else:
        cw3 = (innerR - innerL - gap * 2) // 3
        last_cells = [('里程', '12.4 KM'), ('行驶', '00:17'), ('最高', '68 KM/H')]
        for i, (lab, val) in enumerate(last_cells):
            l = innerL + i * (cw3 + gap); r = l + cw3; cy = ct + ch / 2.0
            cv.aa_round_rect(l, ct, r, ct + ch, 7, fill=tuple(C_ROW) + (255,), outline=tuple(C_FRAME_D) + (255,), width=1)
            cv.rect(l + 12, ct + 8, l + 15, ct + ch - 8, C_ACC_DIM)
            cv.draw_left('entry_font.dat', 4, lab, l + 22, cy, C_SUB)
            cv.draw_right('entry_font.dat', 7, val, r - 14, cy, C_TEXT)
    # 4) 两个开关：停车 10 分钟自动归档 / 重启清零全部统计
    tgw = (dv - 32 - 8) // 2
    for ti, lab in enumerate(('停车 10 分钟自动归档', '重启清零全部统计')):
        l = 16 + ti * (tgw + 8); r = l + tgw
        card_x = lambda: None
        cv.aa_round_rect(l, y3, r, y3 + tgH, 10, fill=tuple(C_ROW) + (255,), outline=tuple(C_FRAME_D) + (255,), width=1)
        cv.rect(l + 12, y3 + 9, l + 15, y3 + tgH - 9, C_ACC_DIM)
        cv.draw_left('entry_font.dat', 4, lab, l + 24, y3 + tgH / 2.0, C_SUB)
        twd, thd = 46, 24; tx = r - 14 - twd; ty = y3 + (tgH - thd) // 2
        glass_pill(cv, tx, ty, tx + twd, ty + thd, C_SUB, 24, 12, 120, 34, 44)
        cv.dot(tx + 13, ty + thd / 2.0, 7, C_SUB)
        cv.draw_right('entry_font.dat', 4, '已关闭', tx - 8, y3 + tgH / 2.0, C_SUB)
    # 5) 三按钮：归档本次 / 清零本次 / 清零累计
    gapb, x0b, x3b = 6, 16, dv - 16
    wb = (x3b - x0b - gapb * 2) // 3
    for i, txt in enumerate(['归档本次', '清零本次', '清零累计']):
        l = x0b + i * (wb + gapb)
        button(cv, l, bt, l + wb, bt + 50, txt, True)
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

def render_files_preview(out='preview_files.png', target='2k'):
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    compose_header(cv, L, '文件管理')
    glass_circle(cv, dv - 30, 28, 19, C_ACCENT, 2)
    sys_text(cv, '/storage/emulated/0/Download', 18, 73, dv - 36, 21, C_ACCENT)
    gap = 8; bw = (dv - 32 - gap * 3) // 4
    chips = ['内部存储', '应用目录', '排序：名称 ↑', '隐藏：关']
    for i, txt in enumerate(chips):
        l = 16 + i * (bw + gap); r = l + bw
        glass_pill(cv, l, 86, r, 124, C_ACCENT, 30, 22, 190, 56, 82)
        cv.draw_centered('entry_font.dat', 4, txt, (l + r) / 2.0, 105, C_SUB)
    cv.draw_left('entry_font.dat', 4, '共 12 项 · 第 1/1 页', 18, 139, C_LABEL)
    cv.draw_right('entry_font.dat', 4, '点按打开 · 长按多选 · 滑动翻页 · 返回上级', dv - 20, 139, C_LABEL)
    rows = [('Download', True, ''), ('GPSSpeed', True, ''), ('config.ini', False, '1.2 KB'),
            ('nmea.log', False, '48.0 KB'), ('使用说明.md', False, '10.4 KB')]
    for i, (name, isdir, size) in enumerate(rows):
        y = 150 + i * 42; cy = y + 19
        cv.aa_round_rect(16, y, dv - 16, y + 38, 10, fill=tuple(C_ROW) + (255,), outline=tuple(C_FRAME_D) + (255,), width=1)
        if isdir:
            cv.round_box(28, cy - 7, 48, cy + 8, 3, C_YEL, C_YEL, 1); cv.rect(28, cy - 9, 40, cy - 5, C_YEL)
            draw_chevron_right(cv, dv - 30, cy, C_YEL, half=7.2, halfw=4.0)
        else:
            cv.aa_round_rect(30, cy - 10, 46, cy + 9, 3, fill=(8, 20, 32, 255), outline=tuple(C_GREEN) + (255,), width=1)
            cv.rect(35, cy - 2, 41, cy, C_GREEN); cv.rect(35, cy + 3, 41, cy + 5, C_GREEN)
            cv.draw_right('entry_font.dat', 4, size, dv - 30, cy, C_SUB)
        sys_text(cv, name, 58, cy, dv - 178, 21, C_TEXT)
    bt = dh - 80 if dh >= 520 else (372 if dh <= 450 else 370)
    bw3 = (dv - 32 - 20) // 3
    for i, txt in enumerate(['上一级', '上一页', '下一页']):
        l = 16 + i * (bw3 + 10); button(cv, l, bt, l + bw3, bt + 52, txt, i == 0)
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)


def render_adv_preview(out='preview_adv.png', target='2k', en=False, alarm='蜂鸣',
                       permille=1000, comp=0, calib=False, theme=0, disp=False, dm_idx=0, auto=False):
    global SETTING_EFFECT
    SETTING_EFFECT = theme
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    compose_header(cv, L, '高级设置')
    ap_r = dv - 10; ap_l = ap_r - 158; ap_on = (alarm != '关闭')
    au_r = ap_l - 10; au_l = au_r - 86
    cv.draw_right('entry_font.dat', 4, '点按切换', au_l - 12, 28, C_LABEL)
    if ap_on:
        glass_pill(cv, au_l, 9, au_r, 47, C_ACCENT, 34, 26, 205, 62, 92)
    else:
        glass_pill(cv, au_l, 9, au_r, 47, C_SUB, 22, 10, 110, 30, 40)
    cv.draw_centered('entry_font.dat', 4, '试听', (au_l + au_r) / 2.0, 28, C_TEXT if ap_on else C_LABEL)
    if ap_on:
        glass_pill(cv, ap_l, 9, ap_r, 47, C_ACCENT, 30, 22, 190, 56, 82)
    else:
        glass_pill(cv, ap_l, 9, ap_r, 47, C_SUB, 22, 10, 110, 30, 40)
    cv.draw_centered('entry_font.dat', 4, '报警音：' + alarm, (ap_l + ap_r) / 2.0, 28, C_ACCENT if ap_on else C_LABEL)
    areaH = (dh - 60) - 10 - 66
    gap = 8
    two = dv >= 760
    if two:
        th = max(78, min(136, (areaH - gap * 2) // 3)); rows = 3
    else:
        th = max(42, min(76, (areaH - gap * 5) // 6)); rows = 6
    total = rows * th + (rows - 1) * gap
    top = 66 + max(0, (areaH - total) // 2)
    cw = (dv - 32 - gap) // 2
    pct = f'{(permille - 1000) / 10.0:+.1f}%'
    off = f'{comp:+d} km/h'
    names = ['超速提醒', 'GPS 滤波', '速度校准', '速度单位', '显示模式', '语言 / Language']
    vals = ['关闭', '标准', pct + ' · ' + off, 'KM/H', '标准', 'English' if en else '中文']
    descs = ['关 / 30 / 40 / 50 / 60 / 70 / 80 / 100 / 120 km/h',
             '标准推荐 · 平稳更稳 · 灵敏更跟手',
             '点按打开比例 / 固定偏移校准',
             'KM/H · MPH · KNOTS 同步换算',
             '主题效果：' + theme_effect_label(theme) + ' · 点按设置',
             '中文 / English 即时切换']
    bar_cols = [C_RED, C_GREEN, C_ACCENT, C_ACCENT, C_ACCENT, C_ACCENT]
    val_cols = [C_LABEL, C_GREEN, C_ACCENT, C_ACCENT, C_ACCENT, C_ACCENT]
    for i in range(6):
        row = i // 2 if two else i; col = i % 2 if two else 0
        l = 16 + col * (cw + gap) if two else 16
        r = l + cw if two else dv - 16
        y = top + row * (th + gap); b = y + th
        off_tile = i in (0,)
        cv.round_box(l, y, r, b, 10, C_PANEL, C_FRAME, 1)
        cv.rect(l + 14, y + 14, l + 17, b - 14, C_ACC_DIM if off_tile else bar_cols[i])
        if two:
            labCy = y + max(20, th * 21 // 100)
            valCy = y + th * 50 // 100
            descCy = y + th - max(18, th * 16 // 100)
            cv.draw_left('entry_font.dat', 4, names[i], l + 28, labCy, C_SUB)
            cv.draw_left('entry_font.dat', 0, vals[i], l + 28, valCy, val_cols[i])
            cv.draw_left_trunc('entry_font.dat', 4, descs[i], l + 28, descCy, r - l - 56, C_LABEL)
        else:
            topCy = y + max(16, th * 32 // 100)
            descCy = y + th - max(12, th * 20 // 100)
            cv.draw_left('entry_font.dat', 2, names[i], l + 28, topCy, C_TEXT)
            cv.draw_right('entry_font.dat', 0, vals[i], r - 24, topCy, val_cols[i])
            cv.draw_left_trunc('entry_font.dat', 10, descs[i], l + 28, descCy, r - l - 56, C_LABEL)
    bt = dh - 60
    button(cv, 16, bt, dv - 16, bt + 48, '导出统计 CSV（本次 / 累计 / 上次行程）', True)
    if disp:
        draw_disp_modal(cv, dv, dh, dm_idx, theme, auto)
    if calib:
        mw = min(dv - 40, 560); mh = 372
        l = (dv - mw) // 2; t = (dh - mh) // 2; r = l + mw; b = t + mh
        ov = Image.new('RGBA', (cv.W, cv.H), (3, 7, 13, 204))
        cv.im.alpha_composite(ov)
        cv.round_box(l, t, r, b, 16, C_PANEL, C_ACCENT, 2)
        cv.draw_left('entry_font.dat', 0, '速度校准', l + 24, t + 28, C_TEXT)
        cv.draw_right('entry_font.dat', 4, '点按调整', r - 24, t + 28, C_LABEL)
        cv.draw_left_trunc('entry_font.dat', 4, '显示速度 = GPS 速度 × (1 + 比例) + 固定偏移', l + 24, t + 58, r - l - 48, C_SUB)
        for row in range(2):
            rl = l + 16; rr = r - 16; rt = t + 72 + row * 96; rb = rt + 88
            cv.round_box(rl, rt, rr, rb, 10, C_ROW, C_FRAME_D, 1)
            label = '比例补偿' if row == 0 else '固定偏移'
            desc = '步进 0.5% · 范围 ±10%' if row == 0 else '步进 1 km/h · 范围 ±5 km/h'
            cv.draw_left('entry_font.dat', 2, label, rl + 14, rt + 22, C_TEXT)
            cv.draw_right('entry_font.dat', 4, desc, rr - 14, rt + 22, C_LABEL)
            innerL = rl + 14; innerR = rr - 14; bw = min(112, (innerR - innerL) * 28 // 100); y = rt + 42
            mb = (innerL, y, innerL + bw, y + 36); pb = (innerR - bw, y, innerR, y + 36)
            glass_pill(cv, *mb, C_ACCENT); cv.draw_centered('entry_font.dat', 4, '-0.5%' if row == 0 else '-1 km/h', (mb[0] + mb[2]) / 2.0, y + 18, C_TEXT)
            glass_pill(cv, *pb, C_ACCENT); cv.draw_centered('entry_font.dat', 4, '+0.5%' if row == 0 else '+1 km/h', (pb[0] + pb[2]) / 2.0, y + 18, C_TEXT)
            val = pct if row == 0 else off
            cv.draw_centered('entry_font.dat', 0, val, (mb[2] + pb[0]) / 2.0, y + 18, C_ACCENT)
        fy = t + 272; mid = (l + r) // 2
        glass_pill(cv, l + 16, fy, mid - 6, fy + 48, C_ACCENT); cv.draw_centered('entry_font.dat', 2, '重置为 0', (l + 16 + mid - 6) / 2.0, fy + 24, C_TEXT)
        glass_pill(cv, mid + 6, fy, r - 16, fy + 48, C_ACCENT); cv.draw_centered('entry_font.dat', 2, '完成', (mid + 6 + r - 16) / 2.0, fy + 24, C_TEXT)
        cv.draw_left_trunc('entry_font.dat', 4, '建议先保持默认 100.0% / 0；有稳定偏差再微调', l + 24, t + 340, r - l - 48, C_SUB)
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

if __name__ == '__main__':
    outdir = sys.argv[1] if len(sys.argv) > 1 else '/home/user/android_preview'
    os.makedirs(outdir, exist_ok=True)
    render_main(0, os.path.join(outdir, '主界面_星夜蓝_2K.png'), '2k')
    render_main(3, os.path.join(outdir, '主界面_琥珀橙_1.5K.png'), '1.5k')
    render_main(0, os.path.join(outdir, '主界面_星夜蓝_手机1080P.png'), 'p1080')
    render_main(0, os.path.join(outdir, '主界面_星夜蓝_车机1080P.png'), 'car')
    render_main(9, os.path.join(outdir, '主界面_暖阳白_2K.png'), '2k')
    render_settings_home(os.path.join(outdir, '设置首页_2K.png'), '2k')
    render_settings_home(os.path.join(outdir, '设置首页_车机1080P.png'), 'car')
    render_hw_detail(os.path.join(outdir, '硬件信息_2K.png'), '2k')
    render_wifi_preview(os.path.join(outdir, 'WiFi检测_2K.png'), '2k')
    render_sim_preview(os.path.join(outdir, 'SIM卡检测_2K.png'), '2k')
    render_about_preview(os.path.join(outdir, '关于详情_2K.png'), '2k')
    render_gnss(os.path.join(outdir, 'GNSS检测_2K.png'), '2k')
    render_gnss(os.path.join(outdir, 'GNSS检测_1.5K.png'), '1.5k')
    render_sat(24, os.path.join(outdir, '在轨卫星_24颗_2K.png'), '2k')
    render_sat(32, os.path.join(outdir, '在轨卫星_32颗_2K.png'), '2k')
    render_sat(24, os.path.join(outdir, '在轨卫星_24颗_1.5K.png'), '1.5k')
    render_sat(0, os.path.join(outdir, '在轨卫星_无数据_2K.png'), '2k')
    render_textview(os.path.join(outdir, '文本查看_2K.png'), '2k')
    # 新增 1920×720（8:3）与 1024×600（128:75）预览
    render_main(0, os.path.join(outdir, '主界面_星夜蓝_1920x720.png'), 'wide')
    render_main(0, os.path.join(outdir, '主界面_星夜蓝_1024x600.png'), 'mid')
    render_settings_home(os.path.join(outdir, '设置首页_1920x720.png'), 'wide')
    render_settings_home(os.path.join(outdir, '设置首页_1024x600.png'), 'mid')
    render_about_preview(os.path.join(outdir, '关于详情_1024x600.png'), 'mid')
    render_about_preview(os.path.join(outdir, '关于详情_1920x720.png'), 'wide')
    render_gnss(os.path.join(outdir, 'GNSS检测_1920x720.png'), 'wide')
    render_gnss(os.path.join(outdir, 'GNSS检测_1024x600.png'), 'mid')
    render_sat(24, os.path.join(outdir, '在轨卫星_24颗_1920x720.png'), 'wide')
    render_sat(24, os.path.join(outdir, '在轨卫星_24颗_1024x600.png'), 'mid')
    render_hw_detail(os.path.join(outdir, '硬件信息_1024x600.png'), 'mid')
