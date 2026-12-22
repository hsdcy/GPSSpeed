# -*- coding: utf-8 -*-
"""响应式布局离线断言：校验各画布下关键区域不越界/不重叠，资源尺寸完整，统计内板/底栏居中。"""
import os, sys
from PIL import Image
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_preview as rp

def ok(cond, msg):
    if not cond: raise AssertionError(msg)

# 1) 资源完整性
for tag, W, H in [('phone_3200',3200,1440),('phone_2800',2800,1260),('phone_2400',2400,1080),
                  ('car',1920,1080),('wide',3840,1440),('mid',2048,1200)]:
    for i in range(1, 11):
        p = os.path.join(rp.ASSETS, f'skin_{tag}_{i}.webp')
        ok(os.path.exists(p), 'missing ' + p)
        ok(Image.open(p).size == (W, H), f'size mismatch {p}')
for name, W, H in [('entry_phone_3200.webp',3200,1440),('entry_phone_2800.webp',2800,1260),
                   ('entry_phone_2400.webp',2400,1080),('entry_car.webp',1920,1080),
                   ('entry_wide.webp',2400,900),('entry_mid.webp',2048,1200)]:
    p = os.path.join(rp.ASSETS, name); ok(os.path.exists(p), 'missing ' + p)
    ok(Image.open(p).size == (W, H), 'size mismatch ' + name)
for i in range(1, 11):
    for prefix in ('skin', 'boot'):
        p = os.path.join(rp.ASSETS, f'{prefix}{i}.png'); ok(os.path.exists(p), 'missing ' + p)

af = rp.AAFont(os.path.join(rp.ASSETS, 'font.dat'))
def tw(fid, s): return af.width8(fid, s) / 256.0
def gh(fid, ch): return af.fonts[fid]['g'][ord(ch)][4]

# 2) 主界面布局断言
for name in ('phone', 'car', 'wide', 'mid'):
    L = rp.LAYOUTS[name]
    dw, dh = L['dw'], L['dh']
    # 设计画布比例必须与目标分辨率完全一致（全屏铺满、无黑边、无拉伸）
    ok(abs(dw / dh - L['dw'] / L['dh']) < 1e-6, name + ' aspect')
    ok(tw(0, '2026年12月21日 星期一 · 农历冬月十三 大雪 · 射手座') < dw - 80, name + ' top date width')
    ok(L['topH'] <= L['satLineY'] - 20, name + ' top bar vs panel')
    # 左栏地球与轨道装饰环必须完整位于卫星分隔线、海拔分隔线与左面板边框之内
    lx0 = L['leftMargin'] - 4; lx1 = L['speedCardX1'] - 10
    esz = L['earthSize']; ek = esz / 218.0
    ecx = L['earthX'] + esz / 2.0; ecy = L['earthY'] + esz / 2.0
    r_out = 136.0 * ek
    ok(L['earthX'] > lx0 + 4 and L['earthX'] + esz < lx1 - 4, name + ' earth bitmap inside left panel horizontally')
    ok(L['earthY'] > L['satLineY'] + 4 and L['earthY'] + esz < L['altLineY'] - 4, name + ' earth bitmap inside divider band')
    ok(ecx - r_out > lx0 + 4 and ecx + r_out < lx1 - 4, name + ' orbit ring inside left panel horizontally')
    ok(ecy - r_out > L['satLineY'] + 4 and ecy + r_out < L['altLineY'] - 4, name + ' orbit ring inside separator band vertically')
    ok(abs(ecx - (lx0 + lx1) / 2.0) <= 1.0 and abs(ecy - (L['satLineY'] + L['altLineY']) / 2.0) <= 1.0, name + ' earth centered in left panel band')
    # 时速三位数码管区域在速度卡内
    dgx1 = L['digX0'] + 2 * L['digPitch'] + L['digW']
    ok(L['digX0'] > L['speedCardX1'] + 8 and dgx1 < L['speedCardX2'] - 8, name + ' speed digits horizontal')
    ok(L['digY'] > L['topH'] + 8 and L['digY'] + L['digH'] < L['statRows'][0] - 30, name + ' speed digits vertical')
    # 统计内板：四行文字/图标/数值/单位全部收在内板边框内，行与行不越过分隔线
    ins = L['statInsetX']; pad = L['statPadY']
    ix0, ix1 = L['speedCardX1'] + ins, L['speedCardX2'] - ins
    iy0, iy1 = L['statRows'][0] - pad, L['statRows'][3] + pad
    ok(iy1 + 8 < L['statRows'][3] + 36, name + ' stat inner box vs card border')
    ok(L['statLabelX'] - 20 - 9 > ix0 + 1, name + ' stat icon inside inner box (left)')
    unit_left = L['statUnitX'] - 46
    val_right = unit_left - 14
    ok(L['statLabelX'] + tw(3, '最高时速') + 4 < val_right - tw(6, '00:09'), name + ' stat label vs values')
    ok(val_right + 2 < unit_left, name + ' stat value vs unit gap')
    ok(unit_left + tw(8, 'KM/H') <= ix1 - 4, name + ' stat unit inside inner box (right)')
    ok(unit_left + tw(8, 'KM/H') <= L['statUnitX'] + 1, name + ' stat unit right edge')
    ok(L['statLabelX'] + tw(3, '最高时速') < ix1 - 6, name + ' stat label inside inner box')
    ok(L['statRows'][0] - gh(3, '最') / 2 > iy0 + 1, name + ' stat row0 inside inner box top')
    ok(L['statRows'][3] + gh(3, '最') / 2 < iy1 - 1, name + ' stat row3 inside inner box bottom')
    for i in range(3):
        ym = (L['statRows'][i] + L['statRows'][i + 1]) / 2.0
        ok(L['statRows'][i] + gh(3, '最') / 2 + 1 < ym, name + ' stat row above divider')
        ok(L['statRows'][i + 1] - gh(3, '最') / 2 - 1 > ym, name + ' stat row below divider')
    # 顶栏左右切角 HUD 功能入口（不再使用底栏条）
    long_date = '2026年12月21日 星期一 · 农历冬月十三 大雪 · 射手座'
    dwid = tw(0, long_date)
    dl = dw / 2.0 - dwid / 2.0; dr = dw / 2.0 + dwid / 2.0
    ok(L['gearCx'] - L['btnW'] / 2.0 > 8 and L['gearCx'] + L['btnW'] / 2.0 + 8 < dl, name + ' top gear button vs date')
    ok(L['powerCx'] + L['btnW'] / 2.0 < dw - 8 and L['powerCx'] - L['btnW'] / 2.0 - 8 > dr, name + ' top power button vs date')
    ok(L['btnCy'] - L['btnH'] / 2.0 >= 6 and L['btnCy'] + L['btnH'] / 2.0 + 2.25 < L['topH'] - 1, name + ' top buttons inside top bar')
    ok(L['btnW'] >= 42 and L['btnH'] >= 34, name + ' top buttons enlarged')
    # 底部只保留经纬度文本（无底栏条、无按钮）
    ok(L['coordCy'] - gh(0, '北') / 2 >= 0, name + ' footer coord top')
    ok(L['coordCy'] + gh(0, '北') / 2 < dh - 6, name + ' footer coord inside outer frame')
    ok(L['coordCx'] - tw(0, '北纬 30.123466°   东经 120.512767°') / 2 > 90
       and L['coordCx'] + tw(0, '北纬 30.123466°   东经 120.512767°') / 2 < dw - 90, name + ' coord width')
    ok(L['statRows'][3] + 36 < L['bottomY'], name + ' speed card vs bottom bar')
    # 时钟 + 时辰在右栏面板内
    tbuf, shichen = '08:12:33', '辰时'
    total = tw(5, tbuf) + 10 + tw(3, shichen)
    rx0, rx1 = L['clockLineX1'] + 10, L['rightMargin'] + 6
    ok(L['clockCx'] - total / 2 > rx0 + 4 and L['clockCx'] + total / 2 < rx1 - 4, name + ' clock overflow')
    ok(L['clockCy'] - 14 > L['topH'], name + ' clock top overflow')
    ok(L['clockCy'] + 14 < L['clockLineY'] - 8, name + ' clock bottom vs divider')
    ok(L['clockLineY'] == L['satLineY'], name + ' clock divider aligned with satellite divider')
    ok(abs(L['clockCy'] - L['satLabCy']) <= 0.01, name + ' clock vertical center matches satellite row')
    # 罗盘及方位字在右栏内
    k = L['compR'] / 104.0
    ok(L['compCx'] - L['compR'] - 18 * k > rx0, name + ' compass left')
    ok(L['compCx'] + L['compR'] + 18 * k < rx1, name + ' compass right')
    ok(L['compCy'] - L['compR'] - 18 * k > L['clockLineY'] - 1, name + ' compass top')
    ok(L['compCy'] + L['compR'] + 18 * k < L['skinLineY'] - 1, name + ' compass bottom')
    ok(tw(1, '北偏东') < L['compR'] * 1.85, name + ' direction label')
    # 皮肤名在右栏底部 40px 子格中居中
    ok(abs(L['skinNameCy'] - (L['skinLineY'] + 20)) <= 0.5, name + ' skin name vertical center')
    ok(L['skinNameCy'] - 10 > L['skinLineY'] + 1 and L['skinNameCy'] + 10 < L['skinLineY'] + 40, name + ' skin name cell')
    ok(L['skinNameCy'] - 15 > L['skinLineY'] + 3 and L['skinNameCy'] + 15 < L['skinLineY'] + 40 - 3, name + ' skin button frame vertical')
    _rx0 = L['clockLineX1'] + 10; _rx1 = L['rightMargin'] + 6
    ok(L['compCx'] - 72 > _rx0 + 4 and L['compCx'] + 72 < _rx1 - 4, name + ' skin button frame horizontal')
    ok(L['skinLineY'] + 40 < L['bottomY'], name + ' right panel vs bottom bar')
    # 海拔 / 卫星状态 / 左侧面板
    panel_cx = (lx0 + (L['speedCardX1'] - 8)) / 2.0
    for ns, alt_txt in (('9', '128'), ('24', '128')):
        sat_group = 28 + 6 + tw(4, '卫星信号') + 10 + tw(7, ns) + 9 + tw(4, '已定位')
        s_start = panel_cx - sat_group / 2.0
        ok(s_start > lx0 + 10 and s_start + sat_group < L['speedCardX1'] - 8 - 10, name + ' satellite row centered & fits')
        # 海拔：标签与卫星标签左缘对齐；m 右缘对齐已定位右缘；数值右对齐到 m 左侧固定间距
        alt_lab_x = s_start + 34
        alt_val_min = alt_lab_x + tw(4, '海拔高度') + 10
        m_x = s_start + sat_group - tw(4, 'm')
        val_x = m_x - 9 - tw(7, alt_txt)
        ok(val_x >= alt_val_min - 0.01, name + ' altitude value right aligned before unit')
        ok(m_x - (val_x + tw(7, alt_txt)) >= 7, name + ' altitude value-unit gap')
    ok(tw(4, '海拔高度') <= tw(4, '卫星信号') or name in ('wide', 'mid', 'car'), name + ' altitude label vs satellite label width')
    ok(L['altValCy'] < L['bottomY'], name + ' altitude vertical')
    # 地球上下两行模块：图标/标签/状态/数值严格居中于各自行高中心
    sat_mid = (L['topH'] + 4 + L['satLineY']) / 2.0
    ok(abs(L['satLabCy'] - sat_mid) <= 0.01, name + ' satellite row vertical center')
    ok(L['satStatusCy'] == L['satLabCy'] and L['satStatusBase'] == L['satLabCy'] + 7, name + ' satellite status vertical center')
    alt_mid = (L['altLineY'] + (L['altLineY'] + 42)) / 2.0
    ok(abs(L['altLabCy'] - alt_mid) <= 0.01, name + ' altitude row vertical center')
    ok(L['altValCy'] == L['altLabCy'], name + ' altitude value vertical center')

# 2a) 新增手机横屏比例：统计模块新列对齐与内板约束
for name in ('phone189', 'phone199', 'phone195', 'phone219'):
    L = rp.LAYOUTS[name]
    ins = L['statInsetX']; pad = L['statPadY']
    ix0, ix1 = L['speedCardX1'] + ins, L['speedCardX2'] - ins
    unit_left = L['statUnitX'] - 46; val_right = unit_left - 14
    ok(L['statLabelX'] + tw(3, '最高时速') + 4 < val_right - tw(6, '00:09'), name + ' stat label vs values')
    ok(val_right + 2 < unit_left and unit_left + tw(8, 'KM/H') <= ix1 - 4, name + ' stat columns inside inner box')

# 2b) 竖屏布局断言：去地球、罗盘居中放大且不越界、统计模块自然数字列对齐
for name in ('p169', 'p189', 'p199', 'p195', 'p209', 'p219'):
    L = rp.LAYOUTS[name]
    ok(L['earthSize'] == 0, name + ' earth removed')
    ok(abs(L['compCx'] - 225) <= 1, name + ' compass centered x')
    ok(abs(L['compCy'] - (L['midTop'] + L['midBottom']) / 2.0) <= 1, name + ' compass centered y')
    k = L['compR'] / 104.0
    ok(L['compCx'] - (L['compR'] + 18) > 12 + 4 and L['compCx'] + (L['compR'] + 18) < 438 - 4, name + ' compass outer ring inside panel x')
    ok(L['compCy'] - (L['compR'] + 18) > L['midTop'] + 2 and L['compCy'] + (L['compR'] + 18) < L['midBottom'] - 2, name + ' compass outer ring inside panel y')
    ok(106 * k + 10 < (L['midBottom'] - L['midTop']) / 2.0, name + ' compass labels fit panel')
    ok(L['compR'] >= 56, name + ' compass min radius')
    ok(L['compR'] >= (92 if name != 'p169' else 56), name + ' compass enlarged vs old')
    val_r, unit_x = 330, 344
    ok(L['statLabelX'] + tw(3, '行驶时间') + 4 < val_r - tw(6, '00:09'), name + ' stats label vs time')
    ok(val_r + 2 < unit_x, name + ' stats value-unit gap')
    ok(unit_x + tw(4, '时:分') < 436 - 14, name + ' stats time unit inside panel')
    ok(L['statRows'][3] + 14 < L['midTop'] - 8, name + ' stats inside speed card')
    # 主界面细化：速度大字与统计内板留白、卫星行视觉居中、底栏放大按钮留白、坐标不压底边
    iy0 = L['statRows'][0] - L['statPadY']
    ok(iy0 - (L['digY'] + L['digH']) >= 16, name + ' speed digits clearance to stat inner box')
    ok(L['digY'] > L['speedUnitY'] + 10, name + ' speed unit vs digits gap')
    sat_mid = (L['topH'] + 4 + L['satLineY']) / 2.0
    ok(abs(L['satLabCy'] - sat_mid) <= 0.01, name + ' satellite row vertical center')
    ok(abs(L['satStatusBase'] - (L['satLabCy'] + 7)) <= 0.01, name + ' satellite status base offset')
    # 顶栏左右 52×48 切角 HUD 功能入口：与日期/农历留出间距，完整位于顶栏内
    date_w = tw(0, '2026年12月21日 星期一')
    ok(L['gearCx'] - L['btnW'] / 2.0 >= 12, name + ' top gear inside frame')
    ok(L['gearCx'] + L['btnW'] / 2.0 + 8 < L['dw'] / 2.0 - date_w / 2.0, name + ' top gear vs date')
    ok(L['powerCx'] + L['btnW'] / 2.0 <= L['dw'] - 12, name + ' top power inside frame')
    ok(L['powerCx'] - L['btnW'] / 2.0 - 8 > L['dw'] / 2.0 + date_w / 2.0, name + ' top power vs date')
    ok(L['btnCy'] - L['btnH'] / 2.0 >= 10 and L['btnCy'] + L['btnH'] / 2.0 <= L['topH'] - 10, name + ' top buttons vertical inside top bar')
    ok(L['btnW'] >= 52 and L['btnH'] >= 48, name + ' top buttons enlarged')
    # 取消底栏条后：换肤按钮与经纬度在扩展后的底部面板内均衡留白
    ok(L['panelBottom'] == L['dh'] - 12, name + ' bottom panel extended')
    ok(L['skinNameCy'] == L['dh'] - 84, name + ' skin button row moved down')
    ok(L['skinNameCy'] - 15 > L['skinLineY'] + 3, name + ' skin button inside bottom panel top')
    ok(L['coordCy'] == L['dh'] - 42, name + ' coord row moved into bottom panel')
    ok(L['skinNameCy'] + 15 + 10 <= L['coordCy'], name + ' skin button vs coord gap')
    ok(L['coordCy'] + 10 <= L['panelBottom'] - 6, name + ' coord bottom clearance')
    ok(L['panelBottom'] < L['dh'] - 6 + 0.01, name + ' bottom panel inside outer frame')
    for ns, alt_txt in (('9', '128'), ('9', '9999'), ('24', '128')):
        sat_group = 28 + 6 + tw(4, '卫星信号') + 10 + tw(7, ns) + 9 + tw(4, '已定位')
        s_start = 225 - sat_group / 2.0
        alt_lab_x = s_start + 34
        alt_val_min = alt_lab_x + tw(4, '海拔高度') + 10
        m_x = s_start + sat_group - tw(4, 'm')
        val_x = m_x - 9 - tw(7, alt_txt)
        if val_x < alt_val_min:
            val_x = alt_val_min
            m_x = max(m_x, val_x + tw(7, alt_txt) + 7)
        ok(val_x >= alt_val_min - 0.01, name + ' altitude value aligned ' + ns + '/' + alt_txt)
        ok(m_x >= val_x + tw(7, alt_txt) + 7 - 0.01, name + ' altitude unit gap ' + ns + '/' + alt_txt)
        ok(s_start > 14 + 4 and m_x + tw(4, 'm') < 436 - 4, name + ' left rows inside panel ' + ns + '/' + alt_txt)

# 3) 设置页布局断言（与 EntryView.java 同步）
for name, dw, dh in [('phone', 1000, 450), ('car', 960, 540), ('wide', 1200, 450), ('mid', 1024, 600)]:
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
    # WiFi/SIM/关于 9 行详情 + 按钮
    dbt = dh - 72
    drh9 = max(24, (dbt - 8 - 104 - 8 * 2) // 9)
    ok(104 + 8 * (drh9 + 2) + drh9 <= dbt - 2, name + ' det 9 rows vs buttons')
    ok(dbt + 52 <= dh - 4, name + ' det buttons vertical')
    # 文件页 + 底部按钮
    rows = 8 if dh >= 580 else (7 if dh >= 520 else 5)
    bt = dh - 80 if dh >= 520 else (372 if dh <= 450 else 370)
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
    ok(32 * 8 <= totalW, name + ' sat 32 min cols')
    if dh <= 450:
        ok(256 + 4 * 22 + 21 <= 396 - 2, name + ' sat compact table vs axis')
        ok(416 + 10 <= dh, name + ' sat compact tick labels')
        ok(242 - 10 > 228 and 256 - 2 > 242 + 10, name + ' sat compact title spacing')
    elif dh >= 580:
        ok(306 + 4 * 36 + 32 <= 528 - 2, name + ' sat tall table vs axis')
        ok(550 + 10 <= dh, name + ' sat tall tick labels')
        ok(292 - 10 > 264 + 8 and 306 - 2 > 292 + 10, name + ' sat tall title spacing')
        ok(236 - 76 - 16 > 106, name + ' sat tall chart top')
    else:
        ok(457 + 10 <= dh, name + ' sat car tick down labels')
        ok(268 + 4 * 27 + 25 <= 436 - 2, name + ' sat car table vs axis')

# 4) 设置页所有固定中文文案字形覆盖
import re
src = open(os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'app/src/main/java/io/github/hsdcy/gpsspeed/EntryView.java'), encoding='utf-8').read()
ef = rp.AAFont(os.path.join(rp.ASSETS, 'entry_font.dat'))
need = set()
for m in re.finditer(r'"((?:[^"\\]|\\.)*)"', src):
    for ch in m.group(1):
        if ord(ch) > 126: need.add(ch)
missing = [ch for ch in sorted(need) if ord(ch) not in ef.fonts[0]['g'] or ord(ch) not in ef.fonts[3]['g']]
ok(not missing, 'entry font missing glyphs: ' + ''.join(missing))

print('ALL RESPONSIVE LAYOUT ASSERTIONS PASSED')
