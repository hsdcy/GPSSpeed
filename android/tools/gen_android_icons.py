# -*- coding: utf-8 -*-
"""生成安卓启动图标：沿用新版速度表盘+地球母版 master_gps.png，
   输出旧版各密度 mipmap、圆形图标，以及 Android 8+ 自适应图标（渐变底 + 速度表盘矢量前景）。"""
import math, os, shutil
from PIL import Image, ImageDraw

BASE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(BASE, 'app/src/main/res')
MASTER = '/home/user/xfer/icons/master_gps.png'

def ensure(d): os.makedirs(d, exist_ok=True)

master = Image.open(MASTER).convert('RGBA')
assert master.size == (512, 512)
dens = {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}

# 1) 传统方形圆角图标 + 圆形图标
for name, sz in dens.items():
    d = os.path.join(RES, 'mipmap-' + name); ensure(d)
    ic = master.resize((sz, sz), Image.LANCZOS)
    ic.save(os.path.join(d, 'ic_launcher.png'), optimize=True)
    # 圆形版本：先用深蓝底补满母版透明圆角，再圆形裁切（旧启动器也显示为完整正圆）
    ic4 = master.resize((sz * 4, sz * 4), Image.LANCZOS)
    base4 = Image.new('RGBA', (sz * 4, sz * 4), (4, 13, 29, 255))
    base4.alpha_composite(ic4)
    mask4 = Image.new('L', (sz * 4, sz * 4), 0)
    ImageDraw.Draw(mask4).ellipse([0, 0, sz * 4 - 1, sz * 4 - 1], fill=255)
    bg = Image.new('RGBA', (sz * 4, sz * 4), (0, 0, 0, 0))
    bg.paste(base4, (0, 0), mask4)
    bg = bg.resize((sz, sz), Image.LANCZOS)
    bg.save(os.path.join(d, 'ic_launcher_round.png'), optimize=True)

# 2) 自适应图标（API 26+）
d26 = os.path.join(RES, 'mipmap-anydpi-v26'); ensure(d26)
xml = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_bg" />
    <foreground android:drawable="@drawable/ic_launcher_fg" />
</adaptive-icon>
'''
for fn in ('ic_launcher.xml', 'ic_launcher_round.xml'):
    open(os.path.join(d26, fn), 'w', encoding='utf-8').write(xml)

dr = os.path.join(RES, 'drawable'); ensure(dr)
open(os.path.join(dr, 'ic_launcher_bg.xml'), 'w', encoding='utf-8').write('''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <gradient android:type="linear" android:angle="270"
        android:startColor="#0E346C" android:endColor="#030C1C" />
</shape>
''')

def poly_circle(cx, cy, r, n=72):
    pts = []
    for i in range(n):
        a = 2 * math.pi * i / n
        x = cx + r * math.cos(a); y = cy + r * math.sin(a)
        pts.append((x, y))
    s = 'M%.2f,%.2f ' % pts[0] + ' '.join('L%.2f,%.2f' % p for p in pts[1:]) + ' Z'
    return s

def arc_path(cx, cy, r, a0, a1, n=80):
    pts = []
    for i in range(n + 1):
        a = math.radians(a0 + (a1 - a0) * i / n)
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return 'M%.2f,%.2f ' % pts[0] + ' '.join('L%.2f,%.2f' % p for p in pts[1:])

def line_path(x1, y1, x2, y2):
    return 'M%.2f,%.2f L%.2f,%.2f' % (x1, y1, x2, y2)

cx, cy = 54.0, 44.0
paths = []
# 表盘暗色圆面
paths.append('<path android:pathData="%s" android:fillColor="#061A36" />' % poly_circle(cx, cy, 27.5))
# 外圈弧 150→390
paths.append('<path android:pathData="%s" android:strokeColor="#2FD4FF" android:strokeWidth="4.4" android:strokeLineCap="round" android:fillColor="#00000000" />' % arc_path(cx, cy, 25.0, 150, 390))
# 刻度
for i in range(11):
    ang = math.radians(150 + 240 * i / 10.0)
    r1 = 18.2
    r2 = 22.0 if i % 5 else 23.2
    w = 2.0 if i % 5 else 2.8
    x1, y1 = cx + r1 * math.cos(ang), cy + r1 * math.sin(ang)
    x2, y2 = cx + r2 * math.cos(ang), cy + r2 * math.sin(ang)
    paths.append('<path android:pathData="%s" android:strokeColor="#ECFBFF" android:strokeWidth="%.2f" android:strokeLineCap="round" android:fillColor="#00000000" />' % (line_path(x1, y1, x2, y2), w))
# 指针（橙红）指向右上
ang = math.radians(316)
tipx, tipy = cx + 20.0 * math.cos(ang), cy + 20.0 * math.sin(ang)
angb = ang + math.radians(90)
bw = 3.6
bx, by = cx - 2.8 * math.cos(ang), cy - 2.8 * math.sin(ang)
p1 = (tipx, tipy)
p2 = (bx + bw * math.cos(angb), by + bw * math.sin(angb))
p3 = (cx - 6.5 * math.cos(ang), cy - 6.5 * math.sin(ang))
p4 = (bx - bw * math.cos(angb), by - bw * math.sin(angb))
paths.append('<path android:pathData="M%.2f,%.2f L%.2f,%.2f L%.2f,%.2f L%.2f,%.2f Z" android:fillColor="#FF7A2E" />' % (p1 + p2 + p3 + p4))
# 轴心
paths.append('<path android:pathData="%s" android:fillColor="#F2FBFF" />' % poly_circle(cx, cy, 4.4))
paths.append('<path android:pathData="%s" android:fillColor="#0B7CC1" />' % poly_circle(cx, cy, 2.8))
paths.append('<path android:pathData="%s" android:fillColor="#7FE3FF" />' % poly_circle(cx, cy, 1.2))
# 底部地球/雷达
gx, gy, gr = 54.0, 74.0, 10.5
paths.append('<path android:pathData="%s" android:fillColor="#071A34" />' % poly_circle(gx, gy, gr))
paths.append('<path android:pathData="%s" android:strokeColor="#5AD8FF" android:strokeWidth="2.0" android:fillColor="#00000000" />' % poly_circle(gx, gy, gr))
# 经线两条
paths.append('<path android:pathData="M%.2f,%.2f C%.2f,%.2f %.2f,%.2f %.2f,%.2f" android:strokeColor="#2D88B8" android:strokeWidth="1.0" android:fillColor="#00000000" />' % (gx - 4.2, gy - gr * 0.9, gx - 6.5, gy, gx - 6.5, gy, gx - 4.2, gy + gr * 0.9))
paths.append('<path android:pathData="M%.2f,%.2f C%.2f,%.2f %.2f,%.2f %.2f,%.2f" android:strokeColor="#2D88B8" android:strokeWidth="1.0" android:fillColor="#00000000" />' % (gx + 4.2, gy - gr * 0.9, gx + 6.5, gy, gx + 6.5, gy, gx + 4.2, gy + gr * 0.9))
# 大陆绿色块（简单圆/椭圆）
for ex, ey, rx, ry, col in [(gx - 2.2, gy - 2.8, 3.0, 2.4, '#5AD27A'), (gx + 2.8, gy + 0.2, 2.6, 2.0, '#43B869'), (gx - 1.0, gy + 3.4, 2.2, 1.7, '#5AD27A')]:
    pts = []
    for i in range(24):
        a = 2 * math.pi * i / 24
        pts.append((ex + rx * math.cos(a), ey + ry * math.sin(a)))
    pd = 'M%.2f,%.2f ' % pts[0] + ' '.join('L%.2f,%.2f' % p for p in pts[1:]) + ' Z'
    paths.append('<path android:pathData="%s" android:fillColor="%s" />' % (pd, col))
# 高光弧
paths.append('<path android:pathData="%s" android:strokeColor="#9CEEFF" android:strokeWidth="1.2" android:strokeLineCap="round" android:fillColor="#00000000" />' % arc_path(gx, gy, gr - 1.6, 205, 265, 12))

fg = '''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
%s
</vector>
''' % '\n'.join('    ' + p for p in paths)
open(os.path.join(dr, 'ic_launcher_fg.xml'), 'w', encoding='utf-8').write(fg)

# 3) 通知栏白色小图标（24dp 速度表盘）
stat_paths = []
stat_paths.append('<path android:pathData="%s" android:strokeColor="#FFFFFF" android:strokeWidth="2.4" android:strokeLineCap="round" android:fillColor="#00000000" />' % arc_path(12, 13, 8.6, 150, 390, 40))
for i in range(5):
    ang = math.radians(150 + 240 * i / 4.0)
    r1, r2 = 5.8, 7.6
    stat_paths.append('<path android:pathData="%s" android:strokeColor="#FFFFFF" android:strokeWidth="1.6" android:strokeLineCap="round" android:fillColor="#00000000" />' % line_path(12 + r1 * math.cos(ang), 13 + r1 * math.sin(ang), 12 + r2 * math.cos(ang), 13 + r2 * math.sin(ang)))
stat_paths.append('<path android:pathData="%s" android:strokeColor="#FFFFFF" android:strokeWidth="2.0" android:strokeLineCap="round" android:fillColor="#00000000" />' % line_path(12, 13, 17.5, 8.2))
stat_paths.append('<path android:pathData="%s" android:fillColor="#FFFFFF" />' % poly_circle(12, 13, 1.9, 20))
stat = '''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="24" android:viewportHeight="24">
%s
</vector>
''' % '\n'.join('    ' + p for p in stat_paths)
open(os.path.join(dr, 'ic_stat_gps.xml'), 'w', encoding='utf-8').write(stat)
print('Android icons generated')
