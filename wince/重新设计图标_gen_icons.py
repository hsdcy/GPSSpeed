# -*- coding: utf-8 -*-
"""生成 WinCE 统一品牌图标（16/24/32/48/64 多尺寸 ICO）。

设计：深海军蓝圆角底 + 青色 270° 速度弧 + 白色指针 + 绿色 GPS 定位点。
输出：脚本同目录 图标/gps.ico、图标/box.ico。
依赖：Pillow（PIL）。
"""
import math
import os

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
OUT_DIR = os.path.join(HERE, '图标')
os.makedirs(OUT_DIR, exist_ok=True)

# 与 Android 图标一致的 108 逻辑坐标
C_CENTER = (54.0, 49.0)
C_RADIUS = 23.2
C_STROKE = 5.2
DOT_CENTER = (54.0, 73.2)
DOT_RADIUS = 3.3
HUB_RADIUS = 5.1
NEEDLE_LEN = 15.2


def render_icon(size=64):
    ss = 12
    unit = 108.0
    full = int(unit * ss)
    y = np.linspace(0.0, 1.0, full, dtype=np.float32)[:, None, None]
    top = np.array([14, 52, 108], dtype=np.float32)[None, None, :]
    bot = np.array([3, 12, 28], dtype=np.float32)[None, None, :]
    arr = (top * (1 - y) + bot * y).repeat(full, axis=1).astype(np.uint8)
    yy, xx = np.mgrid[0:full, 0:full].astype(np.float32)
    dist = np.sqrt((xx - 54 * ss) ** 2 + (yy - 48 * ss) ** 2) / (42.0 * ss)
    glow = np.clip(1.0 - dist, 0.0, 1.0) ** 2 * 0.18
    arr = np.clip(arr.astype(np.float32) + glow[..., None] * np.array([34, 200, 240], dtype=np.float32), 0, 255).astype(np.uint8)
    img = Image.fromarray(arr, 'RGB').convert('RGBA')
    dr = ImageDraw.Draw(img)
    P = lambda p: (p[0] * ss, p[1] * ss)

    pts = [P((C_CENTER[0] + C_RADIUS * math.cos(math.radians(135 + 270 * i / 120)),
              C_CENTER[1] + C_RADIUS * math.sin(math.radians(135 + 270 * i / 120)))) for i in range(121)]
    w = int(round(C_STROKE * ss))
    dr.line(pts, fill=(34, 200, 240, 255), width=w, joint='curve')
    for p in (pts[0], pts[-1]):
        r = w / 2.0
        dr.ellipse([p[0] - r, p[1] - r, p[0] + r, p[1] + r], fill=(34, 200, 240, 255))

    for i in range(5):
        a = math.radians(180 + i * 45)
        r1, r2 = 15.4, 18.7
        p1 = P((C_CENTER[0] + r1 * math.cos(a), C_CENTER[1] + r1 * math.sin(a)))
        p2 = P((C_CENTER[0] + r2 * math.cos(a), C_CENTER[1] + r2 * math.sin(a)))
        tw = max(1, int(round(1.35 * ss)))
        dr.line([p1, p2], fill=(216, 247, 255, 165), width=tw)
        for p in (p1, p2):
            rr = tw / 2.0
            dr.ellipse([p[0] - rr, p[1] - rr, p[0] + rr, p[1] + rr], fill=(216, 247, 255, 165))

    a = math.radians(-45)
    dx, dy = math.cos(a), math.sin(a)
    px, py = -dy, dx
    cx, cy = C_CENTER
    tip = (cx + dx * NEEDLE_LEN, cy + dy * NEEDLE_LEN)
    b1 = (cx - dx * 4.2 + px * 2.15, cy - dy * 4.2 + py * 2.15)
    b2 = (cx - dx * 4.2 - px * 2.15, cy - dy * 4.2 - py * 2.15)
    dr.polygon([P(tip), P(b1), P(b2)], fill=(244, 252, 255, 255))

    def circle(p, r, fill=None, outline=None, width=0):
        c = P(p); rr = r * ss
        if fill:
            dr.ellipse([c[0] - rr, c[1] - rr, c[0] + rr, c[1] + rr], fill=fill)
        if outline and width:
            ww = max(1, int(round(width * ss)))
            dr.ellipse([c[0] - rr, c[1] - rr, c[0] + rr, c[1] + rr], outline=outline, width=ww)

    circle(C_CENTER, HUB_RADIUS, fill=(7, 26, 52, 255), outline=(34, 200, 240, 255), width=2.1)
    circle(C_CENTER, 2.0, fill=(244, 252, 255, 255))
    circle(DOT_CENTER, DOT_RADIUS + 1.55, fill=(7, 26, 52, 255))
    circle(DOT_CENTER, DOT_RADIUS, fill=(62, 224, 160, 255))

    pad = 18 * ss
    crop = img.crop((pad, pad, full - pad, full - pad)).resize((size, size), Image.LANCZOS)
    mask = Image.new('L', (size * 4, size * 4), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, size * 4 - 1, size * 4 - 1], radius=int(size * 4 * 0.22), fill=255)
    mask = mask.resize((size, size), Image.LANCZOS)
    out = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    out.paste(crop, (0, 0), mask)
    return out


def main():
    base = render_icon(64)
    out = os.path.join(OUT_DIR, 'gps.ico')
    base.save(out, format='ICO', sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64)])
    base.save(os.path.join(OUT_DIR, 'box.ico'), format='ICO', sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64)])
    print('wrote', out)


if __name__ == '__main__':
    main()
