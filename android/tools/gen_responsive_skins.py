#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""生成 Android 响应式背景套图：手机 2K/1.5K/1080p（20:9）与车机 1080p（16:9）。
布局坐标与 MainView.setupLayout() 完全一致；背景只绘制渐变/光效/面板/线框/主题装饰，
不烘焙任何文字，所有文字与动态图标由 Java 以矢量/抗锯齿字库直接绘制，保证任意分辨率清晰。
"""
import math, os, random, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "app", "src", "main", "assets")
os.makedirs(OUT, exist_ok=True)

SKIN_NAMES = ["星夜蓝","极光青","霓虹红","琥珀橙","萤火绿","暮光紫","月光银","玫瑰粉","晴空蓝","暖阳白"]
SKIN_ACCENT = ["00C8DB","00CBB5","FF4848","E09438","58B85C","D880FF","90A6C6","EC6490","006CC4","BA5810"]
SKIN_LABEL = ["4C759D","3F9D8F","B54145","835A3C","3A864C","A969BD","68788F","AA4868","345882","804016"]
SKIN_FRAME = ["4C759E","409E8F","C11B20","845B3D","3A874C","AA69BF","68788F","AA4868","3C628E","8A481A"]
SKIN_TEXT = ["EEF3F9","EEF3F9","EEF3F9","EEF3F9","EEF3F9","EEF3F9","EEF3F9","F5E9EE","102844","342414"]

def hx(s):
    s = s.lstrip('#')
    return (int(s[0:2],16), int(s[2:4],16), int(s[4:6],16))

# 各主题：底色渐变(顶/中/底)、光晕(色,强度)、面板色、面板透明度、高光(浅色主题=True)
THEMES = [
    # 1 星夜蓝
    dict(top=(4,10,24), mid=(6,18,36), bot=(3,8,18), glows=[((0,120,200),0.32),((0,200,219),0.16)], panel=(7,18,34), palpha=155, light=False, pat="stars"),
    # 2 极光青
    dict(top=(3,15,17), mid=(5,28,30), bot=(2,10,12), glows=[((0,203,181),0.28),((46,120,190),0.18)], panel=(5,24,27), palpha=150, light=False, pat="aurora"),
    # 3 霓虹红
    dict(top=(13,4,6), mid=(27,7,10), bot=(8,3,4), glows=[((255,72,72),0.26),((170,20,30),0.18)], panel=(24,7,10), palpha=150, light=False, pat="neon"),
    # 4 琥珀橙
    dict(top=(18,10,4), mid=(37,21,7), bot=(12,6,2), glows=[((224,148,56),0.28),((150,70,10),0.18)], panel=(30,17,7), palpha=150, light=False, pat="amber"),
    # 5 萤火绿
    dict(top=(5,13,7), mid=(10,29,15), bot=(3,9,5), glows=[((88,184,92),0.24),((30,110,70),0.20)], panel=(8,24,13), palpha=150, light=False, pat="firefly"),
    # 6 暮光紫
    dict(top=(10,5,21), mid=(25,12,46), bot=(7,4,15), glows=[((216,128,255),0.26),((104,50,180),0.22)], panel=(20,10,38), palpha=155, light=False, pat="nebula"),
    # 7 月光银
    dict(top=(11,14,20), mid=(23,29,40), bot=(8,10,15), glows=[((144,166,198),0.26),((80,105,145),0.16)], panel=(18,23,33), palpha=165, light=False, pat="moon"),
    # 8 玫瑰粉
    dict(top=(21,7,13), mid=(42,14,27), bot=(13,5,9), glows=[((236,100,144),0.26),((160,40,90),0.16)], panel=(32,11,21), palpha=155, light=False, pat="rose"),
    # 9 晴空蓝（日间）
    dict(top=(236,247,255), mid=(211,235,252), bot=(176,214,243), glows=[((255,255,255),0.55),((120,190,240),0.22)], panel=(255,255,255), palpha=168, light=True, pat="clouds"),
    # 10 暖阳白（日间）
    dict(top=(255,248,235), mid=(250,236,210), bot=(238,217,182), glows=[((255,252,235),0.60),((244,190,110),0.25)], panel=(255,252,244), palpha=172, light=True, pat="sun"),
]

MODES = {
    # 20:9 手机：3200×1440 / 2800×1260 / 2400×1080；底栏 398..450 居中 424
    "phone": dict(dw=1000, dh=450, topH=46, topBarCy=24, leftMargin=14, rightMargin=986,
        labelX=48, satLabCy=73, satStatusX=163, satStatusCy=73, satStatusBase=80,
        satLineY=96, satLineX0=14, satLineX1=312, earthX=66, earthY=127, earthSize=180,
        altLabCy=359, altLineY=338, altValCx=163, altValCy=359,
        speedCardX1=312, speedCardX2=672, speedCenterX=492, speedTitleY=74, speedUnitY=97,
        digX0=356, digY=114, digW=80, digH=104, digT=15, digPitch=96,
        statLabelX=366, statUnitX=648, statCx=500, statRows=[254,286,318,350],
        statInsetX=16, statPadY=23,
        timeHh=476, timeMm=524, timeColonCy=350,
        clockCx=838, clockCy=73, clockLineX1=672, clockLineY=96,
        compCx=838, compCy=218, compR=94, skinLineY=338, skinNameCy=358,
        coordCx=500, coordCy=424, bottomY=398, bottomCy=424, gearCx=58, powerCx=942),
    # 16:9：1920×1080 车机；底栏 484..540 居中 512
    "car": dict(dw=960, dh=540, topH=56, topBarCy=28, leftMargin=16, rightMargin=944,
        labelX=52, satLabCy=86, satStatusX=166, satStatusCy=86, satStatusBase=93,
        satLineY=112, satLineX0=16, satLineX1=332, earthX=69, earthY=147, earthSize=196,
        altLabCy=399, altLineY=378, altValCx=166, altValCy=399,
        speedCardX1=332, speedCardX2=636, speedCenterX=484, speedTitleY=88, speedUnitY=112,
        digX0=357, digY=122, digW=74, digH=108, digT=16, digPitch=90,
        statLabelX=382, statUnitX=614, statCx=508, statRows=[278,312,346,380],
        statInsetX=12, statPadY=23,
        timeHh=484, timeMm=532, timeColonCy=380,
        clockCx=798, clockCy=86, clockLineX1=636, clockLineY=112,
        compCx=798, compCy=270, compR=102, skinLineY=404, skinNameCy=424,
        coordCx=480, coordCy=512, bottomY=484, bottomCy=512, gearCx=70, powerCx=890),
    # 8:3 超宽：1920×720（1200×450 × 1.6，与手机版同高便于设置页复用）；底栏 398..450 居中 424
    "wide": dict(dw=1200, dh=450, topH=46, topBarCy=24, leftMargin=16, rightMargin=1184,
        labelX=50, satLabCy=73, satStatusX=191, satStatusCy=73, satStatusBase=80,
        satLineY=96, satLineX0=16, satLineX1=380, earthX=101, earthY=127, earthSize=180,
        altLabCy=359, altLineY=338, altValCx=191, altValCy=359,
        speedCardX1=380, speedCardX2=820, speedCenterX=600, speedTitleY=74, speedUnitY=97,
        digX0=456, digY=114, digW=80, digH=104, digT=15, digPitch=104,
        statLabelX=436, statUnitX=796, statCx=600, statRows=[254,286,318,350],
        statInsetX=16, statPadY=23,
        timeHh=576, timeMm=624, timeColonCy=350,
        clockCx=1010, clockCy=73, clockLineX1=820, clockLineY=96,
        compCx=1010, compCy=218, compR=100, skinLineY=338, skinNameCy=358,
        coordCx=600, coordCy=424, bottomY=398, bottomCy=424, gearCx=60, powerCx=1140),
    # 128:75：1024×600；底栏 542..600 居中 571
    "mid": dict(dw=1024, dh=600, topH=56, topBarCy=28, leftMargin=16, rightMargin=1008,
        labelX=52, satLabCy=88, satStatusX=177, satStatusCy=88, satStatusBase=95,
        satLineY=116, satLineX0=16, satLineX1=342, earthX=67, earthY=158, earthSize=220,
        altLabCy=441, altLineY=420, altValCx=177, altValCy=441,
        speedCardX1=352, speedCardX2=672, speedCenterX=512, speedTitleY=92, speedUnitY=118,
        digX0=376, digY=136, digW=80, digH=146, digT=16, digPitch=96,
        statLabelX=402, statUnitX=650, statCx=540, statRows=[332,374,416,458],
        statInsetX=12, statPadY=24,
        timeHh=520, timeMm=560, timeColonCy=458,
        clockCx=848, clockCy=88, clockLineX1=672, clockLineY=116,
        compCx=848, compCy=288, compR=118, skinLineY=442, skinNameCy=462,
        coordCx=512, coordCy=571, bottomY=542, bottomCy=571, gearCx=72, powerCx=952),
}

def phone_layout(dw):
    """横屏手机通用画布（高 450，宽 900/950/975/1050）：左右面板按宽度微调，中间速度卡保持足够宽度。"""
    shrink = (1000.0 - dw) * 0.25
    left_margin = 14
    right_margin = dw - 14
    speed_x1 = int(round(312.0 - shrink))
    clock_x1 = int(round(dw - 328.0 + shrink))
    speed_x2 = clock_x1
    speed_cx = (speed_x1 + speed_x2) // 2
    left_w = speed_x1 - 20
    rx0 = clock_x1 + 10
    rx1 = right_margin + 6
    right_w = rx1 - rx0
    earth_size = max(150, min(196, int(round(180.0 * left_w / 292.0))))
    earth_x = int(round(speed_x1 / 2.0 - earth_size / 2.0))
    earth_y = int(round(217.0 - earth_size / 2.0))
    comp_r = max(82, min(104, int(round(94.0 * right_w / 310.0))))
    comp_cx = (rx0 + rx1) // 2 + 1
    stat_cx = speed_cx + 8
    return dict(dw=dw, dh=450, topH=46, topBarCy=24, leftMargin=left_margin, rightMargin=right_margin,
        labelX=48, satLabCy=73, satStatusX=163, satStatusCy=73, satStatusBase=80,
        satLineY=96, satLineX0=left_margin, satLineX1=speed_x1,
        earthX=earth_x, earthY=earth_y, earthSize=earth_size,
        altLabCy=359, altLineY=338, altValCx=163, altValCy=359,
        speedCardX1=speed_x1, speedCardX2=speed_x2, speedCenterX=speed_cx, speedTitleY=74, speedUnitY=97,
        digX0=speed_cx - 136, digY=114, digW=80, digH=104, digT=15, digPitch=96,
        statLabelX=speed_x1 + 54, statUnitX=speed_x2 - 24, statCx=stat_cx, statRows=[254,286,318,350],
        statInsetX=16, statPadY=23,
        timeHhCx=stat_cx - 24, timeMmCx=stat_cx + 24, timeColonCy=350,
        clockCx=comp_cx, clockCy=73, clockLineX1=clock_x1, clockLineY=96,
        compCx=comp_cx, compCy=218, compR=comp_r, skinLineY=338, skinNameCy=358,
        skinCx=comp_cx, panelCx=((left_margin - 4) + (speed_x1 - 8)) / 2.0,
        coordCx=dw // 2, coordCy=424, bottomY=398, bottomCy=424, gearCx=58, powerCx=dw - 58,
        isPortrait=False)

def portrait_layout(dh):
    """竖屏手机通用画布（宽 450，高 800/900/950/975/1000/1050）：顶部预留前摄安全区，模块纵向排布。"""
    dw = 450
    top_h = 76
    bar_y = dh - 216
    mid_top = 420
    mid_bottom = bar_y - 10
    mid_h = max(120, mid_bottom - mid_top)
    mid_cy = (mid_top + mid_bottom) // 2
    earth_size = max(136, min(210, int(mid_h * 0.82)))
    if earth_size > mid_h - 6: earth_size = max(120, mid_h - 6)
    earth_cx = 116
    earth_x = int(round(earth_cx - earth_size / 2.0))
    earth_y = int(round(mid_cy - earth_size / 2.0))
    comp_r = max(72, min(92, int(mid_h * 0.42)))
    if comp_r * 2 > mid_h - 6: comp_r = max(62, (mid_h - 6) // 2)
    return dict(dw=dw, dh=dh, topH=top_h, topBarCy=34, topBar2Cy=56,
        leftMargin=14, rightMargin=dw - 14,
        labelX=51, satLabCy=96, satStatusX=225, satStatusCy=96, satStatusBase=103,
        satLineY=116, satLineX0=14, satLineX1=436,
        earthX=earth_x, earthY=earth_y, earthSize=earth_size,
        altLabCy=bar_y + 22, altLineY=bar_y, altValCx=225, altValCy=bar_y + 22,
        speedCardX1=14, speedCardX2=dw - 14, speedCenterX=225, speedTitleY=140, speedUnitY=158,
        digX0=91, digY=170, digW=82, digH=102, digT=15, digPitch=93,
        statLabelX=68, statUnitX=402, statCx=225, statRows=[292,324,356,388],
        statInsetX=14, statPadY=16,
        timeHhCx=201, timeMmCx=249, timeColonCy=388,
        clockCx=225, clockCy=bar_y + 71, clockLineX1=14, clockLineY=bar_y + 44,
        compCx=330, compCy=mid_cy, compR=comp_r, skinLineY=bar_y + 97, skinNameCy=bar_y + 120,
        skinCx=225, panelCx=225.0,
        coordCx=225, coordCy=dh - 64, bottomY=dh - 46, bottomCy=dh - 23, gearCx=46, powerCx=404,
        speedTop=124, speedBottom=410, midTop=mid_top, midBottom=mid_bottom,
        isPortrait=True)

MODES.update({
    "phone189": phone_layout(900),
    "phone199": phone_layout(950),
    "phone195": phone_layout(975),
    "phone219": phone_layout(1050),
    "p169": portrait_layout(800),
    "p189": portrait_layout(900),
    "p199": portrait_layout(950),
    "p195": portrait_layout(975),
    "p209": portrait_layout(1000),
    "p219": portrait_layout(1050),
})

def add_glow(arr, S, cx, cy, r, color, strength):
    """在 numpy 浮点数组上叠加径向光晕（坐标用设计坐标）"""
    H, W = arr.shape[:2]
    gx = int(cx * S); gy = int(cy * S); gr = max(1, int(r * S))
    x0 = max(0, gx - gr); x1 = min(W, gx + gr + 1)
    y0 = max(0, gy - gr); y1 = min(H, gy + gr + 1)
    if x0 >= x1 or y0 >= y1: return
    yy, xx = np.ogrid[y0:y1, x0:x1]
    d = np.sqrt(((xx - gx) / gr) ** 2 + ((yy - gy) / gr) ** 2).astype(np.float32)
    m = np.clip(1.0 - d, 0, 1) ** 2 * strength
    col = np.array(color, dtype=np.float32)[None, None, :]
    arr[y0:y1, x0:x1] += m[..., None] * col

def base_layer(W, H, th, seed):
    y = np.linspace(0, 1, H, dtype=np.float32)[:, None, None]
    top = np.array(th["top"], dtype=np.float32)[None, None, :]
    mid = np.array(th["mid"], dtype=np.float32)[None, None, :]
    bot = np.array(th["bot"], dtype=np.float32)[None, None, :]
    # 三段平滑渐变
    a = np.clip(y / 0.52, 0, 1)
    b = np.clip((y - 0.52) / 0.48, 0, 1)
    col = top * (1 - a) + mid * a
    col = col * (1 - b) + bot * b
    arr = np.repeat(col, W, axis=1).astype(np.float32)
    return arr

def draw_pattern(ov, dr, th, L, S, idx, seed):
    W, H = ov.size
    acc = hx(SKIN_ACCENT[idx]); frame = hx(SKIN_FRAME[idx]); light = th["light"]
    rnd = random.Random(seed)
    pat = th["pat"]
    if pat == "stars":
        for _ in range(190):
            x = rnd.random() * W; y = rnd.random() * H
            rr = rnd.choice([0.6, 0.8, 1.0, 1.4, 1.8]) * S
            aa = rnd.randint(35, 125)
            c = (190, 225, 255, aa) if rnd.random() < 0.75 else (0, 210, 235, aa)
            dr.ellipse([x - rr, y - rr, x + rr, y + rr], fill=c)
        # 星轨弧线
        cx, cy = 492 * S, 224 * S
        for rad, a0, a1, alpha in [(330, 200, 246, 42), (360, 205, 241, 30), (410, 198, 232, 20)]:
            dr.arc([cx - rad * S, cy - rad * S * 0.62, cx + rad * S, cy + rad * S * 0.62],
                   a0, a1, fill=(*acc, alpha), width=max(1, int(1.0 * S)))
    elif pat == "aurora":
        # 极光带：多条柔和的弧形色带
        for k in range(5):
            pts_top = []; pts_bot = []
            yb = (70 + k * 52) * S
            amp = (26 + k * 8) * S
            ph = k * 0.9 + 0.4
            for x in range(0, W + 1, max(8, W // 160)):
                xd = x / S
                yy = yb + math.sin(xd / 170.0 + ph) * amp + math.sin(xd / 67.0 + k) * amp * 0.25
                pts_top.append((x, yy))
                pts_bot.append((x, yy + (42 + k * 10) * S))
            col = [(0, 232, 205, 26), (0, 190, 180, 22), (60, 150, 220, 20), (0, 220, 160, 18), (0, 150, 200, 16)][k]
            dr.polygon(pts_top + pts_bot[::-1], fill=col)
        for k in range(4):
            for x, y in [(rnd.uniform(0, W), rnd.uniform(0, H)) for _ in range(24)]:
                rr = rnd.uniform(0.6, 1.5) * S
                dr.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(180, 255, 245, rnd.randint(25, 80)))
    elif pat == "neon":
        # 斜向霓虹细线与透视网格
        step = 64
        for k in range(-12, 28):
            x = (k * step) * S
            dr.line([(x, 0), (x + H * 0.55, H)], fill=(*acc, 16), width=max(1, int(0.8 * S)))
        for yy in range(60, L["dh"] + 1, 46):
            dr.line([(0, yy * S), (W, yy * S)], fill=(*frame, 14), width=max(1, int(0.7 * S)))
        # 两侧霓虹光条
        dr.line([(12 * S, 60 * S), (12 * S, 380 * S)], fill=(*acc, 50), width=max(2, int(1.4 * S)))
        dr.line([(988 * S, 60 * S), (988 * S, 380 * S)], fill=(*acc, 50), width=max(2, int(1.4 * S)))
    elif pat == "amber":
        # 六边形蜂窝淡纹 + 斜向光束
        r = 26
        for row, cy in enumerate(range(40, 460, 38)):
            off = 0 if row % 2 == 0 else r
            for cx in range(-40 + off, 1040, r * 2):
                pts = []
                for j in range(6):
                    a = math.radians(60 * j + 30)
                    pts.append(((cx + r * math.cos(a)) * S, (cy + r * math.sin(a) * 0.74) * S))
                dr.polygon(pts, outline=(*acc, 18))
        for k in range(4):
            dr.line([(0, (120 + k * 70) * S), (W, (60 + k * 95) * S)], fill=(*acc, 12), width=max(1, int(0.9 * S)))
    elif pat == "firefly":
        # 萤火虫光点 + 底部草丛弧线
        for _ in range(90):
            x = rnd.uniform(0, W); y = rnd.uniform(0, H * 0.95)
            rr = rnd.uniform(0.8, 2.6) * S
            aa = rnd.randint(30, 105)
            dr.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(170, 255, 150, aa))
            if rnd.random() < 0.35:
                rr2 = rr * 2.8
                dr.ellipse([x - rr2, y - rr2, x + rr2, y + rr2], outline=(120, 230, 110, max(12, aa // 4)), width=max(1, int(0.7 * S)))
        for k in range(5):
            pts = []; y0 = (L["dh"] - 8) * S
            for x in range(0, W + 1, max(8, W // 120)):
                xd = x / S
                yy = y0 - (26 + k * 12) * S * (0.5 + 0.5 * math.sin(xd / (70 + k * 17) + k * 1.3))
                pts.append((x, yy))
            pts += [(W, H), (0, H)]
            dr.polygon(pts, fill=(30, 110, 60, 20 + k * 4))
    elif pat == "nebula":
        # 星云波带 + 星点
        for k in range(4):
            yb = (90 + k * 85) * S
            pts = [(0, H)]
            for x in range(0, W + 1, max(8, W // 140)):
                xd = x / S
                yy = yb + math.sin(xd / 150.0 + k * 1.2) * 42 * S + math.sin(xd / 55.0 + k) * 12 * S
                pts.append((x, yy))
            pts.append((W, H))
            dr.polygon(pts, fill=[(150,80,230,18),(216,128,255,16),(80,70,200,16),(140,60,180,14)][k])
        for _ in range(160):
            x = rnd.random() * W; y = rnd.random() * H
            rr = rnd.choice([0.6, 0.8, 1.1, 1.5]) * S
            dr.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(235, 215, 255, rnd.randint(30, 110)))
    elif pat == "moon":
        # 月晕同心弧 + 横向雾带
        cx, cy = 818 * S, 170 * S
        for rad, alpha in [(250, 20), (330, 14), (420, 10), (520, 8)]:
            dr.ellipse([cx - rad * S, cy - rad * S, cx + rad * S, cy + rad * S], outline=(200, 220, 245, alpha), width=max(1, int(1.0 * S)))
        for k in range(5):
            y = (120 + k * 72) * S
            dr.rectangle([0, y, W, y + (16 + k * 4) * S], fill=(190, 210, 235, 10))
        for _ in range(80):
            x = rnd.random() * W; y = rnd.random() * H
            rr = rnd.choice([0.6, 0.9, 1.2]) * S
            dr.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(230, 238, 250, rnd.randint(25, 75)))
    elif pat == "rose":
        # 虚化光斑
        for _ in range(38):
            x = rnd.uniform(0, W); y = rnd.uniform(0, H)
            rr = rnd.uniform(8, 46) * S
            alpha = rnd.randint(10, 30)
            dr.ellipse([x - rr, y - rr, x + rr, y + rr], outline=(255, 170, 200, alpha), width=max(1, int(1.0 * S)))
        for k in range(3):
            pts = []
            for x in range(0, W + 1, max(8, W // 120)):
                xd = x / S
                yy = (L["dh"] - 30 - k * 28 + math.sin(xd / 120 + k) * 18) * S
                pts.append((x, yy))
            dr.line(pts, fill=(255, 150, 190, 22), width=max(1, int(1.1 * S)))
    elif pat == "clouds":
        # 日间晴空：柔和云团与光线
        for (cx, cy, rw, rh, alpha) in [(140, 90, 180, 42, 95), (820, 130, 220, 46, 85), (460, 60, 150, 30, 70),
                                        (700, 390, 240, 48, 78), (260, 420, 200, 40, 80), (940, 300, 160, 36, 70)]:
            dr.ellipse([(cx - rw) * S, (cy - rh) * S, (cx + rw) * S, (cy + rh) * S], fill=(255, 255, 255, alpha))
            dr.ellipse([(cx - rw * 0.55) * S, (cy - rh * 1.7) * S, (cx + rw * 0.35) * S, (cy + rh * 0.5) * S], fill=(255, 255, 255, alpha))
        for k in range(4):
            dr.line([(0, (20 + k * 26) * S), (W, (150 + k * 40) * S)], fill=(255, 255, 255, 28), width=max(2, int(4.5 * S)))
    elif pat == "sun":
        # 日间暖阳：右上阳光射线
        cx, cy = 900 * S, 10 * S
        for k in range(10):
            a = math.radians(115 + k * 14)
            x2 = cx + math.cos(a) * 1500 * S; y2 = cy + math.sin(a) * 1500 * S
            dr.line([(cx, cy), (x2, y2)], fill=(255, 250, 230, 24), width=max(2, int(4 * S)))
        dr.ellipse([(cx - 90 * S), (cy - 90 * S), (cx + 90 * S), (cy + 90 * S)], fill=(255, 252, 235, 55))
        for (cx2, cy2, rw, rh, alpha) in [(200, 400, 220, 36, 70), (520, 420, 180, 32, 65)]:
            dr.ellipse([(cx2 - rw) * S, (cy2 - rh) * S, (cx2 + rw) * S, (cy2 + rh) * S], fill=(255, 252, 244, alpha))

def render_skin(idx, W, H, mode_name):
    th = THEMES[idx]
    L = MODES[mode_name]
    dv = L["dw"]; S = W / dv
    acc = hx(SKIN_ACCENT[idx]); frame = hx(SKIN_FRAME[idx]); lab = hx(SKIN_LABEL[idx])
    sep_rgb = tuple(round(frame[k] + (acc[k] - frame[k]) * 0.20) for k in range(3))
    light = th["light"]

    # 1) 渐变底 + 径向主题光晕
    arr = base_layer(W, H, th, 100 + idx)
    add_glow(arr, S, 500, 150, 520, th["glows"][0][0], th["glows"][0][1] * 0.9)
    add_glow(arr, S, 140, 240, 260, th["glows"][1][0], th["glows"][1][1] * 0.8)
    add_glow(arr, S, 840, 330, 330, th["glows"][0][0], th["glows"][0][1] * 0.55)
    # 暗角（浅色主题用柔白角，不压脏）
    if not light:
        yy = np.linspace(-1, 1, H, dtype=np.float32)[:, None]
        xx = np.linspace(-1, 1, W, dtype=np.float32)[None, :]
        v = np.clip((xx * xx * 0.55 + yy * yy * 0.55), 0, 1.8)
        arr *= (1.0 - 0.20 * v[..., None])
    arr = np.clip(arr, 0, 255).astype(np.uint8)
    img = Image.fromarray(arr, "RGB").convert("RGBA")

    # 2) 主题装饰图案（RGBA 叠加）
    ov = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    dr = ImageDraw.Draw(ov)
    draw_pattern(ov, dr, th, L, S, idx, 1000 + idx * 17)
    img = Image.alpha_composite(img, ov)
    ov = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    dr = ImageDraw.Draw(ov)

    def R(x0, y0, x1, y1):
        return [x0 * S, y0 * S, x1 * S, y1 * S]

    def rrect(x0, y0, x1, y1, rad, fill=None, outline=None, width=1):
        dr.rounded_rectangle(R(x0, y0, x1, y1), radius=rad * S, fill=fill, outline=outline,
                             width=max(1, int(round(width * S))))

    def line(x0, y0, x1, y1, color, w=1):
        ww = max(1, int(round(w * S)))
        if abs(y0 - y1) < 1e-6:
            yy = int(round(y0 * S)); xa = int(round(x0 * S)); xb = int(round(x1 * S))
            if xb <= xa: return
            top = yy - ww // 2
            dr.rectangle([xa, top, xb, top + ww - 1], fill=color)
        else:
            dr.line([(x0 * S, y0 * S), (x1 * S, y1 * S)], fill=color, width=ww)

    # 日间/夜间通用半透明玻璃参数
    pcol = th["panel"]
    pa = th["palpha"]
    line_alpha = 155 if light else 170
    line_col = (*sep_rgb, line_alpha)
    if light:
        glass = (*pcol, pa)
        glass_hi = (255, 255, 255, 225)
        border = line_col
        border_son = line_col
        shadow = (20, 40, 70, 26)
        inner_line = line_col
        topbar = (255, 255, 255, 128)
        bottombar = (247, 252, 255, 165)
        base_line = line_col
        white_hi = (255, 255, 255, 190)
    else:
        glass = (*pcol, pa)
        glass_hi = (255, 255, 255, 18)
        border = line_col
        border_son = line_col
        shadow = (0, 0, 0, 80)
        inner_line = line_col
        topbar = (3, 8, 16, 170)
        bottombar = (3, 8, 15, 190)
        base_line = line_col
        white_hi = (255, 255, 255, 26)

    # 速度主卡片投影：先单独合成到背景，避免半透明黑影覆盖左侧面板右外框
    sh = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    sdr = ImageDraw.Draw(sh)
    sdr.rounded_rectangle([(L["speedCardX1"] - 11) * S, (L["topH"] + 13) * S,
                           (L["speedCardX2"] + 13) * S, (L["statRows"][3] + 44) * S],
                          radius=24 * S, fill=shadow)
    img = Image.alpha_composite(img, sh)

    # 3) 顶栏 / 底栏
    dr.rectangle(R(0, 0, dv, L["topH"]), fill=topbar)
    line(0, L["topH"], dv, L["topH"], base_line, 1.0)
    bot_y = L["bottomY"]
    dr.rectangle(R(0, bot_y, dv, L["dh"]), fill=bottombar)
    line(0, bot_y, dv, bot_y, base_line, 1.0)
    # 顶栏/底栏装饰小光点（主题色，不绘制文字）
    for gx in (L["leftMargin"] + 2, L["rightMargin"] - 2):
        cx = gx * S
        for gy in (L["topBarCy"] * S, L["bottomCy"] * S):
            dr.ellipse([cx - 2.2 * S, gy - 2.2 * S, cx + 2.2 * S, gy + 2.2 * S], fill=(*acc, 150))

    # 4) 外框圆角细线
    rrect(6, 6, dv - 6, L["dh"] - 6, 12, outline=line_col, width=1.0)
    # 四角科技感折线
    for (cx, cy, sx, sy) in [(10, 10, 1, 1), (dv - 10, 10, -1, 1), (10, L["dh"] - 10, 1, -1), (dv - 10, L["dh"] - 10, -1, -1)]:
        line(cx, cy, cx + sx * 22, cy, line_col, 1.0)
        line(cx, cy, cx, cy + sy * 14, line_col, 1.0)

    # 5) 左侧模块玻璃面板（卫星信号 + 地球 + 海拔高度）：单层边框，禁止叠画双线
    left_x0 = L["leftMargin"] - 4
    left_x1 = L["speedCardX1"] - 10
    left_y0 = L["topH"] + 4
    left_y1 = L["altLineY"] + 42
    rrect(left_x0, left_y0, left_x1, left_y1, 16, fill=glass, outline=border, width=1.0)
    # 地球轨道环：以地球中心为圆心，纯装饰细弧线 + 刻度圈（Java 会叠加静态地球图）
    esz = L.get("earthSize", 218)
    ek = esz / 218.0
    ecx = L["earthX"] + esz / 2.0; ecy = L["earthY"] + esz / 2.0
    # 地球背后仅保留细轨道弧与轻量外环（避免出现不自然的实心圆盘）
    dr.ellipse(R(ecx - 112 * ek, ecy - 112 * ek, ecx + 112 * ek, ecy + 112 * ek), outline=(*acc, 40), width=max(1, int(round(1.0 * S))))
    for rad, a0, a1, alpha, w in [(120, -35, 145, 115, 1.3), (120, 160, 250, 80, 1.1), (128, 12, 96, 75, 1.0),
                                   (128, 196, 268, 55, 0.9), (136, 60, 125, 40, 0.8)]:
        rr = rad * ek
        dr.arc(R(ecx - rr, ecy - rr, ecx + rr, ecy + rr), a0, a1, fill=(*acc, alpha), width=max(1, int(round(w * S))))
    for deg in range(0, 360, 15):
        if deg % 45 == 0: continue
        rad = math.radians(deg)
        x1 = ecx + 130 * ek * math.cos(rad); y1 = ecy + 130 * ek * math.sin(rad)
        x2 = ecx + 134 * ek * math.cos(rad); y2 = ecy + 134 * ek * math.sin(rad)
        line(x1, y1, x2, y2, (*frame, 130), 0.9)

    # 6) 中栏速度主卡片
    sx0 = L["speedCardX1"] - 8
    sx1 = L["speedCardX2"] + 8
    sy0 = L["topH"] + 8
    sy1 = L["statRows"][3] + 36
    rrect(sx0, sy0, sx1, sy1, 22, fill=glass, outline=border_son, width=1.0)
    # 统计内板（图标/标签统一收在内板边框以内）
    ins = L.get("statInsetX", 16); padY = L.get("statPadY", 23)
    ix0 = L["speedCardX1"] + ins; ix1 = L["speedCardX2"] - ins
    iy0 = L["statRows"][0] - padY; iy1 = L["statRows"][3] + padY
    inner_fill = (255, 255, 255, 38) if light else (2, 8, 16, 92)
    rrect(ix0, iy0, ix1, iy1, 13, fill=inner_fill, outline=line_col, width=1.0)
    # 四行之间的细分隔线
    rows = L["statRows"]
    for i in range(3):
        ym = (rows[i] + rows[i + 1]) / 2.0
        line(ix0 + 12, ym, ix1 - 12, ym, inner_line, 1.0)
    # 速度卡中部横向细线（时速大字区域下方与统计区之间的连接）
    line(sx0 + 18, iy0 - 8, sx1 - 18, iy0 - 8, base_line, 1.0)
    # 卡片四角小折线
    for (cx, cy, dx, dy) in [(sx0 + 8, sy0 + 8, 1, 1), (sx1 - 8, sy0 + 8, -1, 1), (sx0 + 8, sy1 - 8, 1, -1), (sx1 - 8, sy1 - 8, -1, -1)]:
        line(cx, cy, cx + dx * 12, cy, line_col, 1.0)
        line(cx, cy, cx, cy + dy * 10, line_col, 1.0)

    # 7) 右栏（时钟 + 罗盘 + 皮肤名）：单层边框，禁止叠画双线
    rx0 = L["clockLineX1"] + 10
    rx1 = L["rightMargin"] + 6
    ry0 = L["topH"] + 4
    ry1 = L["skinLineY"] + 40
    rrect(rx0, ry0, rx1, ry1, 16, fill=glass, outline=border, width=1.0)
    # 罗盘背景圆盘（Java 画文字/指针，这里只做底与装饰环）
    ccx, ccy, cr = L["compCx"], L["compCy"], L["compR"]
    dr.ellipse(R(ccx - cr - 4, ccy - cr - 4, ccx + cr + 4, ccy + cr + 4), fill=(255, 255, 255, 78 if light else 12))
    dr.ellipse(R(ccx - cr - 4, ccy - cr - 4, ccx + cr + 4, ccy + cr + 4), outline=(*acc, 115), width=max(1, int(round(1.1 * S))))
    dr.ellipse(R(ccx - cr - 12, ccy - cr - 12, ccx + cr + 12, ccy + cr + 12), outline=(*frame, 80), width=max(1, int(round(0.9 * S))))
    # 罗盘外环四段弧光
    for a0 in (18, 108, 198, 288):
        dr.arc(R(ccx - cr - 12, ccy - cr - 12, ccx + cr + 12, ccy + cr + 12), a0, a0 + 34,
               fill=(*acc, 150), width=max(1, int(round(1.4 * S))))
    # 罗盘四角小刻度点
    for deg in (45, 135, 225, 315):
        rad = math.radians(deg)
        x = ccx + (cr + 18) * math.cos(rad); y = ccy + (cr + 18) * math.sin(rad)
        dr.ellipse([(x - 1.8) * S, (y - 1.8) * S, (x + 1.8) * S, (y + 1.8) * S], fill=(*acc, 150))
    # 皮肤名区域左右小装饰点（时钟/皮肤名分隔线统一由 Java 绘制，避免底图重复叠线）
    for gx in (L["compCx"] - 78, L["compCx"] + 78):
        dr.ellipse([(gx - 1.5) * S, (L["skinNameCy"] - 1.5) * S, (gx + 1.5) * S, (L["skinNameCy"] + 1.5) * S], fill=(*acc, 95))

    # 8) 底部中央经纬度两侧装饰线
    line(L["coordCx"] - 190, L["coordCy"], L["coordCx"] - 130, L["coordCy"], line_col, 1.0)
    line(L["coordCx"] + 130, L["coordCy"], L["coordCx"] + 190, L["coordCy"], line_col, 1.0)
    for gx in (L["coordCx"] - 198, L["coordCx"] + 198):
        dr.ellipse([(gx - 1.6) * S, (L["coordCy"] - 1.6) * S, (gx + 1.6) * S, (L["coordCy"] + 1.6) * S], fill=(*acc, 135))

    # 9) 合成
    img = Image.alpha_composite(img, ov).convert("RGB")
    return img

def draw_portrait_pattern(ov, dr, th, L, S, idx, seed):
    W, H = ov.size
    acc = hx(SKIN_ACCENT[idx]); frame = hx(SKIN_FRAME[idx]); light = th["light"]
    rnd = random.Random(seed)
    pat = th["pat"]
    ecx = (L["earthX"] + L["earthSize"] / 2.0) * S
    ecy = (L["earthY"] + L["earthSize"] / 2.0) * S
    if pat == "stars":
        for _ in range(260):
            x = rnd.random() * W; y = rnd.random() * H
            rr = rnd.choice([0.6, 0.8, 1.0, 1.4, 1.8]) * S
            aa = rnd.randint(35, 125)
            c = (190, 225, 255, aa) if rnd.random() < 0.75 else (0, 210, 235, aa)
            dr.ellipse([x - rr, y - rr, x + rr, y + rr], fill=c)
        for rad, a0, a1, alpha in [(270, 195, 250, 40), (300, 200, 244, 28), (330, 198, 236, 18)]:
            dr.arc([ecx - rad * S, ecy - rad * S, ecx + rad * S, ecy + rad * S],
                   a0, a1, fill=(*acc, alpha), width=max(1, int(1.0 * S)))
    elif pat == "aurora":
        for k in range(6):
            pts_top = []; pts_bot = []
            yb = (90 + k * 115) * S
            amp = (34 + k * 9) * S; ph = k * 0.9 + 0.4
            for x in range(0, W + 1, max(8, W // 120)):
                xd = x / S
                yy = yb + math.sin(xd / 90.0 + ph) * amp + math.sin(xd / 37.0 + k) * amp * 0.25
                pts_top.append((x, yy)); pts_bot.append((x, yy + (88 + k * 18) * S))
            col = [(0, 232, 205, 24), (0, 190, 180, 20), (60, 150, 220, 18), (0, 220, 160, 16), (0, 150, 200, 14), (0, 200, 190, 12)][k]
            dr.polygon(pts_top + pts_bot[::-1], fill=col)
        for _ in range(90):
            x = rnd.uniform(0, W); y = rnd.uniform(0, H)
            rr = rnd.uniform(0.6, 1.5) * S
            dr.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(180, 255, 245, rnd.randint(25, 80)))
    elif pat == "neon":
        for k in range(-8, 30):
            x = (k * 58) * S
            dr.line([(x, 0), (x + H * 0.35, H)], fill=(*acc, 14), width=max(1, int(0.8 * S)))
        for yy in range(60, L["dh"] + 1, 56):
            dr.line([(0, yy * S), (W, yy * S)], fill=(*frame, 14), width=max(1, int(0.7 * S)))
        dr.line([(10 * S, 120 * S), (10 * S, H - 160 * S)], fill=(*acc, 46), width=max(2, int(1.4 * S)))
        dr.line([(W - 10 * S, 120 * S), (W - 10 * S, H - 160 * S)], fill=(*acc, 46), width=max(2, int(1.4 * S)))
    elif pat == "amber":
        r = 24
        for row, cy in enumerate(range(50, int(L["dh"]), 36)):
            off = 0 if row % 2 == 0 else r
            for cx in range(-40 + off, 500, r * 2):
                pts = []
                for j in range(6):
                    a = math.radians(60 * j + 30)
                    pts.append(((cx + r * math.cos(a)) * S, (cy + r * math.sin(a) * 0.74) * S))
                dr.polygon(pts, outline=(*acc, 18))
        for k in range(5):
            dr.line([(0, (160 + k * 140) * S), (W, (90 + k * 190) * S)], fill=(*acc, 12), width=max(1, int(0.9 * S)))
    elif pat == "firefly":
        for _ in range(120):
            x = rnd.uniform(0, W); y = rnd.uniform(0, H * 0.95)
            rr = rnd.uniform(0.8, 2.6) * S; aa = rnd.randint(30, 105)
            dr.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(170, 255, 150, aa))
            if rnd.random() < 0.35:
                rr2 = rr * 2.8
                dr.ellipse([x - rr2, y - rr2, x + rr2, y + rr2], outline=(120, 230, 110, max(12, aa // 4)), width=max(1, int(0.7 * S)))
        for k in range(5):
            pts = []; y0 = (L["dh"] - 8) * S
            for x in range(0, W + 1, max(8, W // 100)):
                xd = x / S
                yy = y0 - (34 + k * 15) * S * (0.5 + 0.5 * math.sin(xd / (48 + k * 12) + k * 1.3))
                pts.append((x, yy))
            pts += [(W, H), (0, H)]
            dr.polygon(pts, fill=(30, 110, 60, 20 + k * 4))
    elif pat == "nebula":
        for k in range(5):
            yb = (120 + k * 170) * S
            pts = [(0, H)]
            for x in range(0, W + 1, max(8, W // 100)):
                xd = x / S
                yy = yb + math.sin(xd / 80.0 + k * 1.2) * 60 * S + math.sin(xd / 31.0 + k) * 16 * S
                pts.append((x, yy))
            pts.append((W, H))
            dr.polygon(pts, fill=[(150,80,230,18),(216,128,255,16),(80,70,200,16),(140,60,180,14),(120,80,210,12)][k])
        for _ in range(220):
            x = rnd.random() * W; y = rnd.random() * H
            rr = rnd.choice([0.6, 0.8, 1.1, 1.5]) * S
            dr.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(235, 215, 255, rnd.randint(30, 110)))
    elif pat == "moon":
        cx, cy = W * 0.78, H * 0.18
        for rad, alpha in [(220, 20), (300, 14), (390, 10), (500, 8)]:
            dr.ellipse([cx - rad * S, cy - rad * S, cx + rad * S, cy + rad * S], outline=(200, 220, 245, alpha), width=max(1, int(1.0 * S)))
        for k in range(6):
            y = (140 + k * 155) * S
            dr.rectangle([0, y, W, y + (28 + k * 6) * S], fill=(190, 210, 235, 10))
        for _ in range(110):
            x = rnd.random() * W; y = rnd.random() * H
            rr = rnd.choice([0.6, 0.9, 1.2]) * S
            dr.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(230, 238, 250, rnd.randint(25, 75)))
    elif pat == "rose":
        for _ in range(48):
            x = rnd.uniform(0, W); y = rnd.uniform(0, H)
            rr = rnd.uniform(10, 56) * S; alpha = rnd.randint(10, 30)
            dr.ellipse([x - rr, y - rr, x + rr, y + rr], outline=(255, 170, 200, alpha), width=max(1, int(1.0 * S)))
        for k in range(4):
            pts = []
            for x in range(0, W + 1, max(8, W // 100)):
                xd = x / S
                yy = (L["dh"] - 100 - k * 95 + math.sin(xd / 70 + k) * 28) * S
                pts.append((x, yy))
            dr.line(pts, fill=(255, 150, 190, 22), width=max(1, int(1.1 * S)))
    elif pat == "clouds":
        for (fx, fy, rw, rh, alpha) in [(0.28, 0.10, 180, 46, 92), (0.76, 0.17, 200, 48, 82), (0.5, 0.34, 160, 36, 66),
                                        (0.25, 0.55, 190, 42, 70), (0.78, 0.68, 180, 40, 68), (0.45, 0.85, 210, 44, 70)]:
            cx, cy = fx * W, fy * H
            dr.ellipse([cx - rw * S, cy - rh * S, cx + rw * S, cy + rh * S], fill=(255, 255, 255, alpha))
            dr.ellipse([cx - rw * 0.55 * S, cy - rh * 1.7 * S, cx + rw * 0.35 * S, cy + rh * 0.5 * S], fill=(255, 255, 255, alpha))
        for k in range(4):
            dr.line([(0, (30 + k * 46) * S), (W, (210 + k * 70) * S)], fill=(255, 255, 255, 28), width=max(2, int(4.5 * S)))
    elif pat == "sun":
        cx, cy = W * 0.88, 0
        for k in range(10):
            a = math.radians(105 + k * 15)
            x2 = cx + math.cos(a) * 1600 * S; y2 = cy + math.sin(a) * 1600 * S
            dr.line([(cx, cy), (x2, y2)], fill=(255, 250, 230, 24), width=max(2, int(4 * S)))
        dr.ellipse([cx - 100 * S, cy - 100 * S, cx + 100 * S, cy + 100 * S], fill=(255, 252, 235, 60))
        for (fx, fy, rw, rh, alpha) in [(0.25, 0.42, 180, 36, 65), (0.72, 0.60, 170, 34, 60), (0.4, 0.82, 190, 36, 60)]:
            cx2, cy2 = fx * W, fy * H
            dr.ellipse([cx2 - rw * S, cy2 - rh * S, cx2 + rw * S, cy2 + rh * S], fill=(255, 252, 244, alpha))

def render_portrait_skin(idx, W, H, mode_name):
    th = THEMES[idx]; L = MODES[mode_name]; dv = L["dw"]; dh = L["dh"]; S = W / dv
    acc = hx(SKIN_ACCENT[idx]); frame = hx(SKIN_FRAME[idx]); light = th["light"]
    sep_rgb = tuple(round(frame[k] + (acc[k] - frame[k]) * 0.20) for k in range(3))
    arr = base_layer(W, H, th, 100 + idx)
    add_glow(arr, S, dv * 0.5, dh * 0.22, dh * 0.48, th["glows"][0][0], th["glows"][0][1] * 0.9)
    add_glow(arr, S, dv * 0.18, dh * 0.58, dh * 0.30, th["glows"][1][0], th["glows"][1][1] * 0.8)
    add_glow(arr, S, dv * 0.82, dh * 0.80, dh * 0.24, th["glows"][0][0], th["glows"][0][1] * 0.55)
    if not light:
        yy = np.linspace(-1, 1, H, dtype=np.float32)[:, None]
        xx = np.linspace(-1, 1, W, dtype=np.float32)[None, :]
        v = np.clip((xx * xx * 0.55 + yy * yy * 0.55), 0, 1.8)
        arr *= (1.0 - 0.20 * v[..., None])
    arr = np.clip(arr, 0, 255).astype(np.uint8)
    img = Image.fromarray(arr, "RGB").convert("RGBA")
    ov = Image.new("RGBA", (W, H), (0, 0, 0, 0)); dr = ImageDraw.Draw(ov)
    draw_portrait_pattern(ov, dr, th, L, S, idx, 2000 + idx * 19)
    img = Image.alpha_composite(img, ov)
    ov = Image.new("RGBA", (W, H), (0, 0, 0, 0)); dr = ImageDraw.Draw(ov)

    def R(x0, y0, x1, y1): return [x0 * S, y0 * S, x1 * S, y1 * S]
    def rrect(x0, y0, x1, y1, rad, fill=None, outline=None, width=1):
        dr.rounded_rectangle(R(x0, y0, x1, y1), radius=rad * S, fill=fill, outline=outline,
                             width=max(1, int(round(width * S))))
    def line(x0, y0, x1, y1, color, w=1):
        ww = max(1, int(round(w * S)))
        if abs(y0 - y1) < 1e-6:
            yy = int(round(y0 * S)); xa = int(round(x0 * S)); xb = int(round(x1 * S))
            if xb <= xa: return
            top = yy - ww // 2
            dr.rectangle([xa, top, xb, top + ww - 1], fill=color)
        else:
            dr.line([(x0 * S, y0 * S), (x1 * S, y1 * S)], fill=color, width=ww)

    pcol = th["panel"]; pa = th["palpha"]
    line_alpha = 155 if light else 170
    line_col = (*sep_rgb, line_alpha)
    if light:
        glass = (*pcol, pa); border = line_col; inner_line = line_col
        topbar = (255, 255, 255, 128); bottombar = (247, 252, 255, 165); base_line = line_col
        inner_fill = (255, 255, 255, 38)
    else:
        glass = (*pcol, pa); border = line_col; inner_line = line_col
        topbar = (3, 8, 16, 170); bottombar = (3, 8, 15, 190); base_line = line_col
        inner_fill = (2, 8, 16, 92)

    # 顶栏 / 底栏
    dr.rectangle(R(0, 0, dv, L["topH"]), fill=topbar)
    line(0, L["topH"], dv, L["topH"], base_line, 1.0)
    dr.rectangle(R(0, L["bottomY"], dv, dh), fill=bottombar)
    line(0, L["bottomY"], dv, L["bottomY"], base_line, 1.0)
    for gx in (L["leftMargin"], L["rightMargin"]):
        for gy in (L["topBarCy"], L["bottomCy"]):
            dr.ellipse([(gx - 2.0) * S, (gy - 2.0) * S, (gx + 2.0) * S, (gy + 2.0) * S], fill=(*acc, 140))
    rrect(6, 6, dv - 6, dh - 6, 12, outline=line_col, width=1.0)
    for (cx, cy, sx, sy) in [(10, 10, 1, 1), (dv - 10, 10, -1, 1), (10, dh - 10, 1, -1), (dv - 10, dh - 10, -1, -1)]:
        line(cx, cy, cx + sx * 20, cy, line_col, 1.0)
        line(cx, cy, cx, cy + sy * 12, line_col, 1.0)

    # 卫星信号面板
    rrect(12, L["topH"] + 4, dv - 12, L["satLineY"], 14, fill=glass, outline=border, width=1.0)

    # 速度主卡片 + 统计内板
    sx0, sx1 = 12, dv - 12
    sy0, sy1 = L["speedTop"], L["speedBottom"]
    rrect(sx0, sy0, sx1, sy1, 20, fill=glass, outline=border, width=1.0)
    ins = L.get("statInsetX", 14); padY = L.get("statPadY", 16)
    ix0 = sx0 + ins; ix1 = sx1 - ins
    iy0 = L["statRows"][0] - padY; iy1 = L["statRows"][3] + padY
    rrect(ix0, iy0, ix1, iy1, 12, fill=inner_fill, outline=line_col, width=1.0)
    rows = L["statRows"]
    for i in range(3):
        ym = (rows[i] + rows[i + 1]) / 2.0
        line(ix0 + 10, ym, ix1 - 10, ym, inner_line, 1.0)
    line(sx0 + 16, iy0 - 6, sx1 - 16, iy0 - 6, base_line, 1.0)
    for (cx, cy, dx, dy) in [(sx0 + 8, sy0 + 8, 1, 1), (sx1 - 8, sy0 + 8, -1, 1), (sx0 + 8, sy1 - 8, 1, -1), (sx1 - 8, sy1 - 8, -1, -1)]:
        line(cx, cy, cx + dx * 12, cy, line_col, 1.0)
        line(cx, cy, cx, cy + dy * 10, line_col, 1.0)

    # 地球 + 罗盘面板
    mt, mb = L["midTop"], L["midBottom"]
    rrect(12, mt, dv - 12, mb, 16, fill=glass, outline=border, width=1.0)
    esz = L["earthSize"]; ek = esz / 218.0
    ecx = L["earthX"] + esz / 2.0; ecy = L["earthY"] + esz / 2.0
    dr.ellipse(R(ecx - 112 * ek, ecy - 112 * ek, ecx + 112 * ek, ecy + 112 * ek), outline=(*acc, 40), width=max(1, int(round(1.0 * S))))
    for rad, a0, a1, alpha, w in [(120, -35, 145, 115, 1.3), (120, 160, 250, 80, 1.1), (128, 12, 96, 75, 1.0),
                                   (128, 196, 268, 55, 0.9), (136, 60, 125, 40, 0.8)]:
        rr = rad * ek
        dr.arc(R(ecx - rr, ecy - rr, ecx + rr, ecy + rr), a0, a1, fill=(*acc, alpha), width=max(1, int(round(w * S))))
    for deg in range(0, 360, 15):
        if deg % 45 == 0: continue
        rad = math.radians(deg)
        x1 = ecx + 130 * ek * math.cos(rad); y1 = ecy + 130 * ek * math.sin(rad)
        x2 = ecx + 134 * ek * math.cos(rad); y2 = ecy + 134 * ek * math.sin(rad)
        line(x1, y1, x2, y2, (*frame, 130), 0.9)
    ccx, ccy, cr = L["compCx"], L["compCy"], L["compR"]
    dr.ellipse(R(ccx - cr - 4, ccy - cr - 4, ccx + cr + 4, ccy + cr + 4), fill=(255, 255, 255, 78 if light else 12))
    dr.ellipse(R(ccx - cr - 4, ccy - cr - 4, ccx + cr + 4, ccy + cr + 4), outline=(*acc, 115), width=max(1, int(round(1.1 * S))))
    dr.ellipse(R(ccx - cr - 12, ccy - cr - 12, ccx + cr + 12, ccy + cr + 12), outline=(*frame, 80), width=max(1, int(round(0.9 * S))))
    for a0 in (18, 108, 198, 288):
        dr.arc(R(ccx - cr - 12, ccy - cr - 12, ccx + cr + 12, ccy + cr + 12), a0, a0 + 34,
               fill=(*acc, 150), width=max(1, int(round(1.4 * S))))
    for deg in (45, 135, 225, 315):
        rad = math.radians(deg)
        x = ccx + (cr + 18) * math.cos(rad); y = ccy + (cr + 18) * math.sin(rad)
        dr.ellipse([(x - 1.8) * S, (y - 1.8) * S, (x + 1.8) * S, (y + 1.8) * S], fill=(*acc, 150))

    # 底部统计/时间/换肤/经纬度面板
    by = L["altLineY"]; bEnd = L["bottomY"] - 4
    rrect(12, by, dv - 12, bEnd, 16, fill=glass, outline=border, width=1.0)
    for gx in (L["skinCx"] - 78, L["skinCx"] + 78):
        dr.ellipse([(gx - 1.5) * S, (L["skinNameCy"] - 1.5) * S, (gx + 1.5) * S, (L["skinNameCy"] + 1.5) * S], fill=(*acc, 95))
    line(L["coordCx"] - 150, L["coordCy"], L["coordCx"] - 96, L["coordCy"], line_col, 1.0)
    line(L["coordCx"] + 96, L["coordCy"], L["coordCx"] + 150, L["coordCy"], line_col, 1.0)
    for gx in (L["coordCx"] - 158, L["coordCx"] + 158):
        dr.ellipse([(gx - 1.6) * S, (L["coordCy"] - 1.6) * S, (gx + 1.6) * S, (L["coordCy"] + 1.6) * S], fill=(*acc, 135))

    return Image.alpha_composite(img, ov).convert("RGB")

def save_webp(img, path, q=90):
    img.save(path, "WEBP", quality=q, method=6)

def main():
    targets = [
        ("phone_3200", 3200, 1440, "phone"),
        ("phone_2800", 2800, 1260, "phone"),
        ("phone_2400", 2400, 1080, "phone"),
        ("car", 1920, 1080, "car"),
        ("wide", 3840, 1440, "wide"),
        ("mid", 2048, 1200, "mid"),
        ("phone189", 2160, 1080, "phone189"),
        ("phone199", 2280, 1080, "phone199"),
        ("phone195", 2600, 1200, "phone195"),
        ("phone219", 2520, 1080, "phone219"),
        ("p169", 1080, 1920, "p169"),
        ("p189", 1080, 2160, "p189"),
        ("p199", 1080, 2280, "p199"),
        ("p195", 1200, 2600, "p195"),
        ("p209", 1080, 2400, "p209"),
        ("p219", 1080, 2520, "p219"),
    ]
    only = sys.argv[1:] if len(sys.argv) > 1 else None
    for idx in range(len(THEMES)):
        for tag, W, H, mode in targets:
            if only and tag not in only: continue
            name = f"skin_{tag}_{idx+1}.webp"
            path = os.path.join(OUT, name)
            img = render_portrait_skin(idx, W, H, mode) if MODES[mode].get("isPortrait") else render_skin(idx, W, H, mode)
            save_webp(img, path, 90)
            print(name, W, H, os.path.getsize(path))

if __name__ == "__main__":
    main()

# ---------------- 设置页全屏背景（4 种画布分辨率，各功能模块共用矢量面板） ----------------
ENTRY_TARGETS = [
    ("entry_phone_3200.webp", 3200, 1440, "phone"),
    ("entry_phone_2800.webp", 2800, 1260, "phone"),
    ("entry_phone_2400.webp", 2400, 1080, "phone"),
    ("entry_car.webp", 1920, 1080, "car"),
    ("entry_wide.webp", 2400, 900, "wide"),
    ("entry_mid.webp", 2048, 1200, "mid"),
]

def render_entry_bg(W, H, mode_name):
    L = MODES[mode_name]; dv = L["dw"]; S = W / dv
    top = (8, 20, 38); bot = (3, 8, 16)
    y = np.linspace(0, 1, H, dtype=np.float32)[:, None, None]
    arr = (np.array(top, np.float32)[None, None, :] * (1 - y) +
           np.array(bot, np.float32)[None, None, :] * y).repeat(W, axis=1).astype(np.float32)
    add_glow(arr, S, 120, 20, 360, (0, 150, 190), 0.20)
    add_glow(arr, S, 880, 90, 330, (0, 100, 180), 0.16)
    add_glow(arr, S, 500, 440, 420, (0, 80, 130), 0.10)
    arr = np.clip(arr, 0, 255).astype(np.uint8)
    img = Image.fromarray(arr, "RGB").convert("RGBA")
    ov = Image.new("RGBA", (W, H), (0, 0, 0, 0)); dr = ImageDraw.Draw(ov)
    def X(v): return int(round(v * S))
    acc = (0, 200, 219); fr = (42, 84, 120)
    # 技术网格（非常淡，避免干扰卡片文字）
    for x in range(0, dv + 1, 50):
        dr.line([(X(x), 0), (X(x), H)], fill=(70, 120, 160, 12), width=max(1, int(round(0.7 * S))))
    for yy in range(0, L["dh"] + 1, 50):
        dr.line([(0, X(yy)), (W, X(yy))], fill=(70, 120, 160, 9), width=max(1, int(round(0.7 * S))))
    # 斜向科技切线
    for k, (x0, y0, x1, y1, a) in enumerate([
        (0, 76, 180, 0, 26), (dv, 120, dv - 240, L["dh"], 22),
        (0, L["dh"] - 120, 210, L["dh"], 24), (dv - 170, 0, dv, 100, 20)]):
        dr.line([(X(x0), X(y0)), (X(x1), X(y1))], fill=(*acc, a), width=max(1, int(round(0.9 * S))))
    # 顶部与底部细光线
    dr.line([(0, X(L["topH"])), (W, X(L["topH"]))], fill=(*fr, 170), width=max(1, int(round(1.0 * S))))
    dr.line([(0, X(L["topH"]) + max(1, int(round(1.0 * S)))), (W, X(L["topH"]) + max(1, int(round(1.0 * S))))],
            fill=(*acc, 45), width=max(1, int(round(0.7 * S))))
    # 外框与四角折线（与 EntryView 画布装饰一致）
    dr.rounded_rectangle([X(6), X(6), X(dv - 6), X(L["dh"] - 6)], radius=X(12), outline=(*fr, 95),
                         width=max(1, int(round(1.0 * S))))
    for (cx, cy, sx, sy) in [(10, 10, 1, 1), (dv - 10, 10, -1, 1), (10, L["dh"] - 10, 1, -1), (dv - 10, L["dh"] - 10, -1, -1)]:
        dr.line([(X(cx), X(cy)), (X(cx + sx * 24), X(cy))], fill=(*acc, 155), width=max(1, int(round(1.4 * S))))
        dr.line([(X(cx), X(cy)), (X(cx), X(cy + sy * 15))], fill=(*acc, 155), width=max(1, int(round(1.4 * S))))
    # 右上 / 左下点阵装饰
    for (bx, by, cols, rows) in [(dv - 164, 78, 10, 4), (24, L["dh"] - 68, 8, 3)]:
        for r in range(rows):
            for c in range(cols):
                px = X(bx + c * 12); py = X(by + r * 12)
                rr = max(1, int(round(1.2 * S)))
                dr.ellipse([px - rr, py - rr, px + rr, py + rr], fill=(*acc, 85 if (r + c) % 3 == 0 else 42))
    # 左侧与右侧窄渐变装饰条
    dr.rectangle([X(0), X(L["topH"] + 1), X(4), X(L["bottomY"])], fill=(*acc, 22))
    dr.rectangle([X(dv - 4), X(L["topH"] + 1), X(dv), X(L["bottomY"])], fill=(*acc, 18))
    img = Image.alpha_composite(img, ov).convert("RGB")
    return img

def gen_entry_bgs(only=None):
    for name, W, H, mode_name in ENTRY_TARGETS:
        if only and not any(o in name for o in only): continue
        path = os.path.join(OUT, name)
        save_webp(render_entry_bg(W, H, mode_name), path, 90)
        print(name, W, H, os.path.getsize(path))

# 供外部脚本调用
if __name__ == "__main__" and os.environ.get("GEN_ENTRY_BG") == "1":
    gen_entry_bgs(sys.argv[1:] if len(sys.argv) > 1 else None)
