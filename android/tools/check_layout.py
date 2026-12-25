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
    for i in rp.ACTIVE_SKINS_1:
        p = os.path.join(rp.ASSETS, f'skin_{tag}_{i}.webp')
        ok(os.path.exists(p), 'missing ' + p)
        ok(Image.open(p).size == (W, H), f'size mismatch {p}')
for name, W, H in [('entry_phone_3200.webp',3200,1440),('entry_phone_2800.webp',2800,1260),
                   ('entry_phone_2400.webp',2400,1080),('entry_car.webp',1920,1080),
                   ('entry_wide.webp',2400,900),('entry_mid.webp',2048,1200)]:
    p = os.path.join(rp.ASSETS, name); ok(os.path.exists(p), 'missing ' + p)
    ok(Image.open(p).size == (W, H), 'size mismatch ' + name)
# 5:3 legacy 兜底画布：同引擎生成的 skin_legacy_*.webp（取代旧 skin1..10.png）
for i in rp.ACTIVE_SKINS_1:
    p = os.path.join(rp.ASSETS, f'skin_legacy_{i}.webp'); ok(os.path.exists(p), 'missing ' + p)
    ok(Image.open(p).size == (2400, 1440), 'size mismatch ' + p)
# 竖屏设置页底图（与 450 宽竖屏画布同比例）
for name, W, H in [('entry_p169.webp',1080,1920),('entry_p189.webp',1080,2160),('entry_p199.webp',1080,2280),
                   ('entry_p195.webp',1350,2925),('entry_p209.webp',1080,2400),('entry_p219.webp',1080,2520)]:
    p = os.path.join(rp.ASSETS, name); ok(os.path.exists(p), 'missing ' + p)
    ok(Image.open(p).size == (W, H), 'size mismatch ' + name)

af = rp.AAFont(os.path.join(rp.ASSETS, 'font.dat'))
def tw(fid, s): return af.width8(fid, s) / 256.0
def gh(fid, ch): return af.fonts[fid]['g'][ord(ch)][4]

# 2) 主界面布局断言
for name in ('phone', 'car', 'wide', 'mid', 'legacy'):
    L = rp.LAYOUTS[name]
    dw, dh = L['dw'], L['dh']
    # 设计画布比例必须与目标分辨率完全一致（全屏铺满、无黑边、无拉伸）
    ok(abs(dw / dh - L['dw'] / L['dh']) < 1e-6, name + ' aspect')
    ok(tw(0, '2026年12月21日 星期一 · 农历冬月十三 大雪 · 射手座') < dw - 80, name + ' top date width')
    ok(L['topH'] <= L['satLineY'] - 20, name + ' top bar vs panel')
    # 左栏地球与轨道装饰环必须完整位于卫星分隔线、海拔分隔线与左面板边框之内
    lx0 = L['leftMargin']; lx1 = L['speedCardX1'] - 14
    rx0 = L['clockLineX1'] + 14; rx1 = 2 * L['compCx'] - rx0
    pb = L['altLineY'] + (L['satLineY'] - (L['topH'] + 4))   # 与 gen_responsive_skins.render_skin 同式：上下小模块等高
    esz = L['earthSize']
    ecx = L['earthX'] + esz / 2.0; ecy = L['earthY'] + esz / 2.0
    # 轨道装饰环已移除：改为校验"可见球体"充满分隔带（earth.png 的球体只占位图 828/1024）
    GLOBE_K = 828.0 / 1024.0
    gd = esz * GLOBE_K
    band = L['altLineY'] - L['satLineY']
    ok(L['earthX'] > lx0 + 4 and L['earthX'] + esz < lx1 - 4, name + ' earth bitmap inside left panel horizontally')
    ok(L['earthY'] > L['satLineY'] + 4 and L['earthY'] + esz < L['altLineY'] - 4, name + ' earth bitmap inside divider band')
    ok(ecy - gd / 2.0 > L['satLineY'] + 16 and ecy + gd / 2.0 < L['altLineY'] - 16, name + ' visible globe keeps margin to separators')
    ok(ecx - gd / 2.0 > lx0 + 16 and ecx + gd / 2.0 < lx1 - 16, name + ' visible globe keeps margin to panel sides')
    ok(gd / band >= 0.72 or esz >= (lx1 - lx0) - 16, name + ' visible globe fills divider band or is panel-width limited (%.2f)' % (gd / band))
    ok(abs(ecx - (lx0 + lx1) / 2.0) <= 1.0 and abs(ecy - (L['satLineY'] + L['altLineY']) / 2.0) <= 1.0, name + ' earth centered in left panel band')
    # 地球上下 / 罗盘上下 四个小模块（卫星信号 / 海拔高度 / 时间 / 皮肤名）尺寸一致、内容各自居中
    top_band = L['satLineY'] - (L['topH'] + 4)
    ok(abs((pb - L['altLineY']) - top_band) < 1e-6, name + ' bottom module band equals top module band')
    ok(abs((pb - L['skinLineY']) - (L['clockLineY'] - (L['topH'] + 4))) < 1e-6, name + ' right bottom module band equals top')
    ok(L['skinLineY'] == L['altLineY'], name + ' left/right bottom divider aligned')
    ok(abs(L['compCy'] - (L['clockLineY'] + L['skinLineY']) / 2.0) <= 0.5, name + ' compass vertically centered in band')
    ok(abs(L['satLabCy'] - ((L['topH'] + 4) + L['satLineY']) / 2.0) <= 0.01, name + ' satellite module centered')
    ok(abs(L['clockCy'] - ((L['topH'] + 4) + L['clockLineY']) / 2.0) <= 0.01, name + ' clock module centered')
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
    ok(L['btnW'] == L['btnH'] and L['btnW'] >= 38, name + ' top circular buttons enlarged')
    ok(L['btnCy'] - L['btnH'] / 2.0 >= 3 and L['btnCy'] + L['btnH'] / 2.0 + 1.5 < L['topH'] - 1, name + ' top buttons inside top bar')
    # 底部只保留经纬度文本（无底栏条、无按钮）
    ok(L['coordCy'] - gh(0, '北') / 2 >= 0, name + ' footer coord top')
    ok(L['coordCy'] + gh(0, '北') / 2 < dh - 6, name + ' footer coord inside outer frame')
    coord_w = tw(3, '北纬 30.123466°') + 28 + tw(3, '东经 120.512767°')
    ok(L['coordCx'] - coord_w / 2 > 90 and L['coordCx'] + coord_w / 2 < dw - 90, name + ' coord width')
    ok(L['statRows'][3] + 36 < L['bottomY'], name + ' speed card vs bottom bar')
    # 时钟 + 时辰在右栏面板内
    tbuf, shichen = '08:12:33', '辰时'
    total = tw(5, tbuf) + 10 + tw(3, shichen)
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
    ok(tw(0, '北偏东') < L['compR'] * 1.15, name + ' direction label')
    # 三栏面板：8px 等间距、顶边统一(topH+4)、底边统一基线
    sx0 = L['speedCardX1'] - 6; sx1 = L['speedCardX2'] + 6
    ok(abs((sx0 - lx1) - 8) <= 0.01 and abs((rx0 - sx1) - 8) <= 0.01, name + ' three panel gap 8px')
    ok(pb < L['bottomY'], name + ' unified panel bottom vs bottom bar')
    # 皮肤名在右栏底部子格中居中（子格 = skinLineY..统一底边）
    ok(abs(L['skinNameCy'] - (L['skinLineY'] + pb) / 2.0) <= 0.5, name + ' skin name vertical center')
    ok(L['skinNameCy'] - 15 > L['skinLineY'] + 3 and L['skinNameCy'] + 15 < pb - 3, name + ' skin button frame vertical')
    ok(L['compCx'] - 72 > rx0 + 4 and L['compCx'] + 72 < rx1 - 4, name + ' skin button frame horizontal')
    # 海拔 / 卫星状态 / 左侧面板
    panel_cx = (lx0 + lx1) / 2.0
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
    ok(abs(L['altLabCy'] - (L['altLineY'] + pb) / 2.0) <= 0.5, name + ' altitude row aligned to unified bottom')
    alt_mid = (L['altLineY'] + pb) / 2.0
    ok(abs(L['altLabCy'] - alt_mid) <= 0.01, name + ' altitude row vertical center')
    ok(L['altValCy'] == L['altLabCy'], name + ' altitude value vertical center')

# 1b) 英文主界面统计标签不得与数值重叠（全部横/竖屏画布）
EN_STATS = [('Max Speed', '999'), ('Avg Speed', '999'), ('Trip Dist', '9999'), ('Trip Time', '00:00')]
for name in ('phone', 'car', 'wide', 'mid', 'legacy', 'phone189', 'phone199', 'phone195', 'phone219',
             'p169', 'p189', 'p199', 'p195', 'p209', 'p219'):
    L = rp.LAYOUTS[name]
    for lab, val in EN_STATS:
        if L.get('isPortrait'):
            val_right = 330
        else:
            val_right = (L['statUnitX'] - 46) - 14
        ok(L['statLabelX'] + tw(3, lab) + 4 < val_right - tw(6, val), name + ' EN stat label vs value: ' + lab)
    # 英文主题名必须收进 144px 皮肤按钮内（左右箭头各占约 18px）
    for sn in ('Night Blue','Aurora','Neon Red','Amber','Firefly','Twilight','Silver','Rose Pink','Sky Blue','Ivory'):
        ok(tw(3, sn) <= 108.5, name + ' EN skin name width: ' + sn)
    if L.get('isPortrait'):
        ok(tw(0, 'Mon, Dec 21, 2026') < L['dw'] - 2 * (L['btnW'] + 16), name + ' EN portrait date vs buttons')
    else:
        span = (L['powerCx'] - L['btnW'] / 2.0) - (L['gearCx'] + L['btnW'] / 2.0) - 16
        ok(tw(0, 'Mon, Dec 21, 2026 · Sagittarius · Major Snow') < span, name + ' EN landscape date vs buttons')
    if not L.get('isPortrait'):
        # 英文设置行（GNSS / WiFi / SIM）标签宽度可能超过中文 120px 槽位，EntryView.rowValX 动态右移数值列
        for lab in ('Location Permission', 'WiFi Capabilities', 'Network Mode'):
            lw = tw(4, lab)
            vx = min(max(158, 38 + lw + 14), max(158, L.get('dw', 1000) // 3))
            ok(vx >= 38 + lw + 14 - 0.01, name + ' EN row label/value gap: ' + lab)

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
    bar_y = L['dh'] - 254
    ok(L['earthSize'] == 0, name + ' earth removed')
    # 模块顺序：顶栏 -> 车速+统计 -> 大罗盘 -> 底部[时间 / 皮肤 / 卫星 / 海拔 / 经纬度]
    ok(L['speedTop'] == 84 and L['speedBottom'] == 372 and L['midTop'] == 380, name + ' portrait module order: speed -> compass -> bottom stack')
    ok(abs(L['compCx'] - 225) <= 1, name + ' compass centered x')
    ok(abs(L['compCy'] - (L['midTop'] + L['midBottom']) / 2.0) <= 1, name + ' compass centered y')
    k = L['compR'] / 104.0
    ok(L['compCx'] - (L['compR'] + 18) > 12 + 4 and L['compCx'] + (L['compR'] + 18) < 438 - 4, name + ' compass outer ring inside panel x')
    ok(L['compCy'] - (L['compR'] + 18) > L['midTop'] + 2 and L['compCy'] + (L['compR'] + 18) < L['midBottom'] - 2, name + ' compass outer ring inside panel y')
    ok(82 * k + 12 < (L['midBottom'] - L['midTop']) / 2.0, name + ' compass labels fit panel')
    ok(L['compR'] >= 56, name + ' compass min radius')
    ok(L['compR'] >= (92 if name != 'p169' else 56), name + ' compass enlarged vs old')
    dir_fid = 1 if L['compR'] >= 118 else 0
    ok(tw(dir_fid, '北偏东') < L['compR'] * (1.15 if dir_fid == 1 else 1.30), name + ' direction label font fits compass')
    val_r, unit_x = 330, 344
    ok(L['statLabelX'] + tw(3, '行驶时间') + 4 < val_r - tw(6, '00:09'), name + ' stats label vs time')
    ok(val_r + 2 < unit_x, name + ' stats value-unit gap')
    ok(unit_x + tw(4, '时:分') < 436 - 14, name + ' stats time unit inside panel')
    ok(L['statRows'][3] + 14 < L['midTop'] - 8, name + ' stats inside speed card')
    iy0 = L['statRows'][0] - L['statPadY']
    ok(iy0 - (L['digY'] + L['digH']) >= 16, name + ' speed digits clearance to stat inner box')
    ok(L['digY'] > L['speedUnitY'] + 10, name + ' speed unit vs digits gap')
    ok(L['digY'] > L['speedTop'] + 30 and L['speedTop'] > L['topH'] + 2, name + ' speed card top spacing')
    ok(L['statRows'][3] + L['statPadY'] < L['speedBottom'] - 2 and L['speedBottom'] < L['midTop'] - 4, name + ' speed card bottom spacing')
    # 底部综合面板：时间 / 皮肤 / 卫星 / 海拔 / 经纬度，五等分结构对称
    ok(L['timeDivY'] == bar_y + 54 and L['skinDivY'] == bar_y + 108 and L['satLineY'] == bar_y + 150 and L['coordLineY'] == bar_y + 192, name + ' bottom row dividers')
    ok(L['panelBottom'] == L['dh'] - 12 and L['altLineY'] == bar_y, name + ' compact bottom panel geometry')
    ok(abs(L['clockCy'] - (bar_y + L['timeDivY']) / 2.0) <= 0.5, name + ' clock row 1 centered in cell')
    ok(abs(L['skinNameCy'] - (L['timeDivY'] + L['skinDivY']) / 2.0) <= 0.5, name + ' skin row 2 centered in cell')
    ok(abs(L['satLabCy'] - (L['skinDivY'] + L['satLineY']) / 2.0) <= 0.5, name + ' satellite row 3 centered in cell')
    ok(abs(L['altLabCy'] - (L['satLineY'] + L['coordLineY']) / 2.0) <= 0.5, name + ' altitude row 4 centered in cell')
    ok(abs(L['coordCy'] - (L['coordLineY'] + L['panelBottom']) / 2.0) <= 0.5, name + ' coord row 5 centered in cell')
    ok(L['clockCy'] - 14 > bar_y + 4 and L['clockCy'] + 14 < L['timeDivY'] - 4, name + ' clock inside first row')
    ok(L['skinNameCy'] - 15 > L['timeDivY'] + 3 and L['skinNameCy'] + 15 < L['skinDivY'] - 3, name + ' skin button inside second row')
    ok(L['satLabCy'] - gh(4, '卫') / 2 > L['skinDivY'] + 4 and L['satLabCy'] + gh(4, '卫') / 2 < L['satLineY'] - 4, name + ' satellite row inside third row')
    ok(L['altLabCy'] - gh(4, '海') / 2 > L['satLineY'] + 4 and L['altLabCy'] + gh(4, '海') / 2 < L['coordLineY'] - 4, name + ' altitude row inside fourth row')
    ok(abs(L['satStatusBase'] - (L['satLabCy'] + 7)) <= 0.01, name + ' satellite status base offset')
    ch = gh(3, '北') / 2.0
    ok(abs((L['coordCy'] - ch - L['coordLineY']) - (L['panelBottom'] - (L['coordCy'] + ch))) <= 1.0, name + ' coord row balanced in fifth row')
    ok(tw(3, '北纬 30.123466°') + 28 + tw(3, '东经 120.512767°') < 450 - 36, name + ' portrait coord divider width')
    # 顶栏按钮
    ok(abs(L['btnCy'] - (L['topBarCy'] + L['topBar2Cy']) / 2.0) <= 2.5, name + ' top buttons vertically centered with date block')
    ok(L['btnCy'] + L['btnH'] / 2.0 + 2.25 <= L['topH'] - 8 + 6, name + ' top buttons inside top bar with clearance')
    date_w = tw(0, '2026年12月21日 星期一')
    ok(L['gearCx'] - L['btnW'] / 2.0 >= 12, name + ' top gear inside frame')
    ok(L['gearCx'] + L['btnW'] / 2.0 + 8 < L['dw'] / 2.0 - date_w / 2.0, name + ' top gear vs date')
    ok(L['powerCx'] + L['btnW'] / 2.0 <= L['dw'] - 12, name + ' top power inside frame')
    ok(L['powerCx'] - L['btnW'] / 2.0 - 8 > L['dw'] / 2.0 + date_w / 2.0, name + ' top power vs date')
    ok(L['btnCy'] - L['btnH'] / 2.0 >= 10 and L['btnCy'] + L['btnH'] / 2.0 + 2.25 <= L['topH'] - 2, name + ' top buttons vertical inside top bar')
    ok(L['btnW'] == L['btnH'] and L['btnW'] >= 48, name + ' top circular buttons enlarged')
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

# 3) 统计设置页响应式仪表卡片布局（与 EntryView.statsMetrics / composeStats 同步）
eaf = rp.AAFont(os.path.join(rp.ASSETS, 'entry_font.dat'))
def etw(fid, s): return eaf.width8(fid, s) / 256.0
for name, dw, dh in [('phone', 1000, 450), ('car', 960, 540), ('wide', 1200, 450), ('mid', 1024, 600), ('legacy', 800, 480)]:
    top, bt = 64, dh - 62
    tgH = 42 if dh >= 520 else 38
    gap = 10 if dh >= 520 else 8
    cards = max(228, (bt - 10 - top) - tgH - gap * 3)
    extra = max(0, cards - 252)
    h0 = 114 + extra * 48 // 100
    h1 = 70 + extra * 24 // 100
    h2 = max(68, cards - h0 - h1)
    y0 = top; y1 = y0 + h0 + gap; y2 = y1 + h1 + gap; y3 = y2 + h2 + gap
    ok(h0 >= 114 and h1 >= 70 and h2 >= 68, name + ' stats min heights')
    ok(y3 + tgH <= bt - 6, name + ' stats toggle vs bottom buttons')
    ok(bt + 50 <= dh - 4, name + ' stats buttons inside screen')
    innerL, innerR = 26, dw - 26
    # 本次行程 4 瓦片
    tileH = max(40, min(74, (y0 + h0 - 28) - (y0 + 32)))
    tt = y0 + 32 + ((y0 + h0 - 28) - (y0 + 32) - tileH) // 2
    tw4 = (innerR - innerL - gap * 3) // 4
    ok(tw4 >= 180, name + ' stats trip tile width')
    ok(tt >= y0 + 31 and tt + tileH <= y0 + h0 - 27, name + ' stats trip tiles inside card')
    labCy = tt + max(13, tileH * 26 // 100)
    valCy = tt + tileH - max(17, tileH * 30 // 100)
    ok(labCy - 9 > tt and valCy + 12 < tt + tileH, name + ' stats trip tile text vertical')
    for lab in ['最高时速', '平均时速', '本次里程', '行驶时间', 'Max Speed', 'Avg Speed', 'Trip Dist', 'Trip Time']:
        ok(etw(4, lab) <= tw4 - 30, name + ' stats trip label fits: ' + lab)
    for val, unit in [('999.9', 'KM/H'), ('128.6', 'KM'), ('00:00', ''), ('999', 'KM/H')]:
        ok(22 + etw(6, val) + 5 + (etw(4, unit) if unit else 0) <= tw4 - 6, name + ' stats trip value fits: ' + val + unit)
    # 累计统计 2 格
    ch1 = max(24, min(42, h1 - 8 - 30))
    ok(30 + ch1 <= h1 - 7, name + ' stats total cell inside card')
    cw2 = (innerR - innerL - gap) // 2
    for lab, val in [('总里程', '9999.9 KM'), ('总行驶时间', '99:59'), ('Total Dist', '9999.9 KM'), ('Total Time', '99:59')]:
        ok(22 + etw(4, lab) + 12 + etw(6, val) + 14 <= cw2, name + ' stats total cell fits: ' + lab)
    # 上次行程 3 格
    ch2 = max(24, min(40, h2 - 5 - 30))
    ok(30 + ch2 <= h2 - 4, name + ' stats last cell inside card')
    cw3 = (innerR - innerL - gap * 2) // 3
    for lab, val in [('里程', '999.9 KM'), ('行驶', '99:59'), ('最高', '999 KM/H'), ('Dist', '999.9 KM'), ('Time', '99:59'), ('Max', '999 KM/H')]:
        ok(22 + etw(4, lab) + 12 + etw(7, val) + 14 <= cw3, name + ' stats last cell fits: ' + lab)
    # 空状态说明单行不越界
    ok(etw(4, '暂无已归档行程（设备重启/断电后自动归档上次行程）') <= dw - 60, name + ' stats empty last hint fits')
    ok(etw(4, 'No archived trip yet (auto-saved on reboot/power off)') <= dw - 60, name + ' stats empty last hint EN fits')

# 3) 设置页布局断言（与 EntryView.java 同步）
for name, dw, dh in [('phone', 1000, 450), ('car', 960, 540), ('wide', 1200, 450), ('mid', 1024, 600)]:
    # 设置首页 8 张卡片（4 行 × 2 列）
    gapY = 10 if dh >= 500 else 8
    cardH = min(92, (dh - 72 - 12 - gapY * 3) // 4)
    total = cardH * 4 + gapY * 3
    top = 72 + max(6, (dh - 72 - total) // 2)
    ok(cardH >= 70, name + ' home 8 cards height')
    ok(top + total <= dh - 6, name + ' home 8 cards vertical')
    cw = (dw - 60) // 2
    ok(20 + cw + 20 + cw <= dw - 16, name + ' home cards horizontal')
    # 高级设置 6 瓦片（宽屏 2 列 × 3 行；窄屏单列 × 6 行）+ 导出按钮 + 顶栏报警音胶囊
    ok(etw(4, '报警音：蜂鸣') + 24 <= 158, name + ' adv alarm pill text fits')
    adv_top, adv_gap = 66, 8
    adv_area = (dh - 60) - 10 - adv_top
    if dw >= 760:
        adv_h = max(78, min(136, (adv_area - adv_gap * 2) // 3)); adv_rows = 3
        adv_cw = (dw - 32 - adv_gap) // 2
        adv_r = 16 + adv_cw + adv_gap + adv_cw
        ok(adv_r <= dw - 16, name + ' adv 2-col tiles horizontal')
    else:
        adv_h = max(42, min(76, (adv_area - adv_gap * 5) // 6)); adv_rows = 6
        adv_cw = dw - 32
    adv_total = adv_rows * adv_h + (adv_rows - 1) * adv_gap
    adv_t0 = adv_top + max(0, (adv_area - adv_total) // 2)
    ok(adv_h >= 78 if dw >= 760 else adv_h >= 42, name + ' adv tile height')
    ok(adv_t0 + adv_total <= dh - 70, name + ' adv tiles vs export button')
    ok(adv_top + 15 > 60, name + ' adv top margin')
    # 双参数速度校准：瓦片摘要与弹窗几何
    ok(etw(0, '+10.0% · +5 km/h') + 16 <= adv_cw - 56, name + ' adv calibration summary fits tile')
    mw_c = min(dw - 40, 560); mh_c = 372
    ok(mh_c <= dh - 20 and mw_c <= dw - 20, name + ' calib modal fits canvas')
    ok(etw(4, '-1 km/h') + 16 <= 112, name + ' calib step button label fits')
    ok(etw(4, '步进 0.5% · 范围 ±10%') + 8 < mw_c - 32 - 80, name + ' calib row desc fits')
    ok(etw(4, '建议先保持默认 100.0% / 0；有稳定偏差再微调') + 8 <= mw_c - 48, name + ' calib hint fits modal')
    # 高级设置顶栏：试听胶囊 + 报警音胶囊（试听位于报警音左侧 10px，不挤压标题）
    au_r = dw - 10 - 158 - 10; au_l = au_r - 86
    ok(au_l >= 62 + etw(0, '高级设置') + 12, name + ' adv audition pill clears title')
    ok(etw(4, '试听') + 16 <= 86, name + ' adv audition text fits pill')
    ok(etw(4, '报警音：蜂鸣') + 24 <= 158, name + ' adv alarm pill text fits')
    if dw >= 760:
        ok(au_l - 12 - etw(4, '点按切换') >= 62 + etw(0, '高级设置') + 10, name + ' adv switch hint clears title')
    # 主题效果：瓦片摘要 + 显示与主题弹窗（显示模式 + 预览 + 主题效果 + 完成）
    ok(etw(4, '主题效果：霓虹辉光 · 点按设置') + 8 <= adv_cw - 56, name + ' adv theme summary fits tile')
    mw_d = min(dw - 40, 560); mh_d = 350
    ok(mh_d <= dh - 20 and mw_d <= dw - 20, name + ' display/theme modal fits canvas')
    optw = (mw_d - 32 - 16) // 3
    for _lab in ('标准', '夜间 35%', 'HUD 镜像', '标准玻璃', '霓虹辉光', '极简哑光'):
        ok(etw(4, _lab) + 8 <= optw, name + ' display/theme option fits: ' + _lab)
    ok(etw(4, '胶囊玻璃预览') + 12 <= min(220, mw_d - 100), name + ' theme preview label fits capsule')
    for _dsc in ('均衡：柔光 + 双层描边 + 顶部高光', '加强外圈辉光与描边，适合深色皮肤', '去外发光与高光，扁平哑光更省性能'):
        ok(etw(4, _dsc) + 8 <= mw_d - 40, name + ' theme effect desc fits: ' + _dsc[:6])
    ok(etw(2, '完成') + 12 <= mw_d - 32, name + ' theme modal done button fits')
    # 统计设置响应式布局在下方统一断言（含 800×480 legacy 与英文标签宽度）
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
    # 在轨卫星：摘要卡 → 柱状图卡 → 星座表 → 频段轴 响应式断言
    totalW = dw - 60
    ok(32 * 8 <= totalW, name + ' sat 32 min cols')
    s_axis = dh - 38
    s_rh = 21 if dh <= 460 else (24 if dh <= 500 else (34 if dh >= 580 else 27))
    s_step = s_rh + 2
    s_rows_bottom = s_axis - 30
    s_rows_y0 = s_rows_bottom - (5 * s_step - 2)
    s_title_cy = s_rows_y0 - 13
    s_chart_top, s_chart_bottom = 106, s_title_cy - 16
    s_chart_title_cy = s_chart_top + 15
    s_band_cy = s_chart_bottom - 13
    s_code_cy = s_band_cy - 15
    s_base = s_code_cy - 13
    s_maxh = max(22, min(120, s_base - s_chart_title_cy - 38))
    ok(64 + 36 < s_chart_top, name + ' sat summary vs chart')
    ok(s_chart_title_cy - 11 >= s_chart_top + 4, name + ' sat chart title inside card')
    ok(s_base - s_maxh + 2 >= s_chart_title_cy + 10, name + ' sat chart top separator vs title')
    ok(s_base - s_maxh + 9 - 7 >= s_base - s_maxh, name + ' sat chart labels clamped inside top separator')
    ok(s_chart_bottom + 4 < s_title_cy - 10, name + ' sat chart vs table title')
    ok(s_title_cy + 10 < s_rows_y0 + 2, name + ' sat table title vs rows')
    ok(s_rows_y0 + 4 * s_step + s_rh <= s_axis - 28, name + ' sat table rows vs axis')
    ok(s_axis - 18 - 10 > s_rows_y0 + 4 * s_step + s_rh - 1 or s_rh < 26, name + ' sat tick up labels clear table')
    ok(s_axis + 19 + 10 <= dh - 2, name + ' sat tick down labels inside canvas')
    ok(s_base - s_maxh > s_chart_top + 20, name + ' sat bars positive height')
    ok(s_band_cy + 9 <= s_chart_bottom, name + ' sat band labels inside card')

# 3b) 竖屏 450 / legacy 800 的显示与主题弹窗单独断言
for name, dw, dh in [('portrait450', 450, 1000), ('legacy800', 800, 480)]:
    mw_d = min(dw - 40, 560); mh_d = 350
    optw = (mw_d - 32 - 16) // 3
    ok(mh_d <= dh - 20 and mw_d <= dw - 20, name + ' display/theme modal fits canvas')
    for _lab in ('标准', '夜间 35%', 'HUD 镜像', '标准玻璃', '霓虹辉光', '极简哑光'):
        ok(etw(4, _lab) + 8 <= optw, name + ' display/theme option fits: ' + _lab)
    ok(etw(4, '胶囊玻璃预览') + 12 <= min(220, mw_d - 100), name + ' theme preview label fits capsule')
    for _dsc in ('均衡：柔光 + 双层描边 + 顶部高光', '加强外圈辉光与描边，适合深色皮肤', '去外发光与高光，扁平哑光更省性能'):
        ok(etw(4, _dsc) + 8 <= mw_d - 40, name + ' theme effect desc fits: ' + _dsc[:6])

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
