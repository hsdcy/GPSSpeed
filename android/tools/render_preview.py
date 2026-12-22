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
        col = tuple(c) + (255,)
        def paint(d, ox, oy, ss):
            d.ellipse([(X0 - ox) * ss, (Y0 - oy) * ss, (X1 - ox) * ss, (Y1 - oy) * ss], outline=col, width=ww * ss)
        self._aa_shape(X0 - pad, Y0 - pad, X1 + pad, Y1 + pad, paint)
    def dot(self, cx, cy, r, c):
        X0, Y0, X1, Y1 = self.x(cx - r), self.x(cy - r), self.x(cx + r), self.x(cy + r)
        col = tuple(c) + (255,)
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

SKIN_ACCENT = [(0,200,219),(0,203,181),(255,72,72),(224,148,56),(88,184,92),(216,128,255),(144,166,198),(236,100,144),(0,108,196),(186,88,16)]
SKIN_ACCENT_DIM = [(0,40,44),(0,41,36),(51,14,14),(45,30,11),(18,37,18),(43,26,51),(29,33,40),(47,20,29),(165,203,235),(232,199,166)]
# 主时速及其他数字读数固定高对比中性色；幽灵位为同色系低亮中性灰，不随主题色变化
SKIN_SPEED_COL = [(242,247,255)]*8 + [(16,28,40)]*2
SKIN_SPEED_DIM = [(34,44,57)]*8 + [(206,213,221)]*2
SKIN_STAT_COL = [(212,224,239)]*8 + [(48,69,92)]*2
# 顶栏日期：按主题单独调校的高可读柔和色调
SKIN_TOPBAR = [(126,224,240),(126,230,212),(255,158,164),(247,205,146),(158,224,164),(231,180,255),(200,214,234),(255,176,198),(22,78,124),(122,66,20)]
SKIN_LABEL = [(76,117,157),(63,157,143),(181,65,69),(131,90,60),(58,134,76),(169,105,189),(104,120,143),(170,72,104),(52,88,130),(128,64,22)]
SKIN_FRAME = [(76,117,158),(64,158,143),(193,27,32),(132,91,61),(58,135,76),(170,105,191),(104,120,143),(170,72,104),(60,98,142),(138,72,26)]
SKIN_TEXT = [(238,243,249)]*7 + [(245,233,238),(16,40,68),(52,36,20)]
SKIN_TEXT_DIM = [(32,38,50),(29,41,46),(45,25,26),(39,34,31),(27,37,31),(42,30,53),(32,39,57),(36,36,52),(204,219,228),(226,218,196)]
SKIN_EN = [(182,190,202)]*6 + [(176,186,202),(206,176,188),(74,98,128),(110,86,58)]
SKIN_CN = [(202,208,218)]*6 + [(196,204,218),(224,190,202),(52,76,104),(74,54,32)]
SKIN_YEL = [(248,214,30)]*6 + [(236,206,120),(250,190,84),(170,110,0),(166,92,0)]
SKIN_STAR = [(22,27,38)]*6 + [(30,34,44),(34,24,32),(204,218,236),(232,220,198)]
SKIN_RING = [(112,118,130)]*6 + [(116,122,136),(126,110,120),(98,116,138),(128,108,82)]
SKIN_RINGIN = [(70,78,92)]*6 + [(74,80,94),(84,68,78),(158,174,194),(182,166,142)]
SKIN_TICK = [(150,157,170)]*6 + [(150,156,170),(160,144,156),(116,134,156),(132,112,88)]
SKIN_NAMES = ['星夜蓝','极光青','霓虹红','琥珀橙','萤火绿','暮光紫','月光银','玫瑰粉','晴空蓝','暖阳白']
DIR16 = ['正北','北偏东','东北','东偏北','正东','东偏南','东南','南偏东','正南','南偏西','西南','西偏南','正西','西偏北','西北','北偏西']

PHONE = dict(dw=1000, dh=450, topH=46, topBarCy=24, leftMargin=14, rightMargin=986,
    labelX=48, satLabCy=73, satStatusX=163, satStatusCy=73, satStatusBase=80,
    satLineY=96, satLineX0=14, satLineX1=312, earthX=66, earthY=127, earthSize=180,
    altLabCy=359, altLineY=338, altValCx=163, altValCy=359,
    speedCardX1=312, speedCardX2=672, speedCenterX=492, speedTitleY=74, speedUnitY=97,
    digX0=356, digY=114, digW=80, digH=104, digT=15, digPitch=96,
    statLabelX=366, statUnitX=648, statCx=500, statRows=[254,286,318,350],
    statInsetX=16, statPadY=23,
    timeHhCx=476, timeMmCx=524, timeColonCy=350,
    clockCx=838, clockCy=73, clockLineX1=672, clockLineY=96,
    compCx=838, compCy=218, compR=94, skinLineY=338, skinNameCy=358,
    coordCx=500, coordCy=424, bottomY=398, gearCx=36, powerCx=964, btnCy=24, btnW=42, btnH=34, btnCh=6.5, btnIcon=1.42)
CAR = dict(dw=960, dh=540, topH=56, topBarCy=28, leftMargin=16, rightMargin=944,
    labelX=52, satLabCy=86, satStatusX=166, satStatusCy=86, satStatusBase=93,
    satLineY=112, satLineX0=16, satLineX1=332, earthX=69, earthY=147, earthSize=196,
    altLabCy=399, altLineY=378, altValCx=166, altValCy=399,
    speedCardX1=332, speedCardX2=636, speedCenterX=484, speedTitleY=88, speedUnitY=112,
    digX0=357, digY=122, digW=74, digH=108, digT=16, digPitch=90,
    statLabelX=382, statUnitX=614, statCx=508, statRows=[278,312,346,380],
    statInsetX=12, statPadY=23,
    timeHhCx=484, timeMmCx=532, timeColonCy=380,
    clockCx=798, clockCy=86, clockLineX1=636, clockLineY=112,
    compCx=798, compCy=270, compR=102, skinLineY=404, skinNameCy=424,
    coordCx=480, coordCy=512, bottomY=484, gearCx=40, powerCx=920, btnCy=28, btnW=46, btnH=38, btnCh=7.4, btnIcon=1.48)
WIDE = dict(dw=1200, dh=450, topH=46, topBarCy=24, leftMargin=16, rightMargin=1184,
    labelX=50, satLabCy=73, satStatusX=191, satStatusCy=73, satStatusBase=80,
    satLineY=96, satLineX0=16, satLineX1=380, earthX=101, earthY=127, earthSize=180,
    altLabCy=359, altLineY=338, altValCx=191, altValCy=359,
    speedCardX1=380, speedCardX2=820, speedCenterX=600, speedTitleY=74, speedUnitY=97,
    digX0=456, digY=114, digW=80, digH=104, digT=15, digPitch=104,
    statLabelX=436, statUnitX=796, statCx=600, statRows=[254,286,318,350],
    statInsetX=16, statPadY=23,
    timeHhCx=576, timeMmCx=624, timeColonCy=350,
    clockCx=1010, clockCy=73, clockLineX1=820, clockLineY=96,
    compCx=1010, compCy=218, compR=100, skinLineY=338, skinNameCy=358,
    coordCx=600, coordCy=424, bottomY=398, gearCx=38, powerCx=1162, btnCy=24, btnW=42, btnH=34, btnCh=6.5, btnIcon=1.42)
MID = dict(dw=1024, dh=600, topH=56, topBarCy=28, leftMargin=16, rightMargin=1008,
    labelX=52, satLabCy=88, satStatusX=177, satStatusCy=88, satStatusBase=95,
    satLineY=116, satLineX0=16, satLineX1=342, earthX=67, earthY=158, earthSize=220,
    altLabCy=441, altLineY=420, altValCx=177, altValCy=441,
    speedCardX1=352, speedCardX2=672, speedCenterX=512, speedTitleY=92, speedUnitY=118,
    digX0=376, digY=136, digW=80, digH=146, digT=16, digPitch=96,
    statLabelX=402, statUnitX=650, statCx=540, statRows=[332,374,416,458],
    statInsetX=12, statPadY=24,
    timeHhCx=520, timeMmCx=560, timeColonCy=458,
    clockCx=848, clockCy=88, clockLineX1=672, clockLineY=116,
    compCx=848, compCy=288, compR=118, skinLineY=442, skinNameCy=462,
    coordCx=512, coordCy=571, bottomY=542, gearCx=40, powerCx=984, btnCy=28, btnW=46, btnH=38, btnCh=7.4, btnIcon=1.48)
LAYOUTS = {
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
    DX=[8,6,0,-6,-8,-6,0,6]; DY=[0,6,8,6,0,-6,-8,-6]
    INX=[6,4,0,-4,-6,-4,0,4]; INY=[0,4,6,4,0,-4,-6,-4]
    for i in range(8):
        cv.line(cx+INX[i]*k, cy+INY[i]*k, cx+DX[i]*k, cy+DY[i]*k, 1.85*k, c)
    cv.circle(cx, cy, 4*k, 1.85*k, c); cv.dot(cx, cy, 1.1*k, c)

def draw_power(cv, cx, cy, c, k=1.0):
    pts=[]
    for i in range(41):
        deg = 38 + (322-38)*i/40.0; rad = deg*math.pi/180
        pts.append((cx + 8*k*math.sin(rad), cy + 2*k - 8*k*math.cos(rad)))
    for a,b in zip(pts,pts[1:]): cv.line(a[0],a[1],b[0],b[1],1.85*k,c)
    cv.line(cx, cy-10*k, cx, cy+1*k, 1.85*k, c)

def draw_top_badge(cv, cx, cy, kind, accent, w, h, ch, k):
    A = lambda a: tuple(accent) + (a,)
    pts = chamfer_pts(cx, cy, w, h, ch)
    cv.aa_poly(pts, outline=A(26), width=4.5)
    cv.aa_poly(pts, fill=A(44))
    cv.aa_poly(pts, outline=A(210), width=1.5)
    p2 = chamfer_pts(cx, cy, w-8, h-8, max(2.0, ch-3.2))
    cv.aa_poly(p2, outline=A(78), width=0.9)
    # 左上 / 右下折角强调
    l=cx-w/2.0; t=cy-h/2.0; r=cx+w/2.0; b=cy+h/2.0
    cv.line(l+2, t+1.1, l+ch+1, t+1.1, 1.8, A(225))
    cv.line(l+1.1, t+2, l+1.1, t+ch+1, 1.8, A(225))
    cv.line(r-2, b-1.1, r-ch-1, b-1.1, 1.8, A(225))
    cv.line(r-1.1, b-2, r-1.1, b-ch-1, 1.8, A(225))
    if kind == 'gear': draw_gear(cv, cx, cy, accent, k)
    else: draw_power(cv, cx, cy, accent, k)

def draw_sat_icon(cv, cx, cy, c):
    cv.circle(cx, cy, 4, 1.8, c)
    cv.line(cx - 9, cy - 8, cx - 4, cy - 3, 1.8, c); cv.line(cx - 9, cy + 8, cx - 4, cy + 3, 1.8, c)
    for rr in (10, 14):
        cv.dr.arc([cv.x(cx - rr), cv.x(cy - rr), cv.x(cx + rr), cv.x(cy + rr)], 135, 225, fill=tuple(c)+(255,), width=max(1, cv.x(1)))
        cv.dr.arc([cv.x(cx - rr), cv.x(cy - rr), cv.x(cx + rr), cv.x(cy + rr)], -45, 45, fill=tuple(c)+(255,), width=max(1, cv.x(1)))
    cv.dot(cx + 7, cy - 10, 1.6, c)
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
    sp=[]
    for i in range(16):
        a = i*22.5 - crs; r = (24.0 if i & 1 else 74.0)*k; rad = a*math.pi/180
        sp += [cx + r*math.sin(rad), cy - r*math.cos(rad)]
    cv.poly(sp, SKIN_STAR[sk])
    cv.circle(cx, cy, R, 1, SKIN_RING[sk]); cv.circle(cx, cy, R-1, 1, SKIN_RING[sk]); cv.circle(cx, cy, R-7*k, 1, SKIN_RINGIN[sk])
    for i in range(24):
        a = i*15.0 - crs; rad = a*math.pi/180
        r1 = R-11*k if i % 3 == 0 else R-6*k; r2 = R-2
        cv.line(cx + int(r1*math.sin(rad)+0.5), cy - int(r1*math.cos(rad)+0.5),
                cx + int(r2*math.sin(rad)+0.5), cy - int(r2*math.cos(rad)+0.5), 1, SKIN_TICK[sk])
    LBL_CN=['北','东','南','西']; LBL_EN=['NE','SE','SW','NW']
    for i in range(8):
        a = i*45.0 - crs; rad = a*math.pi/180; r = (92 if i % 2 == 0 else 106)*k
        x = cx + int(r*math.sin(rad) + (0.5 if math.sin(rad) >= 0 else -0.5))
        y = cy - int(r*math.cos(rad) + (0.5 if math.cos(rad) >= 0 else -0.5))
        if i % 2 == 0:
            kk = i//2; col = SKIN_YEL[sk] if kk == 0 else SKIN_CN[sk]
            cv.draw_centered('font.dat', 2, LBL_CN[kk], x, y, col)
        else:
            kk = i//2; cv.draw_centered('font.dat', 8, LBL_EN[kk], x, y, SKIN_EN[sk])
    cv.poly([cx, cy-98*k, cx-8*k, cy-58*k, cx+8*k, cy-58*k], (232,44,52))
    idx = int((crs + 11.25) / 22.5) & 15
    cv.draw_centered('font.dat', 0 if L.get('isPortrait') else 1, DIR16[idx], cx, cy-6, SKIN_ACCENT[sk])

def load_earth():
    try:
        return Image.open(os.path.join(ASSETS, 'earth.png')).convert('RGBA')
    except Exception:
        return None

EARTH = None
def draw_skin_button(cv, L, accent):
    cx, cy = L.get('skinCx', L['compCx']), L['skinNameCy']
    hw, hh, rad = 72, 15, 10
    A = lambda a: tuple(accent) + (a,)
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
    panel_cx = L.get('panelCx', ((L['leftMargin'] - 4) + (L['speedCardX1'] - 8)) / 2.0)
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

def render_main(sk=0, out='preview_main.png', target='2k', date_str='2026年12月21日 星期一 · 农历冬月十三 大雪 · 射手座'):
    global EARTH
    mode_name, W, H, asset_fmt = TARGETS[target]
    L = dict(LAYOUTS[mode_name])
    cv = Canvas(W, H, L['dw'], L['dh'])
    skin = Image.open(os.path.join(ASSETS, asset_fmt % (sk + 1))).convert('RGBA').resize((W, H), Image.LANCZOS)
    cv.im.alpha_composite(skin, (0, 0))
    if EARTH is None: EARTH = load_earth()
    if EARTH is not None and not L.get('isPortrait'):
        ew = int(round(L.get('earthSize', 218) * cv.S))
        ei = EARTH.resize((ew, ew), Image.BICUBIC)
        cv.im.alpha_composite(ei, (cv.x(L['earthX']), cv.x(L['earthY'])))
    accent=SKIN_ACCENT[sk]; lab=SKIN_LABEL[sk]; frame=SKIN_FRAME[sk]; ctext=SKIN_TEXT[sk]; spd=SKIN_SPEED_COL[sk]; spddim=SKIN_SPEED_DIM[sk]; statcol=SKIN_STAT_COL[sk]
    sep_rgb = tuple(round(frame[i] + (accent[i] - frame[i]) * 0.20) for i in range(3))
    sep_col = sep_rgb + (155 if sk >= 8 else 170,)
    # static decor
    cv.draw_centered('font.dat', 8, 'S P E E D', L['speedCenterX'], L['speedTitleY'], accent)
    cv.draw_centered('font.dat', 4, 'KM/H', L['speedCenterX'], L['speedUnitY'], accent)
    labels = ['最高时速', '平均时速', '累计里程', '行驶时间']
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
        cv.draw_centered('font.dat', 0, '2026年12月21日 星期一', L['dw'] // 2, L['topBarCy'], SKIN_TOPBAR[sk])
        cv.draw_centered('font.dat', 4, '农历冬月十三 大雪 · 射手座', L['dw'] // 2, L['topBar2Cy'], SKIN_TOPBAR[sk])
    else:
        cv.draw_centered('font.dat', 0, date_str, L['dw'] // 2, L['topBarCy'], SKIN_TOPBAR[sk])
    # labels & separator lines（端点止于左右面板与速度主卡片外框连接点）
    if L.get('isPortrait'):
        sep_l0 = L['leftMargin'] - 4; sep_l1 = L['rightMargin'] + 6
        sep_r0 = sep_l0; sep_r1 = sep_l1
    else:
        sep_l0 = L['leftMargin'] - 4
        sep_l1 = L['speedCardX1'] - 8
        sep_r0 = L['speedCardX2'] + 8
        sep_r1 = L['rightMargin'] + 6
    cv.hline(sep_l0, sep_l1, L['satLineY'] + 0.5, sep_rgb, w=1.0, alpha=sep_col[3])
    cv.hline(sep_l0, sep_l1, L['altLineY'] + 0.5, sep_rgb, w=1.0, alpha=sep_col[3])
    cv.hline(sep_r0, sep_r1, L['clockLineY'] + 0.5, sep_rgb, w=1.0, alpha=sep_col[3])
    cv.hline(sep_r0, sep_r1, L['skinLineY'] + 0.5, sep_rgb, w=1.0, alpha=sep_col[3])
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
    draw_compass(cv, L, 15.0, True, sk)
    draw_skin_button(cv, L, accent)
    cv.draw_centered('font.dat', 3, SKIN_NAMES[sk], L.get('skinCx', L['compCx']), L['skinNameCy'], accent)
    cv.draw_centered('font.dat', 3 if L.get('isPortrait') else 0, '北纬 30.123466°   东经 120.512767°', L['coordCx'], L['coordCy'], SKIN_TOPBAR[sk])
    draw_top_badge(cv, L['gearCx'], L['btnCy'], 'gear', accent, L['btnW'], L['btnH'], L['btnCh'], L['btnIcon'])
    draw_top_badge(cv, L['powerCx'], L['btnCy'], 'power', accent, L['btnW'], L['btnH'], L['btnCh'], L['btnIcon'])
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

# ---------------- 设置页响应式预览 ----------------
C_BG=(5,11,21); C_PANEL=(10,22,38); C_ROW=(9,19,33); C_BTN=(13,27,44); C_BTNHI=(17,42,64)
C_FRAME=(42,84,120); C_FRAME_D=(26,48,70); C_ACCENT=(0,200,219); C_ACC_DIM=(0,118,134)
C_TEXT=(232,240,248); C_SUB=(150,176,214); C_LABEL=(84,126,162); C_YEL=(244,202,64); C_GREEN=(72,208,128)
C_RED=(240,84,84); C_LINE=(24,44,64); C_TOPBAR=(7,15,28)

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

def compose_header(cv, L, title, refresh=False):
    dv = L['dw']
    cv.rect(0, 0, dv, 56, C_TOPBAR)
    cv.round_box(12, 8, 118, 48, 9, C_BTN, C_FRAME, 1)
    cv.draw_centered('entry_font.dat', 2, '< 返回', 65, 28, C_TEXT)
    cv.draw_left('entry_font.dat', 0, title, 138, 28, C_TEXT)
    if refresh:
        cv.round_box(dv - 108, 8, dv - 12, 48, 9, C_BTN, C_FRAME, 1)
        cv.draw_centered('entry_font.dat', 2, '刷新', dv - 60, 28, C_TEXT)
    cv.hline(0, dv, 56, C_FRAME_D)

def button(cv, l, t, r, b, txt, enabled=True):
    cv.round_box(l, t, r, b, 9, C_BTN if enabled else (9, 18, 30), C_FRAME if enabled else C_FRAME_D, 1)
    cv.draw_centered('entry_font.dat', 2, txt, (l + r) / 2.0, (t + b) / 2.0, C_TEXT if enabled else C_LABEL)

def draw_icon(cv, kind, cx, cy, c):
    if kind == 0:
        cv.round_box(cx - 20, cy - 20, cx + 20, cy + 20, 6, C_BTN, c, 2)
        cv.round_box(cx - 8, cy - 8, cx + 8, cy + 8, 2, c, c, 1)
    elif kind == 1:
        cv.round_box(cx - 20, cy - 15, cx + 20, cy + 16, 4, C_BTN, c, 2)
        cv.round_box(cx - 14, cy - 21, cx + 6, cy - 10, 3, C_BTN, c, 2)
    elif kind == 2:
        for i, h in enumerate([10, 16, 22, 28]):
            cv.rect(cx - 18 + i * 10, cy + 14 - h, cx - 12 + i * 10, cy + 14, c)
    elif kind == 3:
        for k, rr in enumerate([12, 20, 28]):
            cv.dr.arc([cv.x(cx - rr), cv.x(cy - rr + 5), cv.x(cx + rr), cv.x(cy + rr + 5)], -132, -48,
                      fill=tuple(c) + (255,), width=max(1, int(round(3 * cv.S))))
        cv.dot(cx, cy + 16, 3.2, c)
    elif kind == 4:
        pts = [(cx - 18, cy - 22), (cx + 8, cy - 22), (cx + 19, cy - 11), (cx + 19, cy + 22), (cx - 18, cy + 22)]
        cv.dr.line([(cv.x(a), cv.x(b)) for a, b in pts + [pts[0]]], fill=tuple(c) + (255,), width=max(1, int(round(2.4 * cv.S))))
        cv.round_box(cx - 8, cy - 6, cx + 10, cy + 14, 2, C_BTN, c, 2)
        cv.line(cx - 8, cy + 2, cx + 10, cy + 2, 2, c); cv.line(cx + 1, cy - 6, cx + 1, cy + 14, 2, c)
    else:
        cv.circle(cx, cy, 24, 2.6, c)
        cv.dot(cx, cy - 11, 3.0, c)
        cv.line(cx, cy - 3, cx, cy + 13, 3.2, c)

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

def render_settings_home(out='preview_settings_home.png', target='2k'):
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    cv.rect(0, 0, dv, 72, C_TOPBAR)
    cv.line(43, 36, 25, 36, 2.5, C_ACCENT); cv.line(25, 36, 33, 28, 2.5, C_ACCENT); cv.line(25, 36, 33, 44, 2.5, C_ACCENT)
    cv.draw_left('entry_font.dat', 0, '设置', 62, 36, C_TEXT)
    cv.hline(0, dv, 72, C_FRAME_D)
    titles = ['硬件信息', '文件管理', 'GNSS 检测', 'WiFi 检测', 'SIM 卡检测', '统计设置', '关于详情']
    descs = ['系统 · SoC · 电池 · 传感器', '浏览存储 · 文本查看 · 排序', '定位 · NMEA · 在轨卫星',
             'WLAN · 信号 · IP · MAC', 'SIM 状态 · 运营商 · 信号', '断电清零 · 累计统计', '版本 · 功能 · 隐私说明']
    gapY = 10 if dh >= 500 else 8
    cardH = min(104, (dh - 72 - gapY * 3 - 14) // 4)
    total = cardH * 4 + gapY * 3
    top = 72 + max(6, (dh - 72 - total) // 2)
    cw = (dv - 60) // 2
    for i in range(7):
        col, row = i % 2, i // 2
        l = 20 + col * (cw + 20); t = top + row * (cardH + gapY); r = l + cw; b = t + cardH
        icx = l + 56; icy = (t + b) // 2
        cv.round_box(l, t, r, b, 14, C_BTN, C_FRAME, 1)
        draw_icon(cv, i if i < 6 else 5, icx, icy, [C_ACCENT, C_YEL, C_GREEN, C_ACCENT, C_YEL, C_GREEN, C_ACCENT][i])
        cv.draw_left('entry_font.dat', 0, titles[i], l + 106, t + cardH * 40 // 100, C_TEXT)
        cv.draw_left_trunc('entry_font.dat', 4, descs[i], l + 106, t + cardH * 69 // 100, r - l - 132, C_SUB)
        cv.draw_right('entry_font.dat', 2, '>', r - 18, icy, C_FRAME)
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

def render_hw_detail(out='preview_hw.png', target='2k'):
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    compose_header(cv, L, '硬件信息', refresh=True)
    bt = dh - 60
    gapY = 7 if dh >= 500 else 4
    rowH = max(40, (bt - 6 - 68 - gapY * 5) // 6)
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
        cv.draw_left('entry_font.dat', 4, lab, l + 22, y + max(14, rowH * 29 // 100), C_LABEL)
        sys_text(cv, val, l + 22, y + max(34, rowH * 70 // 100), r - l - 34, 21, C_TEXT)
    bw = 160 if dv >= 1000 else 140
    button(cv, 16, bt, 16 + bw, bt + 46, '上一页', True)
    button(cv, dv - 16 - bw, bt, dv - 16, bt + 46, '下一页', True)
    cv.draw_centered('entry_font.dat', 4, '第 2 / 3 页 · 共 36 项', dv / 2, bt + 23, C_SUB)
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

def render_det_page(title, status, right, sc, labels, values, btn0, btn1, out, target='2k', accent_rows=()):
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    compose_header(cv, L, title)
    cv.round_box(16, 64, dv - 16, 100, 9, C_PANEL, C_FRAME_D, 1)
    cv.dot(36, 82, 5, sc)
    cv.draw_left('entry_font.dat', 2, status, 50, 82, sc)
    sys_text(cv, right, dv - 32, 82, max(160, dv - 420), 17, C_SUB, align='right')
    n = len(labels)
    rh = max(24, (dh - 72 - 8 - 104 - (n - 1) * 2) // n)
    for i in range(n):
        y = 104 + i * (rh + 2); cy = y + rh / 2.0
        cv.round_box(16, y, dv - 16, y + rh, 7, C_ROW, C_LINE, 1)
        cv.rect(24, y + 6, 27, y + rh - 6, C_ACCENT if i % 2 == 0 else C_ACC_DIM)
        cv.draw_left('entry_font.dat', 4, labels[i], 38, cy, C_SUB)
        sys_text(cv, values[i], 158, cy, dv - 158 - 34, 21, C_ACCENT if i in accent_rows else C_TEXT)
    bt = dh - 72; mid = dv // 2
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
    render_det_page('关于详情', '安卓兼容版', 'v2.1 · 无联网上传', C_GREEN,
        ['应用名称', '当前版本', '应用包名', '适配平台', '界面主题', '核心功能', '隐私说明', '制作信息', 'GitHub 仓库'],
        ['GPS测速（GPSSpeed）', 'v2.1 · Build 21', 'io.github.hsdcy.gpsspeed',
         'Android 6.0 – 17（minSdk 23 / targetSdk 36）', '10 套主题 · 手机 16:9–21:9 横竖屏（含 720p/1.5K/2K）· 车机 16:9 / 8:3 / 5:3',
         'GPS 测速 · 统计记录 · 硬件/WiFi/SIM 检测 · GNSS/在轨卫星 · 文件管理',
         '所有检测均在本机完成，不联网、不上传，不读取 IMEI/短信/通讯录', 'GPS测速 · Java 原生 · 3.2× 抗锯齿字库 · 离线渲染校验',
         'https://github.com/hsdcy/GPSSpeed'],
        '刷新信息', '返回设置首页', out, target, accent_rows=(8,))

def render_sat(n=24, out='preview_sat.png', target='2k'):
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    compose_header(cv, L, '在轨卫星')
    specs = [('G',5,42),('G',12,38),('G',18,34),('G',24,29),('G',31,25),('G',7,18),
             ('B',6,44),('B',9,40),('B',16,36),('B',21,31),('B',27,24),('B',41,15),
             ('R',3,39),('R',11,33),('R',14,27),('R',19,20),
             ('E',4,35),('E',9,30),('E',21,22),('E',30,12),
             ('Q',2,41),('Q',4,26),('Q',193,14),('G',29,9),
             ('G',15,37),('B',13,28),('R',8,23),('E',2,19),('G',21,11),('B',33,16),('R',5,7),('Q',1,21)]
    sats = specs[:n]
    def sidx(s): return {'B':1,'R':2,'E':3,'Q':4}.get(s,0)
    live = [0]*5
    for s,p,snr in sats: live[sidx(s)] += 1
    if n > 0:
        cv.draw_left('entry_font.dat', 4, f'在轨约 136 颗（公开约值） · 实时搜到 {n} 颗' + ('（显示信号最强 32 颗）' if n > 32 else ''), 18, 70, C_SUB)
    else:
        cv.draw_left('entry_font.dat', 4, '在轨约 136 颗（公开约值） · 未读取到实时搜星', 18, 70, C_SUB)
    cv.draw_right('entry_font.dat', 4, '主搜频段 L1 1575.42 MHz', dv - 18, 70, C_LABEL)
    cv.draw_left('entry_font.dat', 2, '搜到的卫星（代号 · 频段 · 信号强度）', 18, 92, C_ACCENT)
    cv.draw_right('entry_font.dat', 4, '柱高 = 信噪比 0~50 dB-Hz', dv - 18, 94, C_LABEL)
    totalW = dv - 32
    compact = L['dh'] <= 450
    tall = L['dh'] >= 580
    if n == 0:
        cv.round_box(16, 106, dv - 16, 228 if compact else (272 if tall else 240), 10, C_PANEL, C_FRAME_D, 1)
        cv.draw_centered('entry_font.dat', 3, '未获取到实时搜星数据', dv/2, 144 if compact else (172 if tall else 152), C_SUB)
        cv.draw_centered('entry_font.dat', 4, '请打开 GPS 测速并到窗边/户外，搜到卫星后这里会并列显示代号 · 频段 · 信号强度', dv/2, 186 if compact else (226 if tall else 198), C_LABEL)
    else:
        baseY=236 if tall else (182 if compact else 198); maxH=76 if tall else (46 if compact else 52); big = n <= 18
        fCode = 2 if big else (4 if n <= 24 else 10)
        fNum = 7 if big else 8
        fBand = 4 if n <= 24 else 10
        numOff = 13 if big else 11
        codeCy = baseY + ((12 if big else 10) if (compact or tall) else (13 if big else 11))
        bandCy = baseY + (28 if tall else ((31 if big else (30 if n <= 24 else 29)) if compact else (34 if big else (30 if n <= 24 else 29))))
        cv.hline(14, dv - 14, baseY - maxH, C_LINE); cv.hline(14, dv - 14, baseY - maxH//2, C_LINE)
        cv.hline(14, dv - 14, baseY + 1, C_FRAME_D)
        af = cv.font('entry_font.dat'); gapCol = 2 if big else 4
        codes=[]; minW=[]
        for _pass in range(2):
            sumw=0; codes=[]; minW=[]
            for (s,p,snr) in sats:
                code = (f'{s}{p:02d}' if p < 100 else f'{s}{p}') if big else f'{s}{p}'
                codes.append(code)
                cp=(af.width8(fCode,code)+255)>>8; bp=(af.width8(fBand,{'B':'B1','R':'G1','E':'E1'}.get(s,'L1'))+255)>>8
                np=(af.width8(fNum,'50')+255)>>8
                cw=max(8,cp,bp,np)+gapCol; minW.append(cw); sumw+=cw
            if sumw <= totalW: break
            if gapCol > 1: gapCol=1; continue
            if fCode != 10 or fBand != 10: fCode=10; fBand=10; gapCol=2; continue
            break
        sumMin=sum(minW); extra=min(8,(totalW-sumMin)//n) if sumMin<totalW else 0
        used=sumMin+extra*n; x0=16+max(0,(totalW-used)//2)
        for i,(s,p,snr) in enumerate(sats):
            cw=minW[i]+extra; cx=x0+cw/2.0; x0+=cw
            bw=min(26,max(6,int(round(cw-10))))
            sc = {'B':C_YEL,'R':C_GREEN,'E':C_SUB,'Q':C_SUB}.get(s,C_ACCENT)
            sn=max(0,min(50,snr)); bh=maxH*sn//50
            cv.rect(cx-bw/2, baseY-maxH, cx+bw/2, baseY, C_ROW)
            if bh>0: cv.rect(cx-bw/2, baseY-bh, cx+bw/2, baseY, sc)
            cv.draw_centered('entry_font.dat', fNum, str(snr), cx, baseY-bh-numOff, C_TEXT)
            cv.draw_centered('entry_font.dat', fCode, codes[i], cx, codeCy, sc)
            cv.draw_centered('entry_font.dat', fBand, {'B':'B1','R':'G1','E':'E1'}.get(s,'L1'), cx, bandCy, C_SUB)
    names=['GPS 美国','北斗 中国','GLONASS 俄','Galileo 欧','QZSS 日']
    cnts=['31 颗','48 颗','24 颗','28 颗','5 颗']
    bands=['L1 1575.42 · L2 1227.60 · L5 1176.45','B1I 1561.10 · B1C 1575.42 · B2 1176.45 · B3 1268.52',
           'L1 1602.00 · L2 1246.00','E1 1575.42 · E5 1176.45 · E6 1278.75','L1 1575.42 · L2 1227.60 · L5 1176.45']
    cols=[C_ACCENT,C_YEL,C_GREEN,C_SUB,C_SUB]
    if L['dh'] <= 450:
        ttY, ry0, rstep, rh = 242, 256, 22, 21
        axisY, ttop, tbot, upCy, dnCy = 396, 388, 406, 378, 416
    elif L['dh'] >= 580:
        ttY, ry0, rstep, rh = 292, 306, 36, 32
        axisY, ttop, tbot, upCy, dnCy = 528, 517, 537, 505, 550
    else:
        ttY, ry0, rstep, rh = 254, 268, 27, 25
        axisY, ttop, tbot, upCy, dnCy = 436, 427, 445, 415, 457
    cv.draw_left('entry_font.dat', 3, '在轨卫星（公开约值）', 18, ttY, C_LABEL)
    cv.draw_right('entry_font.dat', 4, '高亮 = 车机常用主搜频段 · 搜到 = 实时', dv - 18, ttY + 2, C_LABEL)
    bandMax = max(260, dv - 354)
    for i in range(5):
        y = ry0 + i * rstep; cy = y + rh / 2.0
        cv.round_box(16, y, dv - 16, y + rh, 6, C_ROW, C_LINE, 1)
        cv.draw_left('entry_font.dat', 3, names[i], 30, cy, cols[i])
        cv.draw_right('entry_font.dat', 3, cnts[i], 226, cy, cols[i])
        cv.draw_left_trunc('entry_font.dat', 4, bands[i], 240, cy, bandMax, C_SUB)
        cv.draw_right('entry_font.dat', 4, f'搜到 {live[i]}', dv - 26, cy, cols[i] if live[i] > 0 else C_LABEL)
    cv.hline(40, dv - 40, axisY, C_FRAME)
    ticks=['1176','1227','1269','1561','1575.42','1602']; tickf=[1176,1228,1269,1561,1575,1602]; tickup=[1,1,1,0,1,0]
    for i in range(6):
        x = 40 + (tickf[i] - 1170) * (dv - 80) // 440; hi = (i == 4)
        cv.rect(x - 1, ttop, x + (2 if hi else 1), tbot, C_ACCENT if hi else C_FRAME)
        cv.draw_centered('entry_font.dat', 8, ticks[i], x, upCy if tickup[i] else dnCy, C_ACCENT if hi else C_SUB)
    cv.im.convert('RGB').save(out, optimize=True); print('saved', out, cv.im.size)

def render_gnss(out='preview_gnss.png', target='2k'):
    cv, L = new_setting_canvas(target); dv, dh = L['dw'], L['dh']
    compose_header(cv, L, 'GNSS 检测')
    cv.round_box(16, 64, dv - 16, 100, 9, C_PANEL, C_FRAME_D, 1)
    cv.dot(36, 82, 5, C_GREEN); cv.draw_left('entry_font.dat', 2, '已定位', 50, 82, C_GREEN)
    cv.draw_right('entry_font.dat', 4, '卫星 可见 24 · 参与 12    更新 0 秒前', dv - 32, 82, C_SUB)
    if L['dh'] >= 520:
        rowh = max(28, (dh - 72 - 8 - 104 - 14) // 8); btn_top = dh - 72
    else:
        rowh = max(28, (dh - 72 - 8 - 104 - 14) // 8); btn_top = dh - 72
    def ry(idx): return 104 + idx * (rowh + 2)
    def row(idx, label, val, col, fid=3, maxW=None):
        y = ry(idx); cy = y + rowh / 2.0
        cv.round_box(16, y, dv - 16, y + rowh, 7, C_ROW, C_LINE, 1)
        cv.rect(24, y + 8, 27, y + rowh - 8, C_ACCENT if idx % 2 == 0 else C_ACC_DIM)
        cv.draw_left('entry_font.dat', 4, label, 38, cy, C_SUB)
        cv.draw_left_trunc('entry_font.dat', fid, val, 158, cy, maxW or (dv - 158 - 34), col)
    row(0, '定位权限', '已授权（精确位置）', C_GREEN)
    row(1, '位置服务', 'GPS 已开启', C_GREEN)
    row(2, '数据来源', '内置 GNSS · NMEA + GnssStatus', C_SUB)
    row(3, '定位状态', '已定位（3D Fix） · 可见 24 / 参与 12 颗', C_GREEN)
    y4 = ry(4); cy4 = y4 + rowh / 2.0
    cv.round_box(16, y4, dv - 16, y4 + rowh, 7, C_ROW, C_LINE, 1)
    cv.rect(24, y4 + 8, 27, y4 + rowh - 8, C_ACCENT)
    cv.draw_left('entry_font.dat', 4, '经纬度', 38, cy4, C_SUB)
    cv.draw_left_trunc('entry_font.dat', 3, '北纬 30.123466°   东经 120.512767°', 158, cy4, max(220, dv - 158 - 32 - 120), C_ACCENT)
    cv.draw_right('entry_font.dat', 4, 'HDOP 1.2', dv - 32, cy4, C_SUB)
    row(5, '海拔 / 速度', '128 m   ·   33.1 km/h（显示 37）', C_TEXT)
    row(6, '航向', '15°', C_TEXT)
    row(7, '最近 NMEA', '$GNRMC,081233.00,A,3007.4080,N,12030.7660,E,17.9,15.0,211226,,,A*7C', C_SUB, 4)
    mid = dv // 2
    button(cv, 16, btn_top, mid - 4, btn_top + 52, 'NMEA 日志')
    button(cv, mid + 4, btn_top, dv - 16, btn_top + 52, '在轨卫星')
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
             '3. 点击主界面左下角齿轮进入设置；', '4. 在「在轨卫星」可查看搜星柱状图；', '5. 设置页支持文件浏览与文本查看。']
    for i, ln in enumerate(lines):
        cv.dr.text((cv.x(20), cv.x(104 + i * 22)), ln, font=ft, fill=C_TEXT + (255,), anchor='lm')
    bt = dh - 82; gap = 8; x0 = 16; pageW = 140
    bw = (dv - 32 - pageW - gap * 2) // 3
    for i, (txt, en) in enumerate([('上页', False), ('下页', True), ('返回列表', True)]):
        l = x0 + i * (bw + gap); button(cv, l, bt, l + bw, bt + 54, txt, en)
    cv.draw_right('entry_font.dat', 4, '第 1 / 3 页', dv - 18, bt + 27, C_SUB)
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