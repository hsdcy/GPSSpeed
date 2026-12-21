# -*- coding: utf-8 -*-
# 重新设计 WinCE 多尺寸经典 DIB ICO：GPS测速 = 速度表盘+地球；设置 = 立体高清齿轮
import struct, math
from PIL import Image, ImageDraw, ImageFilter

S = 512

def lerp(c1, c2, t):
    return tuple(int(round(c1[i] + (c2[i]-c1[i])*t)) for i in range(3))

def radial_bg(w, h, c_in, c_out, cx=0.5, cy=0.42):
    img = Image.new('RGBA', (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            dx = (x / (w - 1) - cx) / 0.75
            dy = (y / (h - 1) - cy) / 0.75
            t = min(1.0, max(0.0, math.sqrt(dx*dx + dy*dy)))
            c = lerp(c_in, c_out, t)
            px[x, y] = (c[0], c[1], c[2], 255)
    return img

def make_tile(top, bot, border, margin=0.025, radius=0.21):
    w = h = S
    # 纵向渐变 + 顶部柔光
    img = Image.new('RGBA', (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            t = y / (h - 1)
            c = lerp(top, bot, t)
            # 顶部中央柔光
            gx = (x / (w - 1) - 0.5) / 0.55
            gy = (y / (h - 1) - 0.16) / 0.42
            g = max(0.0, 1.0 - math.sqrt(gx*gx + gy*gy))
            c = lerp(c, (120, 218, 255), 0.16 * g * g)
            px[x, y] = (c[0], c[1], c[2], 255)
    box = [int(S*margin), int(S*margin), int(S*(1-margin)), int(S*(1-margin))]
    mask = Image.new('L', (w, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle(box, radius=radius*S, fill=255)
    out = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    # 外框 + 内高光细线
    bd = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(bd)
    d.rounded_rectangle(box, radius=radius*S, outline=border, width=max(3, int(S*0.024)))
    inset = int(S*0.034)
    box2 = [box[0]+inset, box[1]+inset, box[2]-inset, box[3]-inset]
    d.rounded_rectangle(box2, radius=radius*S*0.9, outline=(255, 255, 255, 40), width=max(2, int(S*0.010)))
    out.alpha_composite(bd)
    return out

def grad_fill(mask, c1, c2, angle=45):
    """用线性渐变给蒙版上色"""
    w, h = mask.size
    g = Image.new('RGBA', (w, h))
    px = g.load()
    a = math.radians(angle)
    dx, dy = math.cos(a), math.sin(a)
    for y in range(h):
        for x in range(w):
            t = ((x/(w-1)-0.5)*dx + (y/(h-1)-0.5)*dy) + 0.5
            t = min(1.0, max(0.0, t))
            c = lerp(c1, c2, t)
            px[x, y] = (c[0], c[1], c[2], 255)
    res = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    res.paste(g, (0, 0), mask)
    return res

# ---------------- GPS测速：速度表盘 + 地球 ----------------
def draw_gps_icon():
    img = make_tile((14, 52, 108), (3, 12, 28), (66, 214, 255, 235))
    cx, cy = S*0.5, S*0.47

    # 表盘底盘（略深的圆形面板）
    face = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(face).ellipse([cx-205, cy-205, cx+205, cy+205], fill=(6, 24, 52, 185))
    img.alpha_composite(face)

    # 表盘弧形外圈（150°→390°，底部开口区间留给地球）
    arc = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    ad = ImageDraw.Draw(arc)
    r_arc = S*0.365
    for k in range(120):
        a0 = 150 + (390-150) * k / 120
        a1 = 150 + (390-150) * (k+1) / 120 + 1.2
        col = lerp((62, 236, 255), (30, 128, 255), k / 120.0)
        ad.arc([cx-r_arc, cy-r_arc, cx+r_arc, cy+r_arc], start=a0, end=a1, fill=col+(255,), width=int(S*0.052))
    img.alpha_composite(arc)

    # 刻度（9 根，亮白）+ 小刻度
    tk = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    td = ImageDraw.Draw(tk)
    for i in range(11):
        ang = math.radians(150 + 240 * i / 10.0)
        r1 = S*0.300
        r2 = S*(0.348 if i % 5 else 0.360)
        w = int(S*0.026) if i % 5 else int(S*0.034)
        x1, y1 = cx + r1*math.cos(ang), cy + r1*math.sin(ang)
        x2, y2 = cx + r2*math.cos(ang), cy + r2*math.sin(ang)
        td.line([x1, y1, x2, y2], fill=(236, 251, 255, 245), width=w)
        rr = w / 2
        td.ellipse([x1-rr, y1-rr, x1+rr, y1+rr], fill=(236, 251, 255, 245))
        td.ellipse([x2-rr, y2-rr, x2+rr, y2+rr], fill=(236, 251, 255, 245))
    img.alpha_composite(tk)

    # 指针（橙红渐变，指向右上方）
    ang = math.radians(316)
    tipx, tipy = cx + S*0.315*math.cos(ang), cy + S*0.315*math.sin(ang)
    angb = ang + math.radians(90)
    bw = S*0.052
    bx, by = cx - S*0.055*math.cos(ang), cy - S*0.055*math.sin(ang)
    needle_mask = Image.new('L', (S, S), 0)
    nd = ImageDraw.Draw(needle_mask)
    nd.polygon([(tipx, tipy),
                (bx + bw*math.cos(angb), by + bw*math.sin(angb)),
                (cx - S*0.13*math.cos(ang), cy - S*0.13*math.sin(ang)),
                (bx - bw*math.cos(angb), by - bw*math.sin(angb))], fill=255)
    # 圆角尖端
    rr = S*0.014
    nd.ellipse([tipx-rr, tipy-rr, tipx+rr, tipy+rr], fill=255)
    ng = grad_fill(needle_mask, (255, 168, 72), (255, 66, 54), angle=60)
    img.alpha_composite(ng)

    # 中心轴
    hub = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    hd = ImageDraw.Draw(hub)
    for r, col in ((S*0.070, (240, 252, 255, 255)), (S*0.050, (38, 176, 230, 255)), (S*0.026, (6, 24, 52, 255))):
        hd.ellipse([cx-r, cy-r, cx+r, cy+r], fill=col)
    img.alpha_composite(hub)

    # 底部地球（放在表盘底部开口处）
    ex, ey, er = cx, S*0.795, S*0.132
    # 地球放在开口里，稍微压住表盘底部边缘显得整体
    globe = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    gd = ImageDraw.Draw(globe)
    gd.ellipse([ex-er, ey-er, ex+er, ey+er], fill=(22, 116, 212, 255))
    # 海洋高光
    hi = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(hi).ellipse([ex-er*0.72, ey-er*0.82, ex+er*0.28, ey+er*0.10], fill=(92, 196, 255, 235))
    hi = hi.filter(ImageFilter.GaussianBlur(S*0.016))
    gmask = Image.new('L', (S, S), 0)
    ImageDraw.Draw(gmask).ellipse([ex-er, ey-er, ex+er, ey+er], fill=255)
    globe.paste(hi, (0, 0), gmask)
    # 大陆块（青绿）
    land = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    ld = ImageDraw.Draw(land)
    ld.polygon([(ex-er*0.62, ey-er*0.38), (ex-er*0.12, ey-er*0.52), (ex+er*0.08, ey-er*0.16),
                (ex-er*0.18, ey+er*0.02), (ex-er*0.55, ey-er*0.12)], fill=(96, 226, 168, 235))
    ld.polygon([(ex+er*0.20, ey-er*0.04), (ex+er*0.60, ey+er*0.02), (ex+er*0.50, ey+er*0.42),
                (ex+er*0.22, ey+er*0.30)], fill=(96, 226, 168, 225))
    ld.ellipse([ex-er*0.48, ey+er*0.26, ex-er*0.12, ey+er*0.52], fill=(96, 226, 168, 220))
    land = land.filter(ImageFilter.GaussianBlur(S*0.006))
    globe.paste(land, (0, 0), gmask)
    # 经纬线（细线）
    grid = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    grd = ImageDraw.Draw(grid)
    grd.ellipse([ex-er*0.48, ey-er, ex+er*0.48, ey+er], outline=(200, 240, 255, 110), width=max(2, int(S*0.008)))
    grd.arc([ex-er, ey-er*0.45, ex+er, ey+er*0.45], 0, 180, fill=(200, 240, 255, 110), width=max(2, int(S*0.008)))
    grd.ellipse([ex-er, ey-er, ex+er, ey+er], outline=(150, 236, 255, 255), width=max(3, int(S*0.018)))
    globe.alpha_composite(grid)
    img.alpha_composite(globe)
    return img

# ---------------- 设置：立体渐变齿轮 ----------------
def draw_box_icon():
    img = make_tile((22, 60, 90), (6, 18, 30), (64, 214, 238, 235))
    cx = cy = S*0.5
    # 齿轮与圆角齿
    mask = Image.new('L', (S, S), 0)
    md = ImageDraw.Draw(mask)
    n = 8
    r_out = S*0.392
    r_root = S*0.292
    for k in range(n):
        a = k * 360.0 / n
        pts = []
        for da, rr in ((-15.0, r_root), (-12.0, r_out), (12.0, r_out), (15.0, r_root)):
            t = math.radians(a + da)
            pts.append((cx + rr*math.cos(t), cy + rr*math.sin(t)))
        md.polygon(pts, fill=255)
        # 齿顶圆角
        for da in (-12.0, 12.0):
            t = math.radians(a + da)
            px_, py_ = cx + r_out*math.cos(t), cy + r_out*math.sin(t)
            r = S*0.024
            md.ellipse([px_-r, py_-r, px_+r, py_+r], fill=255)
    md.ellipse([cx-r_root, cy-r_root, cx+r_root, cy+r_root], fill=255)
    # 中心孔
    rh = S*0.102
    md.ellipse([cx-rh, cy-rh, cx+rh, cy+rh], fill=0)
    # 阴影层（向右下偏移，增强立体感）
    shadow = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    off = int(S*0.018)
    sh = mask.transform((S, S), Image.AFFINE, (1, 0, -off, 0, 1, -off), resample=Image.BICUBIC)
    shadow.putalpha(sh.point(lambda v: int(v*0.45)))
    shadow = Image.composite(Image.new('RGBA', (S, S), (0, 8, 16, 255)), Image.new('RGBA', (S, S), (0,0,0,0)), sh.point(lambda v: int(v*0.55)))
    img.alpha_composite(shadow)
    # 齿轮主体渐变
    body = grad_fill(mask, (236, 252, 255), (38, 166, 208), angle=50)
    img.alpha_composite(body)
    # 内圈高光边（左上亮弧）+ 内圈暗线
    bevel = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    bd = ImageDraw.Draw(bevel)
    bd.ellipse([cx-r_root*0.80, cy-r_root*0.80, cx+r_root*0.80, cy+r_root*0.80],
               outline=(255, 255, 255, 90), width=max(2, int(S*0.016)))
    bd.arc([cx-r_root*1.06, cy-r_root*1.06, cx+r_root*1.06, cy+r_root*1.06], 185, 285,
           fill=(255, 255, 255, 150), width=max(2, int(S*0.014)))
    # 裁到齿轮轮廓
    body_a = body.split()[3]
    tmp = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    tmp.paste(bevel, (0, 0), body_a)
    img.alpha_composite(tmp)
    # 中心孔内高光环
    ring = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(ring).ellipse([cx-rh*1.22, cy-rh*1.22, cx+rh*1.22, cy+rh*1.22],
                                 outline=(10, 34, 52, 235), width=max(2, int(S*0.018)))
    img.alpha_composite(ring)
    return img

def write_ico(path, frames):
    blobs = []
    for im in frames:
        w, h = im.size
        im = im.convert('RGBA')
        px = im.load()
        xor = bytearray()
        for y in range(h-1, -1, -1):
            for x in range(w):
                r, g, b, a = px[x, y]
                if a == 0:
                    xor += b'\x00\x00\x00\x00'
                else:
                    xor += bytes((b, g, r, a))
        rb = ((w + 31) // 32) * 4
        andm = bytearray(rb * h)
        for y in range(h):
            yy = h - 1 - y
            for x in range(w):
                if px[x, y][3] < 96:
                    andm[yy*rb + (x >> 3)] |= (0x80 >> (x & 7))
        bmpih = struct.pack('<IiiHHIIiiII', 40, w, h*2, 1, 32, 0, len(xor)+len(andm), 0, 0, 0, 0)
        blobs.append(bmpih + bytes(xor) + bytes(andm))
    header = struct.pack('<HHH', 0, 1, len(frames))
    off = 6 + 16 * len(frames)
    dirs = b''
    for im, blob in zip(frames, blobs):
        w, h = im.size
        dirs += struct.pack('<BBBBHHII', w if w < 256 else 0, h if h < 256 else 0, 0, 0, 1, 32, len(blob), off)
        off += len(blob)
    with open(path, 'wb') as f:
        f.write(header + dirs + b''.join(blobs))

def save_preview(frames, path, bg=(30, 34, 40, 255)):
    # 顶部：256 放大；底部：实际像素尺寸 1:1
    pad = 16
    W = 256*2 + pad*3
    H = pad + 256 + pad + 64 + pad
    canvas = Image.new('RGBA', (W, H), bg)
    x = pad
    for im in frames[-2:]:
        canvas.alpha_composite(im.resize((256, 256), Image.LANCZOS), (x, pad))
        x += 256 + pad
    x = pad
    for im in frames:
        canvas.alpha_composite(im, (x, pad*2 + 256))
        x += im.size[0] + pad
    canvas.save(path)

SIZES = [16, 24, 32, 48, 64]
for name, fn in (('gps', draw_gps_icon), ('box', draw_box_icon)):
    master = fn()
    master.save('/home/user/xfer/icons/master_%s.png' % name)
    frames = []
    for s in SIZES:
        im = master.resize((s, s), Image.LANCZOS)
        if s <= 32:
            # 小尺寸加强对比与亮度，保证任务栏/桌面清晰
            im = im.filter(ImageFilter.UnsharpMask(radius=0.7, percent=90, threshold=1))
        frames.append(im)
    write_ico('/home/user/xfer/icons/%s.ico' % name, frames)
    save_preview(frames, '/home/user/xfer/icons/preview_%s.png' % name)
    print(name, 'ok', [f.size for f in frames])
g = Image.open('/home/user/xfer/icons/preview_gps.png'); b = Image.open('/home/user/xfer/icons/preview_box.png')
allp = Image.new('RGBA', (g.width, g.height + b.height), (30, 34, 40, 255))
allp.alpha_composite(g, (0, 0)); allp.alpha_composite(b, (0, g.height))
allp.save('/home/user/xfer/icons/preview_all.png')
print('previews saved')
