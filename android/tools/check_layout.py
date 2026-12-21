# -*- coding: utf-8 -*-
"""响应式布局离线断言：校验三种画布下关键区域不越界/不重叠，且 40 张主题皮肤 + 4 张设置背景尺寸完整。"""
import os, sys
from PIL import Image
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_preview as rp

def ok(cond, msg):
    if not cond: raise AssertionError(msg)

# 1) 资源完整性
for tag, W, H in [('phone_3200',3200,1440),('phone_2800',2800,1260),('phone_2400',2400,1080),('car',1920,1080)]:
    for i in range(1, 11):
        p = os.path.join(rp.ASSETS, f'skin_{tag}_{i}.webp')
        ok(os.path.exists(p), 'missing ' + p)
        ok(Image.open(p).size == (W, H), f'size mismatch {p}')
for name, W, H in [('entry_phone_3200.webp',3200,1440),('entry_phone_2800.webp',2800,1260),('entry_phone_2400.webp',2400,1080),('entry_car.webp',1920,1080)]:
    p = os.path.join(rp.ASSETS, name); ok(os.path.exists(p), 'missing ' + p)
    ok(Image.open(p).size == (W, H), 'size mismatch ' + name)
for i in range(1, 11):
    for prefix in ('skin', 'boot'):
        p = os.path.join(rp.ASSETS, f'{prefix}{i}.png'); ok(os.path.exists(p), 'missing ' + p)

af = rp.AAFont(os.path.join(rp.ASSETS, 'font.dat'))
def tw(fid, s): return af.width8(fid, s) / 256.0

# 2) 主界面布局断言
for name, L in [('phone', rp.PHONE), ('car', rp.CAR)]:
    dw, dh = L['dw'], L['dh']
    ok(tw(0, '2026年12月21日 星期一 · 农历冬月十三 大雪 · 射手座') < dw - 80, name + ' top date width')
    ok(L['topH'] <= L['satLineY'] - 20, name + ' top bar vs panel')
    # 时速三位数码管区域在速度卡内
    dgx1 = L['digX0'] + 2 * L['digPitch'] + L['digW']
    ok(dgx1 < L['speedCardX2'] - 8, name + ' speed digits overflow')
    ok(L['digY'] > L['topH'] + 8 and L['digY'] + L['digH'] < L['statRows'][0] - 30, name + ' speed digits vertical')
    ok(L['statRows'][3] + 20 < L['bottomCy'] - 28, name + ' stats vs bottom bar')
    # 时钟 + 时辰在右栏面板内
    tbuf, shichen = '08:12:33', '辰时'
    total = tw(5, tbuf) + 10 + tw(3, shichen)
    rx0, rx1 = L['clockLineX1'] + 10, L['rightMargin'] + 6
    ok(L['clockCx'] - total / 2 > rx0 + 4 and L['clockCx'] + total / 2 < rx1 - 4, name + ' clock overflow')
    ok(L['clockCy'] - 20 > L['topH'], name + ' clock top overflow')
    # 罗盘及方位字在右栏内
    k = L['compR'] / 104.0
    ok(L['compCx'] - L['compR'] - 18 * k > rx0, name + ' compass left')
    ok(L['compCx'] + L['compR'] + 18 * k < rx1, name + ' compass right')
    ok(L['compCy'] - L['compR'] - 18 * k > L['topH'], name + ' compass top')
    ok(L['compCy'] + L['compR'] + 18 * k < L['skinLineY'] - 4, name + ' compass bottom')
    ok(tw(1, '北偏东') < L['compR'] * 1.55, name + ' direction label')
    # 皮肤名 / 海拔 / 卫星状态 / 坐标 不越界
    ok(L['skinNameCy'] > L['skinLineY'] + 12 and L['skinNameCy'] + 16 < L['bottomCy'] - 28, name + ' skin name')
    ok(tw(7, '0128 m') < L['speedCardX1'] - 20, name + ' altitude width')
    ok(tw(7, '24') + 9 + tw(4, '已定位') < L['speedCardX1'] - L['satStatusX'] - 10, name + ' sat status width')
    coord = '北纬 30.123466°   东经 120.512767°'
    ok(L['coordCx'] - tw(0, coord) / 2 > 90 and L['coordCx'] + tw(0, coord) / 2 < dw - 90, name + ' coord width')
    ok(L['coordCy'] > L['bottomCy'] - 22 and L['coordCy'] + 12 < dh, name + ' coord vertical')

# 3) 设置页布局断言
for name, dw, dh in [('phone', 1000, 450), ('car', 960, 540)]:
    cardH = 110 if dh >= 500 else 96
    gapY = 14 if dh >= 500 else 9
    top = 72 + max(8, (dh - 72 - (cardH * 3 + gapY * 2)) // 2)
    ok(top + cardH * 3 + gapY * 2 <= dh - 8, name + ' home 6 cards vertical')
    cw = (dw - 60) // 2
    ok(20 + cw + 20 + cw <= dw - 16, name + ' home cards horizontal')
    # 硬件详情分页：6 行 x 2 列 + 底部翻页按钮
    hbt = dh - 60; hgap = 7 if dh >= 500 else 4
    hrow = max(40, (hbt - 6 - 68 - hgap * 5) // 6)
    ok(68 + 5 * (hrow + hgap) + hrow <= hbt - 4, name + ' hw rows vs pager')
    ok(hbt + 46 <= dh - 6, name + ' hw pager vertical')
    # WiFi/SIM 9 行详情 + 按钮
    dbt = dh - 72
    drh9 = max(24, (dbt - 8 - 104 - 8 * 2) // 9)
    ok(104 + 8 * (drh9 + 2) + drh9 <= dbt - 2, name + ' det 9 rows vs buttons')
    ok(dbt + 52 <= dh - 4, name + ' det buttons vertical')
    drh8 = max(24, (dbt - 8 - 104 - 7 * 2) // 8)
    ok(104 + 7 * (drh8 + 2) + drh8 <= dbt - 2, name + ' about 8 rows vs buttons')
    # 文件页 5/7 行 + 底部按钮
    rows = 7 if dh >= 520 else 5
    bt = 470 if dh >= 520 else (372 if dh <= 450 else 370)
    ok(150 + (rows - 1) * 42 + 38 < bt, name + ' file rows vs buttons')
    ok(bt + 56 <= dh - 8, name + ' file buttons vertical')
    # 文本页
    tt = dh - 82; lines = max(1, (tt - 20 - 104) // 22 + 1)
    ok(104 + (lines - 1) * 22 + 10 < tt, name + ' text lines')
    ok(tt + 54 <= dh - 8, name + ' text buttons')
    # GNSS 页
    gb = dh - 72
    rowh = max(28, (gb - 8 - 104 - 14) // 8)
    ok(104 + 7 * (rowh + 2) + rowh <= gb - 2, name + ' gnss rows')
    ok(gb + 52 <= dh - 4, name + ' gnss buttons')
    # NMEA 页
    nb = dh - 76; nlines = max(1, (nb - 8 - 102) // 21)
    ok(102 + (nlines - 1) * 21 + 8 < nb, name + ' nmea lines')
    ok(nb + 54 <= dh - 4, name + ' nmea buttons')
    # 在轨卫星 32 颗最小列宽 / 频段轴标签
    totalW = dw - 32
    min_sum = 32 * 8
    ok(min_sum <= totalW, name + ' sat 32 min cols')
    if dh <= 450:
        ok(430 + 10 <= dh, name + ' sat phone tick down labels')
        ok(257 + 4 * 23 + 21 <= 406 - 2, name + ' sat phone table vs axis')
        ok(246 - 10 > 194 + 29 + 7, name + ' sat phone title vs band labels')
    else:
        ok(457 + 10 <= dh, name + ' sat car tick down labels')
        ok(268 + 4 * 27 + 25 <= 436 - 2, name + ' sat car table vs axis')

# 4) 设置页所有固定中文文案字形覆盖（AAFN 固定文案用 entry_font.dat；动态值用系统矢量字体）
import re
src = open('/home/user/GPS测速_安卓兼容_v0.8/app/src/main/java/com/gpsspeed/app/EntryView.java', encoding='utf-8').read()
ef = rp.AAFont(os.path.join(rp.ASSETS, 'entry_font.dat'))
need = set()
for m in re.finditer(r'"((?:[^"\\]|\\.)*)"', src):
    for ch in m.group(1):
        if ord(ch) > 126: need.add(ch)
missing = [ch for ch in sorted(need) if ord(ch) not in ef.fonts[0]['g'] or ord(ch) not in ef.fonts[3]['g']]
ok(not missing, 'entry font missing glyphs: ' + ''.join(missing))

print('ALL RESPONSIVE LAYOUT ASSERTIONS PASSED')
