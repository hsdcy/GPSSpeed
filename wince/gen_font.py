# -*- coding: utf-8 -*-
# 生成抗锯齿点阵字库 font.dat（供 WinCE 端直接 alpha 混合绘制，脱离设备 GDI 无抗锯齿限制）
import glob, os, re, struct
from PIL import Image, ImageDraw, ImageFont

SRC = os.path.dirname(os.path.abspath(__file__))
NOTOB = '/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc'
NOTOR = '/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc'
LIBB  = '/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf'

# 字体表：顺序必须与 ui.c 中 AA 字体 id 一致
FONTS = [
    ('CJK_BOLD24', NOTOB, 2, 24),
    ('CJK_BOLD46', NOTOB, 2, 46),
    ('CJK_BOLD21', NOTOB, 2, 21),
    ('CJK_REG21',  NOTOR, 2, 21),
    ('CJK_BOLD17', NOTOB, 2, 17),
    ('AR_BOLD38',  LIBB,  0, 38),
    ('AR_BOLD24',  LIBB,  0, 24),
    ('AR_BOLD22',  LIBB,  0, 22),
    ('AR_BOLD18',  LIBB,  0, 18),
    ('CJK_REG22',  NOTOR, 2, 22),
]
CJK_IDS = {0,1,2,3,4,9}

chars = set()
for fn in glob.glob(SRC + '/*.c'):
    s = open(fn, encoding='utf-8').read()
    for m in re.finditer(r'L"((?:[^"\\]|\\.)*)"', s):
        t = m.group(1).replace('\\n',' ').replace('\\r',' ').replace('\\t',' ').replace('\\"','"')
        for ch in t:
            if ord(ch) > 126: chars.add(ch)
for c in range(32, 127): chars.add(chr(c))
chars.update('°·…—')
CJK_CHARS = ''.join(sorted(chars))
ASCII_CHARS = ''.join(chr(c) for c in range(32, 127)) + '°·'
print('CJK chars:', len(CJK_CHARS))

out = bytearray()
out += b'AAFN' + struct.pack('<HH', 1, len(FONTS))
for fid, (name, path, idx, px) in enumerate(FONTS):
    font = ImageFont.truetype(path, px, index=idx)
    asc, desc = font.getmetrics()
    if fid == 0:   cs = CJK_CHARS
    elif fid == 1: cs = '正北偏东南西'
    elif fid == 2: cs = '北东南西'
    elif fid == 3: cs = '星夜蓝极光青霓虹红琥珀橙萤火绿暮光紫月光银玫瑰粉晴空蓝暖阳白' + '子丑寅卯辰巳午未申酉戌亥时'
    elif fid == 4: cs = '卫星信号海拔高度已定位搜索中端口错误入口m无数据时分:'
    elif fid == 9: cs = '端口错误'
    else:          cs = ASCII_CHARS
    recs = bytearray(); n = 0
    W = px * 4 + 32; BASE = px * 3
    for ch in cs:
        cp = ord(ch)
        adv = font.getlength(ch)
        img = Image.new('L', (W, W), 0)
        d = ImageDraw.Draw(img)
        d.text((px, BASE), ch, font=font, fill=255, anchor='ls')
        bb = img.getbbox()
        if ch == ' ' or bb is None:
            w = h = 0; left = 0; top = 0; alpha = b''
        else:
            left = bb[0] - px; top = bb[1] - BASE
            w = bb[2] - bb[0]; h = bb[3] - bb[1]
            if w > 255 or h > 255: raise RuntimeError('glyph too big')
            alpha = img.crop(bb).tobytes()
        adv8 = max(0, min(65535, int(round(adv * 256))))
        recs += struct.pack('<Hh h h BB', cp, adv8, left, top, w, h) + alpha
        n += 1
    out += struct.pack('<HhhH', px, asc, desc, n) + recs
    print('font %d %-11s px%-2d asc %d desc %d glyphs %d bytes %d' % (fid, name, px, asc, desc, n, len(recs)))
open(os.path.join(SRC, 'font.dat'), 'wb').write(out)
print('font.dat total bytes', len(out))
