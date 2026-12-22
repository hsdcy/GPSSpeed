# -*- coding: utf-8 -*-
"""Generate unified GPSSpeed brand icons (Android mipmaps + adaptive vectors + WinCE ICO + site favicon).

Concept: deep navy rounded square + cyan 270-degree speedometer arc + white needle + green GPS dot.
No external inputs required: Pillow only.
"""
import math
import os
import shutil

import numpy as np
from PIL import Image, ImageDraw

BASE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ROOT = os.path.dirname(BASE)
RES = os.path.join(BASE, 'app', 'src', 'main', 'res')
WINCE_ICONS = os.path.join(ROOT, 'wince', '图标')
DOCS_ASSETS = os.path.join(ROOT, 'docs', 'assets')

# Logical icon space: 108 x 108 (Android adaptive viewport). Legacy icon shows the central 72 x 72 crop.
C_CENTER = (54.0, 49.0)
C_RADIUS = 23.2
C_STROKE = 5.2
DOT_CENTER = (54.0, 73.2)
DOT_RADIUS = 3.3
HUB_RADIUS = 5.1
NEEDLE_LEN = 15.2
COL_BG_TOP = (14, 52, 108)
COL_BG_BOT = (3, 12, 28)
COL_CYAN = (34, 200, 240)
COL_NEEDLE = (244, 252, 255)
COL_DOT = (62, 224, 160)
COL_HUB_DARK = (7, 26, 52)
COL_TICK = (216, 247, 255)


def arc_points(cx, cy, r, a0, a1, n=96):
    pts = []
    for i in range(n + 1):
        a = math.radians(a0 + (a1 - a0) * i / n)
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts


def poly_circle(cx, cy, r, n=72):
    pts = []
    for i in range(n):
        a = 2 * math.pi * i / n
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return 'M%.2f,%.2f ' % pts[0] + ' '.join('L%.2f,%.2f' % p for p in pts[1:]) + ' Z'


def poly_line_path(pts):
    return 'M%.2f,%.2f ' % pts[0] + ' '.join('L%.2f,%.2f' % p for p in pts[1:])


def render_master_png(size=1024):
    """Render the legacy square icon at high supersampling, then crop the 72-unit safe frame."""
    unit = 108.0
    ss = 16
    full = int(unit * ss)
    # vertical gradient background
    y = np.linspace(0.0, 1.0, full, dtype=np.float32)[:, None, None]
    top = np.array(COL_BG_TOP, dtype=np.float32)[None, None, :]
    bot = np.array(COL_BG_BOT, dtype=np.float32)[None, None, :]
    arr = (top * (1 - y) + bot * y).repeat(full, axis=1).astype(np.uint8)
    # subtle radial glow behind the gauge
    yy, xx = np.mgrid[0:full, 0:full].astype(np.float32)
    gx, gy = 54.0 * ss, 48.0 * ss
    dist = np.sqrt((xx - gx) ** 2 + (yy - gy) ** 2) / (42.0 * ss)
    glow = np.clip(1.0 - dist, 0.0, 1.0) ** 2 * 0.18
    arr = np.clip(arr.astype(np.float32) + glow[..., None] * np.array([34, 200, 240], dtype=np.float32), 0, 255).astype(np.uint8)
    img = Image.fromarray(arr, 'RGB').convert('RGBA')
    dr = ImageDraw.Draw(img)

    def P(p):
        return (p[0] * ss, p[1] * ss)

    # gauge arc 135° -> 405° (270° sweep, open bottom)
    pts = [P(p) for p in arc_points(C_CENTER[0], C_CENTER[1], C_RADIUS, 135, 405, 120)]
    w = int(round(C_STROKE * ss))
    dr.line(pts, fill=COL_CYAN + (255,), width=w, joint='curve')
    for p in (pts[0], pts[-1]):
        r = w / 2.0
        dr.ellipse([p[0] - r, p[1] - r, p[0] + r, p[1] + r], fill=COL_CYAN + (255,))

    # 5 ticks inside arc
    for i in range(5):
        ang = math.radians(180 + i * 45)
        r1, r2 = 15.4, 18.7
        p1 = P((C_CENTER[0] + r1 * math.cos(ang), C_CENTER[1] + r1 * math.sin(ang)))
        p2 = P((C_CENTER[0] + r2 * math.cos(ang), C_CENTER[1] + r2 * math.sin(ang)))
        tw = max(1, int(round(1.35 * ss)))
        dr.line([p1, p2], fill=COL_TICK + (165,), width=tw)
        for p in (p1, p2):
            rr = tw / 2.0
            dr.ellipse([p[0] - rr, p[1] - rr, p[0] + rr, p[1] + rr], fill=COL_TICK + (165,))

    # needle pointing up-right (315° in screen coordinates)
    ang = math.radians(-45)
    dx, dy = math.cos(ang), math.sin(ang)
    px, py = -dy, dx
    tip = (C_CENTER[0] + dx * NEEDLE_LEN, C_CENTER[1] + dy * NEEDLE_LEN)
    b1 = (C_CENTER[0] - dx * 4.2 + px * 2.15, C_CENTER[1] - dy * 4.2 + py * 2.15)
    b2 = (C_CENTER[0] - dx * 4.2 - px * 2.15, C_CENTER[1] - dy * 4.2 - py * 2.15)
    dr.polygon([P(tip), P(b1), P(b2)], fill=COL_NEEDLE + (255,))

    # hub
    cx, cy = C_CENTER
    def circle(r, fill=None, outline=None, width=0):
        rgb = fill or outline
        c = P((cx, cy))
        rr = r * ss
        if fill:
            dr.ellipse([c[0] - rr, c[1] - rr, c[0] + rr, c[1] + rr], fill=fill + (255,))
        if outline and width:
            ww = max(1, int(round(width * ss)))
            dr.ellipse([c[0] - rr, c[1] - rr, c[0] + rr, c[1] + rr], outline=outline + (255,), width=ww)
    circle(HUB_RADIUS, fill=COL_HUB_DARK, outline=COL_CYAN, width=2.1)
    circle(2.0, fill=COL_NEEDLE)

    # green GPS dot at bottom center with dark separation ring
    dc = P(DOT_CENTER)
    def dot(r, fill):
        rr = r * ss
        dr.ellipse([dc[0] - rr, dc[1] - rr, dc[0] + rr, dc[1] + rr], fill=fill + (255,))
    dot(DOT_RADIUS + 1.55, COL_HUB_DARK)
    dot(DOT_RADIUS, COL_DOT)

    # crop central 72x72 of the 108-unit canvas, then resize
    pad = 18 * ss
    crop = img.crop((pad, pad, full - pad, full - pad))
    return crop.resize((size, size), Image.LANCZOS)


def rounded_mask(size, radius_ratio=0.22):
    m = Image.new('L', (size * 4, size * 4), 0)
    r = int(size * 4 * radius_ratio)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, size * 4 - 1, size * 4 - 1], radius=r, fill=255)
    return m.resize((size, size), Image.LANCZOS)


def circle_mask(size):
    m = Image.new('L', (size * 4, size * 4), 0)
    ImageDraw.Draw(m).ellipse([0, 0, size * 4 - 1, size * 4 - 1], fill=255)
    return m.resize((size, size), Image.LANCZOS)


def make_legacy(size, round_icon=False):
    base = render_master_png(size)
    mask = circle_mask(size) if round_icon else rounded_mask(size)
    out = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    out.paste(base, (0, 0), mask)
    return out


def write_adaptive_vectors():
    dr = os.path.join(RES, 'drawable')
    os.makedirs(dr, exist_ok=True)
    arc = poly_line_path(arc_points(C_CENTER[0], C_CENTER[1], C_RADIUS, 135, 405, 96))
    ticks = []
    for i in range(5):
        ang = math.radians(180 + i * 45)
        r1, r2 = 15.4, 18.7
        p1 = (C_CENTER[0] + r1 * math.cos(ang), C_CENTER[1] + r1 * math.sin(ang))
        p2 = (C_CENTER[0] + r2 * math.cos(ang), C_CENTER[1] + r2 * math.sin(ang))
        ticks.append('    <path android:pathData="M%.2f,%.2f L%.2f,%.2f" android:strokeColor="#D8F7FF" android:strokeAlpha="0.65" android:strokeWidth="1.35" android:strokeLineCap="round" android:fillColor="#00000000" />' % (p1[0], p1[1], p2[0], p2[1]))
    ang = math.radians(-45)
    dx, dy = math.cos(ang), math.sin(ang)
    px, py = -dy, dx
    cx, cy = C_CENTER
    tip = (cx + dx * NEEDLE_LEN, cy + dy * NEEDLE_LEN)
    b1 = (cx - dx * 4.2 + px * 2.15, cy - dy * 4.2 + py * 2.15)
    b2 = (cx - dx * 4.2 - px * 2.15, cy - dy * 4.2 - py * 2.15)
    needle = 'M%.2f,%.2f L%.2f,%.2f L%.2f,%.2f Z' % (tip[0], tip[1], b1[0], b1[1], b2[0], b2[1])
    dcx, dcy = DOT_CENTER
    fg = f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="{arc}" android:strokeColor="#22C8F0" android:strokeWidth="5.2" android:strokeLineCap="round" android:fillColor="#00000000" />
{chr(10).join(ticks)}
    <path android:pathData="{needle}" android:fillColor="#F4FCFF" />
    <path android:pathData="{poly_circle(cx, cy, HUB_RADIUS)}" android:fillColor="#071A34" />
    <path android:pathData="{poly_circle(cx, cy, HUB_RADIUS - 1.0)}" android:strokeColor="#22C8F0" android:strokeWidth="2.1" android:fillColor="#00000000" />
    <path android:pathData="{poly_circle(cx, cy, 2.0)}" android:fillColor="#F4FCFF" />
    <path android:pathData="{poly_circle(dcx, dcy, DOT_RADIUS + 1.55)}" android:fillColor="#071A34" />
    <path android:pathData="{poly_circle(dcx, dcy, DOT_RADIUS)}" android:fillColor="#3EE0A0" />
</vector>
'''
    open(os.path.join(dr, 'ic_launcher_fg.xml'), 'w', encoding='utf-8').write(fg)
    # Monochrome layer: same silhouette, solid white (system tints it)
    mono = f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="{arc}" android:strokeColor="#FFFFFF" android:strokeWidth="5.2" android:strokeLineCap="round" android:fillColor="#00000000" />
{chr(10).join(t.replace('#D8F7FF', '#FFFFFF').replace('android:strokeAlpha="0.65" ', '') for t in ticks)}
    <path android:pathData="{needle}" android:fillColor="#FFFFFF" />
    <path android:pathData="{poly_circle(cx, cy, HUB_RADIUS)}" android:fillColor="#FFFFFF" />
    <path android:pathData="{poly_circle(dcx, dcy, DOT_RADIUS + 1.0)}" android:fillColor="#FFFFFF" />
</vector>
'''
    open(os.path.join(dr, 'ic_launcher_mono.xml'), 'w', encoding='utf-8').write(mono)
    bg = '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <gradient android:type="linear" android:angle="270"
        android:startColor="#0E346C" android:endColor="#030C1C" />
</shape>
'''
    open(os.path.join(dr, 'ic_launcher_bg.xml'), 'w', encoding='utf-8').write(bg)
    for v26 in ('mipmap-anydpi-v26',):
        d = os.path.join(RES, v26); os.makedirs(d, exist_ok=True)
        xml = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_bg" />
    <foreground android:drawable="@drawable/ic_launcher_fg" />
</adaptive-icon>
'''
        for fn in ('ic_launcher.xml', 'ic_launcher_round.xml'):
            open(os.path.join(d, fn), 'w', encoding='utf-8').write(xml)
    d33 = os.path.join(RES, 'mipmap-anydpi-v33'); os.makedirs(d33, exist_ok=True)
    xml33 = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_bg" />
    <foreground android:drawable="@drawable/ic_launcher_fg" />
    <monochrome android:drawable="@drawable/ic_launcher_mono" />
</adaptive-icon>
'''
    for fn in ('ic_launcher.xml', 'ic_launcher_round.xml'):
        open(os.path.join(d33, fn), 'w', encoding='utf-8').write(xml33)


def write_site_assets(master512):
    os.makedirs(DOCS_ASSETS, exist_ok=True)
    master512.save(os.path.join(DOCS_ASSETS, 'icon-512.png'), optimize=True)
    svg = f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">
  <defs>
    <linearGradient id="bg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#0E346C"/><stop offset="1" stop-color="#030C1C"/></linearGradient>
  </defs>
  <rect width="108" height="108" rx="24" fill="url(#bg)"/>
  <path d="{poly_line_path(arc_points(C_CENTER[0], C_CENTER[1], C_RADIUS, 135, 405, 96))}" fill="none" stroke="#22C8F0" stroke-width="5.2" stroke-linecap="round"/>
  <path d="M{54 + 0.7071 * NEEDLE_LEN:.2f},{49 - 0.7071 * NEEDLE_LEN:.2f} L{54 + 0.7071 * 4.2 + 0.7071 * 2.15:.2f},{49 + 0.7071 * 4.2 + 0.7071 * 2.15:.2f} L{54 + 0.7071 * 4.2 - 0.7071 * 2.15:.2f},{49 + 0.7071 * 4.2 - 0.7071 * 2.15:.2f} Z" fill="#F4FCFF"/>
  <circle cx="54" cy="49" r="5.1" fill="#071A34" stroke="#22C8F0" stroke-width="2.1"/>
  <circle cx="54" cy="49" r="2" fill="#F4FCFF"/>
  <circle cx="54" cy="73.2" r="4.85" fill="#071A34"/>
  <circle cx="54" cy="73.2" r="3.3" fill="#3EE0A0"/>
</svg>
'''
    open(os.path.join(DOCS_ASSETS, 'favicon.svg'), 'w', encoding='utf-8').write(svg)


def main():
    dens = {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}
    for name, sz in dens.items():
        d = os.path.join(RES, 'mipmap-' + name)
        os.makedirs(d, exist_ok=True)
        make_legacy(sz, False).save(os.path.join(d, 'ic_launcher.png'), optimize=True)
        make_legacy(sz, True).save(os.path.join(d, 'ic_launcher_round.png'), optimize=True)
    write_adaptive_vectors()
    master1024 = make_legacy(1024, False)
    master512 = make_legacy(512, False)
    master512.save('/tmp/gpsspeed_icon_master.png', optimize=True)
    write_site_assets(master512)
    # WinCE icons (same brand mark for main app and settings launcher)
    os.makedirs(WINCE_ICONS, exist_ok=True)
    ico_sizes = [(16, 16), (24, 24), (32, 32), (48, 48), (64, 64)]
    ico_base = make_legacy(64, False)
    ico_base.save(os.path.join(WINCE_ICONS, 'gps.ico'), format='ICO', sizes=ico_sizes)
    shutil.copyfile(os.path.join(WINCE_ICONS, 'gps.ico'), os.path.join(WINCE_ICONS, 'box.ico'))
    print('icons generated; master512=/tmp/gpsspeed_icon_master.png')


if __name__ == '__main__':
    main()
