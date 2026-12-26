# -*- coding: utf-8 -*-
"""竖屏设置页离线渲染器（450×800..1050 单列画布）。

与 EntryView 竖屏分支 1:1 对应（坐标公式直接照搬 Java），用于在没有 Android 模拟器的主机上
做像素级复核：设置首页 / 统计 / 高级 / 硬件 / 文件 / 文本 / GNSS / NMEA / 卫星 / WiFi·SIM·关于。
"""
import os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_preview as rp
from render_preview import (Canvas, button, glass_circle, sys_text, draw_icon,
                            C_PANEL, C_ROW, C_FRAME, C_FRAME_D, C_ACCENT, C_ACC_DIM,
                            C_TEXT, C_SUB, C_LABEL, C_YEL, C_GREEN, C_RED, C_LINE, C_BTN, C_BTNHI)

BASE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(BASE, 'app', 'src', 'main', 'assets')

# 竖屏画布：设计宽高 / 输出尺寸 / 背景底图
P_TARGETS = {
    'p169': (450, 800, 1080, 1920, 'entry_p169.webp'),
    'p189': (450, 900, 1080, 2160, 'entry_p189.webp'),
    'p199': (450, 950, 1080, 2280, 'entry_p199.webp'),
    'p195': (450, 975, 1350, 2925, 'entry_p195.webp'),
    'p209': (450, 1000, 1080, 2400, 'entry_p209.webp'),
    'p219': (450, 1050, 1080, 2520, 'entry_p219.webp'),
}


def canvas(target='p209'):
    dw, dh, W, H, bgname = P_TARGETS[target]
    cv = Canvas(W, H, dw, dh)
    from PIL import Image
    bg = Image.open(os.path.join(ASSETS, bgname)).convert('RGBA').resize((W, H), Image.LANCZOS)
    cv.im.alpha_composite(bg, (0, 0))
    return cv, dw, dh


# ---------------- 与 Java 竖屏分支一致的度量 ----------------
def m_home(dh):
    gap_y, rows = 10, 8
    card_h = min(96, (dh - 72 - 26 - gap_y * (rows - 1)) // rows)
    total = card_h * rows + gap_y * (rows - 1)
    top = 72 + max(6, (dh - 72 - 26 - total) // 2)
    return card_h, gap_y, top


def m_stats(dh):
    top, bt, tg_h, gap = 64, dh - 62, 74, 12
    room = (bt - 10 - top) - tg_h - gap * 3
    u = (room - 174) // 8
    u = max(40, u)
    tile_h = min(104, u * 3 // 2)
    strip_h = min(62, u)
    tile_h = max(60, tile_h)
    strip_h = max(38, strip_h)
    h0 = 38 + tile_h * 2 + 8 + 14
    h1 = 38 + strip_h * 2 + 6 + 10
    h2 = 38 + strip_h * 3 + 12 + 10
    spare = room - (h0 + h1 + h2)
    if spare > 0:
        add = min(spare, 36) // 3
        gap += add
        spare -= add * 3
    if spare > 0:
        h2 += spare
    y0 = top
    y1 = y0 + h0 + gap
    y2 = y1 + h1 + gap
    y3 = y2 + h2 + gap
    return dict(y0=y0, h0=h0, y1=y1, h1=h1, y2=y2, h2=h2, y3=y3, tg=tg_h, bt=bt)


def m_adv(dh):
    area = (dh - 60) - 10 - 66
    h = (area - 8 * 5) // 6
    h = max(56, min(118, h))
    gap = max(8, min(28, (area - 6 * h) // 5))
    total = 6 * h + 5 * gap
    return area, h, 66 + max(0, (area - total) // 2), gap


def m_hw(dh):
    bt = dh - 62
    row_h = max(40, (bt - 20 - 68 - 6 * 11) // 12)
    return bt, row_h


def m_files(dh):
    bt = dh - 80
    rows = max(5, (bt - 8 - 202) // 44)
    return bt, rows


def m_gnss(dh):
    btn = dh - 72
    row_h = max(52, (btn - 8 - 126 - 7 * 6) // 8)
    return btn, row_h


def m_nmea(dh):
    btn = dh - 124
    lines = max(1, (btn - 8 - 108) // 24)
    return btn, lines


def nmea_btn(dw, dh, i):
    gap, x0, bh = 8, 16, 52
    bw = (dw - 32 - gap) // 2
    top = (dh - 124) + (i // 2) * (bh + gap)
    l = x0 + (i % 2) * (bw + gap)
    return l, l + bw, top, top + bh


def m_text(dh):
    btn = dh - 82
    lines = max(1, (btn - 34 - 124) // 24 + 1)
    return btn, lines


def m_det(dh, n):
    bt = dh - 72
    row_h = max(46, (bt - 8 - 126 - (n - 1) * 4) // n)
    return bt, row_h


def header(cv, dw, title, refresh=False):
    cv.rect(0, 0, dw, 56, (8, 17, 29))
    cv.hline(0, dw, 56, C_FRAME_D)
    glass_circle(cv, 30, 28, 19, C_ACCENT, 0)
    cv.draw_left('entry_font.dat', 0, title, 62, 28, C_TEXT)
    if refresh:
        glass_circle(cv, dw - 30, 28, 19, C_ACCENT, 1)


# ---------------- 设置首页 ----------------
def page_home(out='p_home.png', target='p209'):
    cv, dw, dh = canvas(target)
    cv.rect(0, 0, dw, 72, (8, 17, 29))
    cv.hline(0, dw, 72, C_FRAME_D)
    glass_circle(cv, 34, 36, 20, C_ACCENT, 0)
    cv.draw_left('entry_font.dat', 0, '设置', 68, 36, C_TEXT)
    cv.draw_right('entry_font.dat', 4, 'GPSSpeed · 系统与设备', dw - 24, 36, C_LABEL)
    titles = ['统计设置', 'GNSS 检测', '高级设置', '文件管理', '硬件信息', 'WiFi 检测', 'SIM 卡检测', '关于详情']
    descs = ['本次行程 · 累计统计', '定位 · NMEA · 卫星状态', '超速 · 滤波 · 校准 · 显示 · 语言',
             '浏览存储 · 文本查看 · 搜索', '系统 · SoC · 电池 · 传感器', 'WLAN · 信号 · IP · MAC',
             'SIM 状态 · 运营商 · 信号', '版本 · 功能 · 隐私说明']
    icons = [5, 2, 7, 1, 0, 3, 4, 6]
    cols = [C_GREEN, C_ACCENT, C_ACCENT, C_YEL, C_ACCENT, C_ACCENT, C_YEL, C_ACCENT]
    card_h, gap_y, top = m_home(dh)
    for i in range(8):
        l, r = 20, 20 + dw - 40
        t = top + i * (card_h + gap_y)
        b = t + card_h
        hh = b - t
        icx, icy = l + 46, (t + b) // 2
        cv.aa_round_rect(l, t, r, b, 14, fill=(11, 29, 47, 255), outline=tuple(C_FRAME) + (255,), width=1)
        cv.hline(l + 18, r - 18, t + 1, (48, 166, 196), 1, 70)
        draw_icon(cv, icons[i], icx, icy, cols[i])
        cv.draw_left('entry_font.dat', 0, titles[i], l + 88, t + hh * 40 // 100, C_TEXT)
        cv.draw_left_trunc('entry_font.dat', 4, descs[i], l + 88, t + hh * 69 // 100, r - l - 108, C_SUB)
        rp.draw_chevron_right(cv, r - 20, icy, C_FRAME)
    cv.im.convert('RGB').save(out, optimize=True)
    print('saved', out, cv.im.size)


# ---------------- 统计设置 ----------------
def page_stats(out='p_stats.png', target='p209', empty=False):
    cv, dw, dh = canvas(target)
    header(cv, dw, '统计设置')
    m = m_stats(dh)
    inner_l, inner_r = 26, dw - 26

    def card_title(y, title, right=None):
        cv.rect(28, y + 11, 31, y + 29, C_ACCENT)
        cv.draw_left('entry_font.dat', 0, title, 40, y + 20, C_TEXT)
        if right:
            cv.draw_right('entry_font.dat', 4, right, dw - 30, y + 20, C_SUB)

    def tile(l, t, r, b, label, value, unit, col, accent):
        cv.round_box(l, t, r, b, 7, C_ROW, C_FRAME_D, 1)
        cv.rect(l + 12, t + 10, l + 15, b - 10, C_ACCENT if accent else C_ACC_DIM)
        th = b - t
        lab_cy = t + max(13, th * 26 // 100)
        val_cy = t + th - max(17, th * 30 // 100)
        cv.draw_left('entry_font.dat', 4, label, l + 22, lab_cy, C_SUB)
        cv.draw_left('entry_font.dat', 6, value, l + 22, val_cy, col)
        if unit:
            w = (cv.font('entry_font.dat').width8(6, value) + 255) >> 8
            cv.draw_left('entry_font.dat', 4, unit, l + 27 + w, val_cy, C_LABEL)

    def strip(l, t, r, b, label, value, fid, col):
        cv.round_box(l, t, r, b, 7, C_ROW, C_FRAME_D, 1)
        cv.rect(l + 12, t + 8, l + 15, b - 8, C_ACC_DIM)
        cy = (t + b) / 2.0
        cv.draw_left('entry_font.dat', 4, label, l + 22, cy, C_SUB)
        cv.draw_right('entry_font.dat', fid, value, r - 14, cy, col)

    # 1) 本次行程
    y0, h0 = m['y0'], m['h0']
    cv.round_box(16, y0, dw - 16, y0 + h0, 14, C_PANEL, C_FRAME, 1)
    card_title(y0, '本次行程')
    area_top, area_bot = y0 + 34, y0 + h0 - 26
    tile_h = max(56, min(104, (area_bot - area_top - 8) // 2))
    tt = area_top + (area_bot - area_top - tile_h * 2 - 8) // 2
    tw2 = (inner_r - inner_l - 8) // 2
    labels = ['最高时速', '平均时速', '本次里程', '行驶时间']
    values = ['0', '--', '0.0', '00:00'] if empty else ['128', '46', '12.4', '00:24']
    units = ['KM/H', 'KM/H', 'KM', '']
    tcols = [C_ACCENT, C_TEXT, C_TEXT, C_TEXT]
    for i in range(4):
        l = inner_l + (i % 2) * (tw2 + 8)
        t = tt + (i // 2) * (tile_h + 8)
        tile(l, t, l + tw2, t + tile_h, labels[i], values[i], units[i], tcols[i], i == 0)
    gap_line = 'GPS 信号正常 · 无丢失记录' if empty else 'GPS 丢失 2 次 · 累计 18 秒（里程/计时已冻结）'
    cv.draw_left_trunc('entry_font.dat', 4, gap_line, 30, y0 + h0 - 11, dw - 60, C_LABEL if empty else C_YEL)

    # 2) 累计统计
    y1, h1 = m['y1'], m['h1']
    cv.round_box(16, y1, dw - 16, y1 + h1, 14, C_PANEL, C_FRAME, 1)
    card_title(y1, '累计统计', '共 12 次行程')
    ctop, cbot = y1 + 30, y1 + h1 - 8
    ph = max(30, min(62, (cbot - ctop - 6) // 2))
    pt = ctop + (cbot - ctop - (ph * 2 + 6)) // 2
    tot = [('总里程', '168.3 KM'), ('总行驶时间', '06:12')]
    for i, (lab, val) in enumerate(tot):
        t = pt + i * (ph + 6)
        strip(inner_l, t, inner_r, t + ph, lab, val, 7, C_ACCENT)

    # 3) 最近行程（点按卡片切换最近 5 次）
    y2, h2 = m['y2'], m['h2']
    cv.round_box(16, y2, dw - 16, y2 + h2, 14, C_PANEL, C_FRAME, 1)
    card_title(y2, '上次行程' if empty else '最近行程', None if empty else '第 1/3 次 · 点按切换')
    if empty:
        cv.draw_left_trunc('entry_font.dat', 4, '暂无已归档行程（设备重启/断电后自动归档上次行程）',
                           30, y2 + 30 + (h2 - 30) // 2, dw - 60, C_LABEL)
    else:
        ltop, lbot = y2 + 30, y2 + h2 - 5
        lh = max(32, min(78, (lbot - ltop - 12) // 3))
        lt = ltop + (lbot - ltop - (lh * 3 + 12)) // 2
        last = [('里程', '11.6 KM'), ('行驶', '00:22'), ('最高', '121 KM/H')]
        for i, (lab, val) in enumerate(last):
            t = lt + i * (lh + 6)
            strip(inner_l, t, inner_r, t + lh, lab, val, 7, C_TEXT)

    # 4) 两个开关：停车 10 分钟自动归档 / 重启清零全部统计
    y3, tg = m['y3'], m['tg']
    th = (tg - 6) // 2
    for ti, lab in enumerate(('停车 10 分钟自动归档', '重启清零全部统计')):
        ty0 = y3 + ti * (th + 6)
        cv.round_box(16, ty0, dw - 16, ty0 + th, 10, C_ROW, C_FRAME_D, 1)
        cv.rect(28, ty0 + 8, 31, ty0 + th - 8, C_ACC_DIM)
        cv.draw_left('entry_font.dat', 4, lab, 40, ty0 + th / 2.0, C_SUB)
        tw, sw = 46, 24
        tx, ty = dw - 28 - tw, ty0 + (th - sw) // 2
        rp.glass_pill(cv, tx, ty, tx + tw, ty + sw, C_SUB, 24, 12, 120, 34, 44)
        cv.circle(tx + 13, ty + sw / 2.0, 7, 7, C_SUB)
        cv.draw_right('entry_font.dat', 4, '已关闭', tx - 8, ty0 + th / 2.0, C_SUB)

    # 5) 三按钮
    bt, gap = m['bt'], 6
    bw = (dw - 16 - 16 - gap * 2) // 3
    for i, txt in enumerate(['归档本次', '清零本次', '清零累计']):
        l = 16 + i * (bw + gap)
        button(cv, l, bt, l + bw, bt + 50, txt, True)
    cv.im.convert('RGB').save(out, optimize=True)
    print('saved', out, cv.im.size)


# ---------------- 高级设置 ----------------
def page_adv(out='p_adv.png', target='p209', alarm='蜂鸣', permille=1000, comp=0, calib=False, theme=0, disp=False, dm_idx=0):
    rp.SETTING_EFFECT = theme
    cv, dw, dh = canvas(target)
    header(cv, dw, '高级设置')
    ap_r = dw - 10; ap_l = ap_r - 158; ap_on = (alarm != '关闭')
    au_r = ap_l - 10; au_l = au_r - 86
    if ap_on:
        rp.glass_pill(cv, au_l, 9, au_r, 47, C_ACCENT, 34, 26, 205, 62, 92)
    else:
        rp.glass_pill(cv, au_l, 9, au_r, 47, C_SUB, 22, 10, 110, 30, 40)
    cv.draw_centered('entry_font.dat', 4, '试听', (au_l + au_r) / 2.0, 28, C_TEXT if ap_on else C_LABEL)
    if ap_on:
        rp.glass_pill(cv, ap_l, 9, ap_r, 47, C_ACCENT, 30, 22, 190, 56, 82)
    else:
        rp.glass_pill(cv, ap_l, 9, ap_r, 47, C_SUB, 22, 10, 110, 30, 40)
    cv.draw_centered('entry_font.dat', 4, '报警音：' + alarm, (ap_l + ap_r) / 2.0, 28, C_ACCENT if ap_on else C_LABEL)
    pct = f'{(permille - 1000) / 10.0:+.1f}%'
    off = f'{comp:+d} km/h'
    names = ['超速提醒', 'GPS 滤波', '速度校准', '速度单位', '显示模式', '语言 / Language']
    vals = ['80 km/h', '标准', pct + ' · ' + off, 'KM/H', '标准', '中文']
    descs = ['关 / 30 / 40 / 50 / 60 / 70 / 80 / 100 / 120 km/h', '标准推荐 · 平稳更稳 · 灵敏更跟手',
             '点按打开比例 / 固定偏移校准', 'KM/H · MPH · KNOTS 同步换算',
             '主题效果：' + rp.theme_effect_label(theme) + ' · 点按设置', '中文 / English 即时切换']
    bars = [C_RED, C_GREEN, C_ACCENT, C_ACCENT, C_ACCENT, C_ACCENT]
    vcols = [C_RED, C_GREEN, C_ACCENT, C_ACCENT, C_ACCENT, C_ACCENT]
    area, h, top, gap = m_adv(dh)
    for i in range(6):
        l, r = 16, dw - 16
        y = top + i * (h + gap)
        b = y + h
        cv.round_box(l, y, r, b, 10, C_PANEL, C_FRAME, 1)
        cv.rect(l + 14, y + 14, l + 17, b - 14, bars[i])
        lab_cy = y + max(18, h * 21 // 100)
        val_cy = y + h * 50 // 100
        desc_cy = y + h - max(16, h * 16 // 100)
        cv.draw_left('entry_font.dat', 4, names[i], l + 28, lab_cy, C_SUB)
        cv.draw_left('entry_font.dat', 0, vals[i], l + 28, val_cy, vcols[i])
        cv.draw_left_trunc('entry_font.dat', 4, descs[i], l + 28, desc_cy, r - l - 56, C_LABEL)
    bt = dh - 60
    button(cv, 16, bt, dw - 16, bt + 48, '导出统计 CSV（本次 / 累计 / 上次行程）', True)
    if disp:
        rp.draw_disp_modal(cv, dw, dh, dm_idx, theme)
    if calib:
        from PIL import Image
        mw = min(dw - 40, 560); mh = 372
        l = (dw - mw) // 2; t = (dh - mh) // 2; r = l + mw; b = t + mh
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
            rp.glass_pill(cv, *mb, C_ACCENT); cv.draw_centered('entry_font.dat', 4, '-0.5%' if row == 0 else '-1 km/h', (mb[0] + mb[2]) / 2.0, y + 18, C_TEXT)
            rp.glass_pill(cv, *pb, C_ACCENT); cv.draw_centered('entry_font.dat', 4, '+0.5%' if row == 0 else '+1 km/h', (pb[0] + pb[2]) / 2.0, y + 18, C_TEXT)
            val = pct if row == 0 else off
            cv.draw_centered('entry_font.dat', 0, val, (mb[2] + pb[0]) / 2.0, y + 18, C_ACCENT)
        fy = t + 272; mid = (l + r) // 2
        rp.glass_pill(cv, l + 16, fy, mid - 6, fy + 48, C_ACCENT); cv.draw_centered('entry_font.dat', 2, '重置为 0', (l + 16 + mid - 6) / 2.0, fy + 24, C_TEXT)
        rp.glass_pill(cv, mid + 6, fy, r - 16, fy + 48, C_ACCENT); cv.draw_centered('entry_font.dat', 2, '完成', (mid + 6 + r - 16) / 2.0, fy + 24, C_TEXT)
        cv.draw_left_trunc('entry_font.dat', 4, '建议先保持默认 100.0% / 0；有稳定偏差再微调', l + 24, t + 340, r - l - 48, C_SUB)
    cv.im.convert('RGB').save(out, optimize=True)
    print('saved', out, cv.im.size)


# ---------------- 硬件信息 ----------------
def page_hw(out='p_hw.png', target='p209'):
    cv, dw, dh = canvas(target)
    header(cv, dw, '硬件信息', refresh=True)
    bt, row_h = m_hw(dh)
    items = [('SoC 平台', 'Qualcomm Snapdragon 8 Gen 1'), ('处理器厂商', 'Qualcomm'),
             ('CPU 型号', 'SM8450'), ('CPU 核心数', '8 核'),
             ('CPU 频率簇', '8 核（4×3.00 GHz + 4×2.40 GHz）'), ('系统主 ABI', 'arm64-v8a'),
             ('支持 ABI', 'arm64-v8a / armeabi-v7a / armeabi'), ('运行内存', '8.0 GB（已用 4.6 GB / 可用 3.4 GB）'),
             ('内部存储', '118.2 GB（可用 52.4 GB）'), ('外部存储', '24.0 GB（可用 18.1 GB）'),
             ('GPU / 图形', 'adreno · OpenGL ES 3.2'), ('已运行时间', '1 天 03:24:18')]
    for i, (lab, val) in enumerate(items):
        l, r = 16, dw - 16
        y = 68 + i * (row_h + 6)
        cv.round_box(l, y, r, y + row_h, 9, C_ROW, C_FRAME_D, 1)
        cv.rect(l + 8, y + 10, l + 11, y + row_h - 10, C_ACCENT if i % 2 == 0 else C_ACC_DIM)
        cv.draw_left('entry_font.dat', 4, lab, l + 22, y + max(14, row_h * 29 // 100), C_SUB)
        sys_text(cv, val, l + 22, y + max(34, row_h * 70 // 100), r - l - 34, 21, C_TEXT)
    bw = 118
    button(cv, 16, bt, 16 + bw, bt + 46, '上一页', True)
    button(cv, dw - 16 - bw, bt, dw - 16, bt + 46, '下一页', True)
    cv.draw_centered('entry_font.dat', 4, '第 2/3 页 · 36 项', dw / 2.0, bt + 23, C_SUB)
    cv.im.convert('RGB').save(out, optimize=True)
    print('saved', out, cv.im.size)


# ---------------- 文件管理 ----------------
def page_files(out='p_files.png', target='p209'):
    cv, dw, dh = canvas(target)
    header(cv, dw, '文件管理')
    glass_circle(cv, dw - 30, 28, 19, C_ACCENT, 2)
    sys_text(cv, '/storage/emulated/0/Download', 18, 76, dw - 36, 21, C_ACCENT)
    chips = ['内部存储', '应用目录', '排序：名称', '隐藏：关']
    gap, bw = 8, (dw - 32 - 8) // 2
    for i, txt in enumerate(chips):
        l = 16 + (i % 2) * (bw + gap)
        t = 98 + (i // 2) * 44
        rp.glass_pill(cv, l, t, l + bw, t + 38, C_ACCENT, 30, 22, 190, 56, 82)
        cv.draw_centered('entry_font.dat', 4, txt, l + bw / 2.0, t + 19, C_SUB)
    cv.draw_left('entry_font.dat', 4, '共 18 项 · 第 1/2 页', 18, 192, C_LABEL)
    cv.draw_right('entry_font.dat', 4, '点按 · 长按多选 · 滑动翻页', dw - 20, 192, C_LABEL)
    btn_top, rows = m_files(dh)
    names = ['Download', 'GPSSpeed', 'stats.csv', 'feedback.txt', 'screenshot_2k.png',
             'skin_backup', 'logcat.txt', 'README.md', 'nanovg_demo.apk', 'track.gpx',
             'notes.ini', 'config.xml', 'data.json', 'crash.log', 'report.csv', 'archive.zip']
    sizes = ['2.4 MB', '18 项', '1.2 KB', '3.4 KB', '486 KB', '6 项', '12.8 KB', '2.1 KB',
             '7.8 MB', '42.6 KB', '860 B', '1.9 KB', '4.4 KB', '9.6 KB', '22.1 KB', '8.2 MB']
    rh = 44
    for i in range(rows):
        y = 202 + i * rh
        cy = y + rh // 2
        if i >= len(names):
            break
        selected = (i == 1)
        cv.round_box(16, y, dw - 16, y + rh - 4, 10, C_BTNHI if selected else C_ROW,
                     C_ACCENT if selected else C_FRAME_D, 1)
        if i == 0:
            cv.round_box(28, cy - 7, 48, cy + 8, 3, C_YEL, C_YEL, 1)
            cv.rect(28, cy - 9, 40, cy - 5, C_YEL)
        else:
            ic = C_ACCENT if names[i].endswith('.apk') else (C_GREEN if names[i].endswith(('.txt', '.csv', '.md')) else C_SUB)
            cv.round_box(30, cy - 10, 46, cy + 9, 3, (8, 20, 32), ic, 1)
            cv.rect(35, cy - 2, 41, cy, ic)
            cv.rect(35, cy + 3, 41, cy + 5, ic)
        sys_text(cv, names[i], 58, cy, dw - 178, 21, C_TEXT)
        if i == 0:
            rp.draw_chevron_right(cv, dw - 30, cy, C_YEL, half=7.2, halfw=4.0)
        else:
            cv.draw_right('entry_font.dat', 4, sizes[i], dw - 30, cy, C_SUB)
    b0, b1, b2 = '上一级', '上一页', '下一页'
    gapb = 10
    bbw = (dw - 32 - gapb * 2) // 3
    for i, txt in enumerate((b0, b1, b2)):
        l = 16 + i * (bbw + gapb)
        button(cv, l, btn_top, l + bbw, btn_top + 52, txt, True)
    cv.im.convert('RGB').save(out, optimize=True)
    print('saved', out, cv.im.size)


# ---------------- 文本查看 ----------------
def wrap_width(text, measure, max_w):
    """按宽度贪心折行（与 EntryView.sysWrapLines 一致：CJK 逐字断行）"""
    out, i, n = [], 0, len(text)
    while i < n:
        if text[i] == ' ':
            i += 1
            continue
        ln = 1
        while i + ln <= n and measure(text[i:i + ln]) <= max_w:
            ln += 1
        ln -= 1
        if ln < 1:
            ln = 1
        while i + ln < n and text[i + ln] in '）〕｝］〉」』】、，。．！？；：…％,.)]}:;!?%':
            ln += 1
        while ln > 1 and text[i + ln - 1] in '（〔｛［〈「『【《':
            ln -= 1
        out.append(text[i:i + ln].strip())
        i += ln
    return out


def page_files_empty(out='p_files_empty.png', target='p209',
                     msg='无权限读取该目录（请用「应用目录」或授予存储权限）'):
    """文件管理：无权限/空目录空态（多行卡片，验证不溢出画布）"""
    cv, dw, dh = canvas(target)
    header(cv, dw, '文件管理')
    glass_circle(cv, dw - 30, 28, 19, C_ACCENT, 2)
    sys_text(cv, '/storage/emulated', 18, 76, dw - 36, 21, C_ACCENT)
    chips = ['内部存储', '应用目录', '排序：名称 ↑', '隐藏：关']
    gap, bw = 8, (dw - 32 - 8) // 2
    for i, txt in enumerate(chips):
        l = 16 + (i % 2) * (bw + gap)
        t = 98 + (i // 2) * 44
        rp.glass_pill(cv, l, t, l + bw, t + 38, C_ACCENT, 30, 22, 190, 56, 82)
        cv.draw_centered('entry_font.dat', 4, txt, l + bw / 2.0, t + 19, C_SUB)
    cv.draw_left('entry_font.dat', 4, '共 0 项 · 第 1/1 页', 18, 192, C_LABEL)
    cv.draw_right('entry_font.dat', 4, '点按 · 长按多选 · 滑动翻页', dw - 20, 192, C_LABEL)
    btn_top, rows = m_files(dh)
    row_y0 = 202
    max_w = min(dw - 96, 620)
    from PIL import ImageFont
    _ft = ImageFont.truetype('/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc', max(8, int(round(21 * cv.S))))
    measure = lambda t: _ft.getlength(t) / cv.S
    lines = wrap_width(msg, measure, max_w)
    line_h = 30
    cx = dw / 2.0
    cy = (row_y0 + 8 + btn_top - 10) / 2.0
    w = min(max(max(measure(l) for l in lines) + 56, 220), dw - 32)
    h = len(lines) * line_h + 36
    cl, cr = round(cx - w / 2), round(cx + w / 2)
    ct, cb = round(cy - h / 2), round(cy + h / 2)
    cv.round_box(cl, ct, cr, cb, 12, C_ROW, C_FRAME_D, 1)
    cv.rect(cl + 14, ct + 14, cl + 17, cb - 14, C_ACC_DIM)
    y = cy - (len(lines) - 1) * line_h / 2.0
    for ln in lines:
        cv.draw_centered('entry_font.dat', 4, ln, cx + 1.5, y, C_LABEL)
        y += line_h
    bbw = (dw - 32 - 10 * 2) // 3
    for i, txt in enumerate(('上一级', '上一页', '下一页')):
        l = 16 + i * (bbw + 10)
        button(cv, l, btn_top, l + bbw, btn_top + 52, txt, i == 0)
    cv.im.convert('RGB').save(out, optimize=True)
    print('saved', out, cv.im.size)


def page_text(out='p_text.png', target='p209'):
    cv, dw, dh = canvas(target)
    header(cv, dw, '文本查看')
    sys_text(cv, 'stats.csv', 18, 76, dw - 36, 21, C_ACCENT)
    cv.draw_left('entry_font.dat', 4, 'UTF-8 · 1.2 KB · 12 行', 18, 100, C_SUB)
    cv.hline(16, dw - 16, 112, C_FRAME_D)
    btn, lines = m_text(dh)
    body = ['section,metric,value', 'trip,max_kmh,128.0', 'trip,distance_km,12.430',
            'trip,moving_s,1440.0', 'trip,gps_gap_count,2', 'trip,gps_gap_s,18.0',
            'total,distance_km,168.300', 'total,moving_s,22320.0', 'total,trip_count,12',
            'last,distance_km,11.600', 'last,moving_s,1320.0', 'last,max_kmh,121.0']
    for i in range(lines):
        if i >= len(body):
            break
        sys_text(cv, body[i], 20, 124 + i * 24, dw - 40, 20, C_TEXT)
    cv.draw_left('entry_font.dat', 4, 'stats.csv', 18, btn - 13, C_LABEL)
    cv.draw_right('entry_font.dat', 4, '第 1 / 1 页', dw - 18, btn - 13, C_SUB)
    gap = 8
    bw = (dw - 32 - gap * 2) // 3
    for i, txt in enumerate(('上一页', '下一页', '返回列表')):
        l = 16 + i * (bw + gap)
        button(cv, l, btn, l + bw, btn + 54, txt, True)
    cv.im.convert('RGB').save(out, optimize=True)
    print('saved', out, cv.im.size)


# ---------------- GNSS 检测 ----------------
def page_gnss(out='p_gnss.png', target='p209'):
    cv, dw, dh = canvas(target)
    header(cv, dw, 'GNSS 检测')
    cv.round_box(16, 64, dw - 16, 118, 14, C_PANEL, C_FRAME, 1)
    cv.dot(36, 86, 5, C_GREEN)
    cv.draw_left('entry_font.dat', 2, '已定位', 50, 86, C_GREEN)
    sys_text(cv, '卫星 可见 24 · 参与 12    更新 0 秒前', 50, 108, dw - 66, 17, C_SUB)
    btn, row_h = m_gnss(dh)
    rows = [('定位权限', '已授权（精确位置）', C_GREEN), ('位置服务', 'GPS 已开启', C_GREEN),
            ('数据来源', '内置 GNSS · NMEA + GnssStatus', C_SUB),
            ('定位状态', '已定位（3D Fix） · 可见 24 / 参与 12 颗', C_GREEN)]
    for i, (lab, val, col) in enumerate(rows):
        y = 126 + i * (row_h + 6)
        cv.round_box(16, y, dw - 16, y + row_h, 8, C_ROW, C_FRAME_D, 1)
        cv.rect(24, y + 9, 27, y + row_h - 9, C_ACCENT if i % 2 == 0 else C_ACC_DIM)
        cv.draw_left('entry_font.dat', 4, lab, 38, y + row_h // 2 - 20, C_SUB)
        sys_text(cv, val, 38, y + row_h // 2 + 11, dw - 72, 21, col)
    # 经纬度行（HDOP 右对齐在同一行）
    y = 126 + 4 * (row_h + 6)
    cv.round_box(16, y, dw - 16, y + row_h, 8, C_ROW, C_FRAME_D, 1)
    cv.rect(24, y + 9, 27, y + row_h - 9, C_ACCENT)
    cv.draw_left('entry_font.dat', 4, '经纬度', 38, y + row_h // 2 - 20, C_SUB)
    cv.draw_right('entry_font.dat', 4, 'HDOP 0.8', dw - 32, y + row_h // 2 - 20, C_SUB)
    sys_text(cv, '北纬 30.123456°   东经 104.123456°', 38, y + row_h // 2 + 11, dw - 72, 21, C_ACCENT)
    rest = [('海拔 / 速度', '128 m   ·   46.2 km/h（显示 46）', C_TEXT),
            ('航向', '318°', C_TEXT),
            ('最近 NMEA', '$GNRMC,032519.00,A,3012.3456,N,10412.3456,E,0.42,318.2,211226,,,A*6C', C_SUB)]
    for k, (lab, val, col) in enumerate(rest):
        y = 126 + (5 + k) * (row_h + 6)
        cv.round_box(16, y, dw - 16, y + row_h, 8, C_ROW, C_FRAME_D, 1)
        cv.rect(24, y + 9, 27, y + row_h - 9, C_ACCENT if (5 + k) % 2 == 0 else C_ACC_DIM)
        cv.draw_left('entry_font.dat', 4, lab, 38, y + row_h // 2 - 20, C_SUB)
        sys_text(cv, val, 38, y + row_h // 2 + 11, dw - 72, 17 if k == 2 else 21, col)
    mid = dw // 2
    button(cv, 16, btn, mid - 4, btn + 52, 'NMEA 日志', True)
    button(cv, mid + 4, btn, dw - 16, btn + 52, '卫星状态', True)
    cv.im.convert('RGB').save(out, optimize=True)
    print('saved', out, cv.im.size)


# ---------------- NMEA 日志 ----------------
def page_nmea(out='p_nmea.png', target='p209'):
    cv, dw, dh = canvas(target)
    header(cv, dw, 'NMEA 日志')
    btn, lines = m_nmea(dh)
    total = 240
    pages = max(1, (total + lines - 1) // lines)
    cv.draw_left('entry_font.dat', 4, f'最近 {total} 条 · 第 1/{pages} 页（新→旧）', 18, 76, C_SUB)
    cv.hline(16, dw - 16, 90, C_FRAME_D)
    samples = ['$GNGGA,032519.00,3012.3456,N,10412.3456,E,1,12,0.8,512.3,M,-32.1,M,,*5E',
               '$GNRMC,032519.00,A,3012.3456,N,10412.3456,E,0.42,318.2,211226,,,A*6C',
               '$GPGSV,3,1,11,05,42,318,42,12,38,140,38,18,34,215,34,24,29,088,29*75',
               '$BDGSV,2,1,09,06,44,201,44,09,40,150,40,16,36,309,36,21,31,045,31*7A',
               '$GNGSA,A,3,05,12,18,24,06,09,16,21,,,,,1.2,0.8,0.9*2C',
               '$GNVTG,318.2,T,,M,0.42,N,0.78,K,A*3E', '$GNZDA,032519.00,21,12,2026,00,00*4F']
    cols = [C_GREEN, C_ACCENT, C_YEL, C_YEL, C_YEL, C_SUB, C_SUB]
    for i in range(lines):
        if i >= total:
            break
        k = i % len(samples)
        cv.draw_left('entry_font.dat', 4, f'{240 - i:02d}', 18, 108 + i * 24, C_LABEL)
        cv.draw_left_trunc('entry_font.dat', 4, samples[k], 50, 108 + i * 24, dw - 74, cols[k])
    for i, txt in enumerate(('上页(旧)', '下页(新)', '最新', '返回 GNSS')):
        l, r, t, b = nmea_btn(dw, dh, i)
        button(cv, l, t, r, b, txt, i != 0)
    cv.im.convert('RGB').save(out, optimize=True)
    print('saved', out, cv.im.size)


# ---------------- 在轨卫星 ----------------
def page_sat(out='p_sat.png', target='p209', n=24, total_found=None):
    cv, dw, dh = canvas(target)
    header(cv, dw, '卫星状态')
    af = cv.font('entry_font.dat')

    def tw(fid, s):
        return (af.width8(fid, s) + 255) >> 8

    specs = [('G', 5, 42), ('G', 12, 38), ('G', 18, 34), ('G', 24, 29), ('G', 31, 25), ('G', 7, 18),
             ('B', 6, 44), ('B', 9, 40), ('B', 16, 36), ('B', 21, 31), ('B', 27, 24), ('B', 41, 15),
             ('R', 3, 39), ('R', 11, 33), ('R', 14, 27), ('R', 19, 20),
             ('E', 4, 35), ('E', 9, 30), ('E', 21, 22), ('E', 30, 12),
             ('Q', 2, 41), ('Q', 4, 26), ('Q', 193, 14), ('G', 29, 9)]
    sats = specs[:n]
    total = n if total_found is None else total_found
    idx = {'B': 1, 'R': 2, 'E': 3, 'Q': 4}
    live = [0] * 5
    for s, p, snr in sats:
        live[idx.get(s, 0)] += 1
    valid = n > 0
    show = min(n, 16)

    chart_top = 122
    avail = dh - 16 - chart_top
    chart_h = max(220, min(480, int(dh * 0.48)))
    chart_bottom = chart_top + chart_h
    table_title_cy = chart_bottom + 26
    rows_y0 = table_title_cy + 18
    step = (dh - 16 - rows_y0 - 4 * 6) // 5
    step = max(40, min(76, step))

    # 摘要卡
    cv.round_box(16, 64, dw - 16, 118, 14, C_PANEL, C_FRAME, 1)
    cv.dot(36, 86, 5, C_GREEN if valid else C_YEL)
    x = 50
    if valid:
        cv.draw_left('entry_font.dat', 4, '实时搜到', x, 86, C_SUB)
        x += tw(4, '实时搜到') + 6
        cv.draw_left('entry_font.dat', 2, str(total), x, 86, C_ACCENT)
        x += tw(2, str(total)) + 5
        cv.draw_left('entry_font.dat', 4, '颗', x, 86, C_SUB)
        x += tw(4, '颗') + 8
    else:
        cv.draw_left('entry_font.dat', 2, '未读取到实时搜星', x, 86, C_YEL)
        x += tw(2, '未读取到实时搜星') + 8
    cv.draw_left_trunc('entry_font.dat', 4, '· 在轨约 136 颗（公开约值）', x, 86, max(60, dw - 28 - x), C_LABEL)
    cv.draw_left('entry_font.dat', 4, '主搜频段 L1 1575.42 MHz', 50, 108, C_LABEL)
    if valid and total > show:
        cv.draw_right('entry_font.dat', 4, f'最强 {show} 颗', dw - 26, 108, C_LABEL)

    # 柱状图卡
    cv.round_box(16, chart_top, dw - 16, chart_bottom, 14, C_PANEL, C_FRAME, 1)
    cv.rect(28, chart_top + 8, 31, chart_top + 24, C_ACCENT)
    cv.draw_left('entry_font.dat', 2, '实时搜到的卫星', 40, chart_top + 16, C_TEXT)
    cv.draw_left('entry_font.dat', 4, '柱高 = 信噪比 0~50 dB-Hz', 40, chart_top + 34, C_LABEL)
    base_y = chart_bottom - 40
    code_cy = base_y + 13
    band_cy = base_y + 27
    bars_top = chart_top + 48
    max_h = max(24, min(390, base_y - bars_top - 16))
    if not valid:
        mid_y = (bars_top + base_y) // 2
        cv.draw_centered('entry_font.dat', 3, '未获取到实时搜星数据', dw / 2.0, mid_y - 12, C_SUB)
        cv.draw_centered('entry_font.dat', 4, '请打开 GPS 测速并到窗边/户外', dw / 2.0, mid_y + 14, C_LABEL)
    else:
        cv.hline(30, dw - 30, base_y - max_h, C_LINE)
        cv.hline(30, dw - 30, base_y - max_h // 2, C_LINE)
        cv.hline(30, dw - 30, base_y + 1, C_FRAME_D)
        total_w = dw - 60
        gap_col = 3
        f_code, f_num, f_band = 4, 8, 10
        codes, min_w = [], []
        for _ in range(2):
            sumw = 0
            codes, min_w = [], []
            for s, p, snr in sats[:show]:
                code = f'{s}{p:02d}' if p < 100 else f'{s}{p}'
                codes.append(code)
                cw = max(8, tw(f_code, code), tw(f_band, {'B': 'B1', 'R': 'G1', 'E': 'E1'}.get(s, 'L1')),
                         tw(f_num, '50')) + gap_col
                min_w.append(cw)
                sumw += cw
            if sumw <= total_w:
                break
            if f_code != 10 or f_band != 10:
                f_code, f_band, gap_col = 10, 10, 2
                continue
            break
        sum_min = sum(min_w)
        extra = min(8, (total_w - sum_min) // show) if sum_min < total_w else 0
        used = sum_min + extra * show
        x0 = 30 + max(0, (total_w - used) // 2)
        for i, (s, p, snr) in enumerate(sats[:show]):
            cw = min_w[i] + extra
            cx = x0 + cw / 2.0
            x0 += cw
            bw = max(6, min(26, cw - 10))
            sc = {'B': C_YEL, 'R': C_GREEN, 'E': C_SUB, 'Q': C_SUB}.get(s, C_ACCENT)
            sn = max(0, min(50, snr))
            bh = max_h * sn // 50
            if bh < 2 and sn > 0:
                bh = 2
            cv.rect(cx - bw / 2, base_y - max_h, cx + bw / 2, base_y, C_ROW)
            bar_top = base_y - bh
            if bh > 0:
                cv.rect(cx - bw / 2, bar_top, cx + bw / 2, base_y, sc)
            plot_top = base_y - max_h
            if bar_top - 11 - 7 >= plot_top + 2:
                label_cy = bar_top - 11; label_col = C_TEXT
            elif bh >= 17:
                label_cy = bar_top + 8; label_col = C_BG
            else:
                label_cy = plot_top + 9
                label_col = C_TEXT if (label_cy + 7 <= bar_top + 1) else C_BG
            cv.draw_centered('entry_font.dat', f_num, str(min(50, snr)), cx, label_cy, label_col)
            cv.draw_centered('entry_font.dat', f_code, codes[i], cx, code_cy, sc)
            cv.draw_centered('entry_font.dat', f_band, {'B': 'B1', 'R': 'G1', 'E': 'E1'}.get(s, 'L1'), cx, band_cy, C_SUB)

    # 星座表
    cv.rect(18, table_title_cy - 9, 21, table_title_cy + 9, C_ACCENT)
    cv.draw_left('entry_font.dat', 2, '星座 · 频段分布', 30, table_title_cy, C_TEXT)
    cv.draw_right('entry_font.dat', 4, '高亮 = 主搜频段 · 实时', dw - 26, table_title_cy, C_LABEL)
    names = ['GPS', '北斗', 'GLONASS', 'Galileo', 'QZSS']
    ctrys = ['美国', '中国', '俄罗斯', '欧盟', '日本']
    cnts = ['31 颗', '48 颗', '24 颗', '28 颗', '5 颗']
    bands = ['L1 1575.42 · L2 1227.60 · L5 1176.45', 'B1I 1561.10 · B1C 1575.42 · B2 1176.45 · B3 1268.52',
             'L1 1602.00 · L2 1246.00', 'E1 1575.42 · E5 1176.45 · E6 1278.75', 'L1 1575.42 · L2 1227.60 · L5 1176.45']
    cols = [C_ACCENT, C_YEL, C_GREEN, C_SUB, C_SUB]
    for i in range(5):
        y = rows_y0 + i * step
        row_h = step - 4
        cv.round_box(16, y, dw - 16, y + row_h, 7, C_ROW, C_FRAME_D, 1)
        cv.draw_left('entry_font.dat', 3, names[i], 30, y + 15, cols[i])
        cv.draw_right('entry_font.dat', 4, cnts[i], dw - 100, y + 15, cols[i])
        cv.draw_right('entry_font.dat', 4, f'搜到 {live[i]}', dw - 26, y + 15, cols[i] if live[i] > 0 else C_LABEL)
        cv.draw_left_trunc('entry_font.dat', 10, f'{ctrys[i]} · {bands[i]}', 30, y + row_h - 12, dw - 60, C_SUB)
    cv.im.convert('RGB').save(out, optimize=True)
    print('saved', out, cv.im.size)


# ---------------- 详情页（WiFi / SIM / 关于） ----------------
def page_det(title, status, right, sc, labels, values, btn0, btn1, out, target='p209',
             accent_rows=(), btn_left=None, wrap=False):
    cv, dw, dh = canvas(target)
    header(cv, dw, title)
    cv.round_box(16, 64, dw - 16, 118, 14, C_PANEL, C_FRAME, 1)
    cv.dot(36, 86, 5, sc)
    cv.draw_left('entry_font.dat', 2, status, 50, 86, sc)
    sys_text(cv, right, 50, 108, dw - 66, 17, C_SUB)
    n = len(labels)
    bt, row_h = m_det(dh, n)
    for i in range(n):
        y = 126 + i * (row_h + 4)
        cv.round_box(16, y, dw - 16, y + row_h, 8, C_ROW, C_FRAME_D, 1)
        cv.rect(24, y + 9, 27, y + row_h - 9, C_ACCENT if i % 2 == 0 else C_ACC_DIM)
        col = C_ACCENT if i in accent_rows else C_TEXT
        if wrap:
            lines = rp.wrap_text_lines(cv, values[i], dw - 72, 17)
            tight = len(lines) > 1 and row_h < 75
            fs = 15 if tight else 17
            label_off = 9 if tight else max(10, min(17, row_h * 0.18))
            label_cy = y + label_off
            cv.draw_left('entry_font.dat', 4, labels[i], 38, label_cy, C_SUB)
            line_h = 18 if tight else 21
            if tight:
                cy0 = y + 31
            else:
                block_cy = (label_off + 9 + row_h - 6) / 2.0
                cy0 = y + block_cy - (len(lines) - 1) * line_h / 2.0
            for k, ln in enumerate(lines):
                sys_text(cv, ln, 38, cy0 + k * line_h, dw - 72, fs, col)
            continue
        cv.draw_left('entry_font.dat', 4, labels[i], 38, y + row_h // 2 - 20, C_SUB)
        sys_text(cv, values[i], 38, y + row_h // 2 + 11, dw - 72, 21, col)
    if btn_left is not None:
        gap, bw = 8, (dw - 32 - 8 * 2) // 3
        for k, txt in enumerate((btn_left, btn0, btn1)):
            l = 16 + k * (bw + gap)
            button(cv, l, bt, l + bw, bt + 52, txt, True)
    else:
        mid = dw // 2
        button(cv, 16, bt, mid - 4, bt + 52, btn0, True)
        button(cv, mid + 4, bt, dw - 16, bt + 52, btn1, True)
    cv.im.convert('RGB').save(out, optimize=True)
    print('saved', out, cv.im.size)


def page_wifi(out='p_wifi.png', target='p209'):
    page_det('WiFi 检测', '已连接 WLAN', '-52 dBm · 5 GHz · 433 Mbps', C_GREEN,
             ['无线状态', '网络名称', '信号质量', '频段协议', '链路速率', 'IP / 网关', 'DNS / 掩码', 'MAC / 接口', '无线能力'],
             ['已开启 · 已连接', 'GPS测速-5G', '-52 dBm · 等级 4/4 · 极佳', '5 GHz · 信道 36 · 5180 MHz · Wi-Fi 5',
              '433 Mbps（当前） · 最大 866 Mbps', '192.168.1.23 / 192.168.1.1',
              '192.168.1.1, 8.8.8.8 / 255.255.255.0', 'wlan0 · A4:5E:60:12:34:56', '2.4G / 5G · 无 6G · 支持直连'],
             '打开 WLAN 设置', '刷新检测', out, target, accent_rows=(1, 2, 5))


def page_sim(out='p_sim.png', target='p209'):
    page_det('SIM 卡检测', 'SIM 就绪', '中国移动 · 信号等级 4/4', C_GREEN,
             ['SIM 卡状态', 'SIM 运营商', '网络注册', '网络制式', '信号强度', '移动数据', '多卡订阅', '电话类型', '硬件特性'],
             ['就绪', '中国移动 · 460/00 · 国家 CN', 'CHINA MOBILE · 460/00 · CN · 非漫游',
              '数据 5G NR · 语音 4G LTE', '-78 dBm · ASU 15 · 等级 4/4', '开 · 飞行模式：关',
              '活跃订阅 2 张 · 卡1 移动 / 卡2 联通', 'GSM · SIM 已就绪', '硬件支持：GSM / LTE / eSIM'],
             '打开网络设置', '刷新检测', out, target, accent_rows=(1, 2, 4))


def page_about(out='p_about.png', target='p209'):
    page_det('关于详情', '安卓版', 'v2.3.4 · 无联网上传', C_GREEN,
             ['应用名称', '当前版本', '应用包名', '适配平台', '界面主题', '核心功能', '隐私说明', '制作信息', 'GitHub 仓库'],
             ['GPS测速（GPSSpeed）', 'v2.3.4 · Build 35', 'io.github.hsdcy.gpsspeed',
              'Android 6.0 – 17（minSdk 23 / targetSdk 36）',
              '8 套主题 · 手机 16:9–21:9 横竖屏（含 720p/1.5K/2K）· 车机 16:9 / 8:3 / 5:3',
              'GPS 测速 · 统计 · 硬件/WiFi/SIM · GNSS与卫星 · 文件管理',
              '不联网、不上传；不读 IMEI/IMSI/短信/通讯录；电话权限仅读 SIM 状态/信号',
              'GPS测速 · Java 原生 · 3.2× 抗锯齿字库 · 离线渲染校验', 'https://github.com/hsdcy/GPSSpeed'],
             '刷新信息', '返回设置首页', out, target, accent_rows=(1, 2, 8), btn_left='问题反馈', wrap=True)


# ---------------- 布局断言（CI 用） ----------------
def assert_portrait_layout():
    """校验各画幅下竖屏设置页关键区段不重叠、不越界（与 Java 度量公式同源）。"""
    for target, (dw, dh, _W, _H, _bg) in sorted(P_TARGETS.items()):
        assert dw == 450
        card_h, gap_y, top = m_home(dh)
        assert 56 <= card_h <= 96, (target, card_h)
        bottom = top + 8 * card_h + 7 * gap_y
        assert bottom <= dh - 4, (target, 'home bottom', bottom)
        m = m_stats(dh)
        assert m['y3'] + m['tg'] <= m['bt'] - 4, (target, 'stats toggle overlap')
        assert m['bt'] + 50 <= dh, (target, 'stats buttons off-screen')
        assert m['h0'] >= 194 and m['h1'] >= 110 and m['h2'] >= 142, (target, 'stats card too small')
        area, h, atop, agap = m_adv(dh)
        assert atop + 6 * h + 5 * agap <= dh - 60 - 6, (target, 'adv tiles overlap export button')
        bt, row_h = m_hw(dh)
        assert 68 + 12 * row_h + 11 * 6 <= bt - 4, (target, 'hw rows overlap buttons')
        assert row_h >= 40, (target, 'hw row too short')
        fbt, rows = m_files(dh)
        assert 202 + rows * 44 <= fbt - 4, (target, 'file rows overlap buttons')
        assert rows >= 8, (target, 'file rows too few')
        gbt, grow = m_gnss(dh)
        assert 126 + 8 * grow + 7 * 6 <= gbt - 4, (target, 'gnss rows overlap buttons')
        assert grow >= 52, (target, 'gnss row too short')
        nbt, nlines = m_nmea(dh)
        assert 108 + nlines * 24 <= nbt - 4, (target, 'nmea lines overlap buttons')
        assert nmea_btn(dw, dh, 3)[3] <= dh - 8, (target, 'nmea buttons overflow bottom')
        assert nmea_btn(dw, dh, 2)[2] >= 108 + nlines * 24 - 4, (target, 'nmea 2x2 buttons overlap lines')
        tbt, tlines = m_text(dh)
        assert 124 + (tlines - 1) * 24 <= tbt - 20, (target, 'text lines overlap buttons')
        for n in (9,):
            dbt, drow = m_det(dh, n)
            assert 126 + n * drow + (n - 1) * 4 <= dbt - 4, (target, 'det rows overlap buttons')
            assert drow >= 46, (target, 'det row too short')
        chart_h = max(220, min(480, int(dh * 0.48)))
        chart_bottom = 122 + chart_h
        step = max(40, min(76, (dh - 16 - (122 + chart_h + 26 + 18) - 4 * 6) // 5))
        assert chart_bottom + 18 + 5 * step <= dh - 4, (target, 'sat table off-screen')
    print('ALL PORTRAIT SETTINGS LAYOUT ASSERTIONS PASSED')


if __name__ == '__main__':
    which = sys.argv[1:] if len(sys.argv) > 1 else ['p209']
    outdir = os.environ.get('OUTDIR', '/tmp/portrait_settings')
    os.makedirs(outdir, exist_ok=True)
    for t in which:
        page_home(os.path.join(outdir, f'{t}_home.png'), t)
        page_stats(os.path.join(outdir, f'{t}_stats.png'), t)
        page_adv(os.path.join(outdir, f'{t}_adv.png'), t)
        page_hw(os.path.join(outdir, f'{t}_hw.png'), t)
        page_files(os.path.join(outdir, f'{t}_files.png'), t)
        page_text(os.path.join(outdir, f'{t}_text.png'), t)
        page_gnss(os.path.join(outdir, f'{t}_gnss.png'), t)
        page_nmea(os.path.join(outdir, f'{t}_nmea.png'), t)
        page_sat(os.path.join(outdir, f'{t}_sat.png'), t)
        page_wifi(os.path.join(outdir, f'{t}_wifi.png'), t)
        page_sim(os.path.join(outdir, f'{t}_sim.png'), t)
        page_about(os.path.join(outdir, f'{t}_about.png'), t)
    assert_portrait_layout()
