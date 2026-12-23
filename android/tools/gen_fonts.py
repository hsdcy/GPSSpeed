# -*- coding: utf-8 -*-
# 重新生成安卓版复用的 AAFN 字库：在原字符集基础上并入安卓界面新增文案字符
import glob, os, re, struct, sys
from PIL import Image, ImageDraw, ImageFont

NOTOB = '/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc'
NOTOR = '/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc'
LIBB  = '/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf'
# 基准字号逻辑像素，按 3.2 倍生成 3200×1440 手机 2K 母版字库
BASE_FONTS = [
    (NOTOB, 2, 24), (NOTOB, 2, 46), (NOTOB, 2, 21), (NOTOR, 2, 21), (NOTOR, 2, 17),
    (LIBB, 0, 38), (LIBB, 0, 24), (LIBB, 0, 22), (LIBB, 0, 18), (NOTOR, 2, 22),
    (LIBB, 0, 12),
]
FONT_SCALE = 3.2
FONTS = [(p, idx, int(round(px * FONT_SCALE))) for (p, idx, px) in BASE_FONTS]
SKINS = '星夜蓝极光青霓虹红琥珀橙萤火绿暮光紫月光银玫瑰粉晴空蓝暖阳白'

def collect_c(cdir):
    cs = set()
    for fn in glob.glob(cdir + '/*.c'):
        s = open(fn, encoding='utf-8', errors='ignore').read()
        for m in re.finditer(r'L"((?:[^"\\]|\\.)*)"', s):
            t = m.group(1)
            for ch in t:
                if ord(ch) > 126: cs.add(ch)
    return cs

def collect_java(files):
    cs = set()
    for fn in files:
        s = open(fn, encoding='utf-8').read()
        for m in re.finditer(r'"((?:[^"\\]|\\.)*)"', s):
            for ch in m.group(1):
                if ord(ch) > 126: cs.add(ch)
    return cs

def build(outfn, cjks, special1):
    chars = set(cjks)
    chars.update(chr(c) for c in range(32, 127))  # 中文字库里也必须包含 ASCII，顶栏日期数字/坐标等用 CJK 字体绘制
    chars.update('×°·…—▲▼●○■□<>')
    CJK = ''.join(sorted(chars))
    ASC = ''.join(chr(c) for c in range(32, 127)) + '°·'
    print(outfn, 'CJK glyphs:', len(CJK))
    out = bytearray()
    out += b'AAFN' + struct.pack('<HH', 2, len(FONTS))
    for fid, (path, idx, px) in enumerate(FONTS):
        font = ImageFont.truetype(path, px, index=idx)
        asc, desc = font.getmetrics()
        if fid == 1: cs = special1
        elif fid == 3 and 'MAIN' in outfn: cs = SKINS
        elif fid in (0, 2, 3, 4, 9): cs = CJK
        else: cs = ASC
        recs = bytearray(); n = 0
        W = px * 4 + 32; BASE = px * 3
        for ch in cs:
            cp = ord(ch); adv = font.getlength(ch)
            img = Image.new('L', (W, W), 0)
            d = ImageDraw.Draw(img)
            d.text((px, BASE), ch, font=font, fill=255, anchor='ls')
            bb = img.getbbox()
            if ch == ' ' or bb is None:
                w = h = 0; left = 0; top = 0; alpha = b''
            else:
                left = bb[0] - px; top = bb[1] - BASE
                w = bb[2] - bb[0]; h = bb[3] - bb[1]
                alpha = img.crop(bb).tobytes()
            adv8 = max(0, min(65535, int(round(adv * 256))))
            recs += struct.pack('<HiiiBB', cp, adv8, left, top, w, h) + alpha
            n += 1
        out += struct.pack('<HhhH', px, asc, desc, n) + recs
    open(outfn, 'wb').write(out)
    print(' written', outfn, len(out), 'bytes')

A = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WINCE_DIR = os.path.join(os.path.dirname(A), 'wince')
if not os.path.isdir(WINCE_DIR) or not os.path.exists(os.path.join(WINCE_DIR, 'ui.c')):
    WINCE_DIR = '/home/user/github_sync/gpsrepo/wince'
ENTRY_C = os.path.join(WINCE_DIR, '设置入口_main.c')
cj_main = collect_c(WINCE_DIR) | collect_java([A + '/app/src/main/java/io/github/hsdcy/gpsspeed/MainView.java'])
cj_entry = collect_c(WINCE_DIR) | collect_java([A + '/app/src/main/java/io/github/hsdcy/gpsspeed/EntryView.java'])
# 入口字库还包含设置程序 C 源码中的固定文案
if os.path.exists(ENTRY_C):
    s = open(ENTRY_C, encoding='utf-8', errors='ignore').read()
    for m in re.finditer(r'L"((?:[^"\\]|\\.)*)"', s):
        for ch in m.group(1):
            if ord(ch) > 126: cj_entry.add(ch)
build(A + '/app/src/main/assets/font.dat', cj_main, '正北偏东南西NESW')
build(A + '/app/src/main/assets/entry_font.dat', cj_entry, '设置')
