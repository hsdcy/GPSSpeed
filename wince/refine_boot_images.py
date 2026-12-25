# -*- coding: utf-8 -*-
"""WinCE 开机画面精修 2.0（从原版 10 套 boot*.bmp 重建统一的文字版式）。

原版 10 套开机图由历史脚本一次性生成、源目录已不在仓库内；脚本用图像修复去掉
旧标题/副标题/胶囊，再按统一的底部品牌信息区重新排版：

  * 标题 GPSSpeed：Liberation Sans Bold 50px（与原版字宽 256px 一致），墨迹顶 322、底 368；
  * 副标题 GPS 测速 · WinCE 车机版：Noto Sans CJK Medium 20px，墨迹顶 384；两侧分隔线
    对齐副标题视觉中心（394），按文字宽度自适应留白；
  * 版本信息 WinCE 6.0：去掉旧版独立胶囊外框，改为低一档的轻量说明文字（82% 不透明度），
    位于 431..442，底部安全留白约 38px；三级间距分别为 16px / 26px，层级更清晰；
  * 霓虹红(3) / 萤火绿(5) 保留文字区柔和暗角安全垫（背景压暗约 22%，文字重新绘制保持清晰）；
  * 仅输出 8 套启用皮肤对应的 boot1/3/4/5/6/7/9/10.bmp（移除极光青 2 / 玫瑰粉 8）。

用法：python3 wince/refine_boot_images.py <旧版 boot 源目录> <输出目录> [--png]
依赖：Pillow、numpy、opencv-python（cv2）、Noto Sans CJK 与 Liberation Sans 字体。
"""
import os
import sys
import numpy as np
import cv2
from PIL import Image, ImageDraw, ImageFont

ACTIVE = [1, 3, 4, 5, 6, 7, 9, 10]
W, H = 800, 480
CX = W // 2

# 版式坐标（墨迹包围盒，不是字体行框）
TITLE_TOP = 322
SUB_TOP = 384
VER_TOP = 431

FONT_TITLE = ('/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf', 0, 50)
FONT_SUB_BOLD = ('/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc', 2, 19)
FONT_SUB_MED = ('/usr/share/fonts/opentype/noto/NotoSansCJK-Medium.ttc', 2, 20)
FONT_SUB_REG = ('/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc', 2, 20)
FONT_VER = ('/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf', 0, 15)

TITLE_TEXT = 'GPSSpeed'
SUB_TEXT = 'GPS 测速 · WinCE 车机版'
VER_TEXT = 'WinCE 6.0'


def load_font(spec):
    for path, idx, size in spec if isinstance(spec, list) else [spec]:
        try:
            return ImageFont.truetype(path, size, index=idx)
        except Exception:
            continue
    raise RuntimeError('missing font: %r' % (spec,))


def smoothstep(t):
    t = np.clip(t, 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def smooth_fill(rgb, mask, sigma=26.0):
    """归一化卷积平滑填补：适合浅色/渐变底图，避免 Telea 把旧字边缘拉成灰雾。"""
    m = (mask > 0).astype(np.float32)
    keep = 1.0 - m
    num = cv2.GaussianBlur(rgb.astype(np.float32) * keep[..., None], (0, 0), sigma)
    den = cv2.GaussianBlur(keep, (0, 0), sigma)[..., None]
    fill = num / np.maximum(den, 1e-4)
    # 距边界太远时 den 过小，用更大尺度兜底
    num2 = cv2.GaussianBlur(rgb.astype(np.float32) * keep[..., None], (0, 0), sigma * 2.2)
    den2 = cv2.GaussianBlur(keep, (0, 0), sigma * 2.2)[..., None]
    fill2 = num2 / np.maximum(den2, 1e-4)
    w = np.clip(den / 0.12, 0.0, 1.0)
    fill = fill * w + fill2 * (1.0 - w)
    out = rgb.astype(np.float32) * (1.0 - m[..., None]) + fill * m[..., None]
    return out


def remove_old_text(a, idx):
    """移除旧版文字 / 分隔线 / 胶囊，只保留底图：暗色用 Telea，浅色用归一化卷积平滑填补。"""
    rgb = a.astype(np.uint8)
    lum = rgb.astype(np.float32).mean(axis=2)
    blur = cv2.GaussianBlur(lum, (0, 0), 10)
    diff = lum - blur
    mask = np.zeros(lum.shape, np.uint8)
    dark_theme = idx not in (9, 10)
    if dark_theme:
        for x0, y0, x1, y1, thr in ((250, 330, 550, 392, 9.0), (140, 381, 660, 413, 7.0)):
            d = diff[y0:y1, x0:x1]
            mask[y0:y1, x0:x1] |= ((d > thr).astype(np.uint8) * 255)
    else:
        # 浅色主题：文字与分隔线为深色，直接用亮度阈值抓取（含抗锯齿边缘）
        for x0, y0, x1, y1, thr in ((250, 330, 550, 392, 218.0), (140, 381, 660, 413, 216.0)):
            d = lum[y0:y1, x0:x1]
            mask[y0:y1, x0:x1] |= ((d < thr).astype(np.uint8) * 255)
    # 旧胶囊：整块移除（含底色与外框）
    cv2.rectangle(mask, (320, 416), (480, 474), 255, -1)
    mask = cv2.dilate(mask, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (5, 5)), iterations=1)
    if dark_theme:
        bgr = cv2.cvtColor(rgb, cv2.COLOR_RGB2BGR)
        fixed = cv2.inpaint(bgr, mask, 8, cv2.INPAINT_TELEA)
        return cv2.cvtColor(fixed, cv2.COLOR_BGR2RGB).astype(np.float32)
    return smooth_fill(rgb.astype(np.float32), mask, sigma=26.0)


def apply_scrim(a):
    """信息较密的霓虹红 / 萤火绿：文字区柔和暗角安全垫（纯背景，无亮字保护需求）。"""
    Hh, Ww = a.shape[:2]
    xs = np.arange(Ww, dtype=np.float32)[None, :]
    ys = np.arange(Hh, dtype=np.float32)[:, None]
    ax1 = smoothstep((xs - 70.0) / 80.0) * smoothstep((730.0 - xs) / 80.0)
    ay1 = smoothstep((ys - 292.0) / 55.0)
    alpha = 0.22 * ax1 * ay1
    return np.clip(a * (1.0 - alpha[..., None]), 0, 255)


def sample_colors(a, idx):
    """从原版图采样本主题文字 / 分隔线 / 标题颜色，保证 8 套色调一致。"""
    lum = a.mean(axis=2)
    dark = idx not in (9, 10)

    def pick(region, frac):
        reg = region.reshape(-1, 3)
        rl = reg.mean(axis=1)
        if dark:
            sel = reg[rl >= np.percentile(rl, frac)]          # 暗色主题取最亮文字像素
        else:
            sel = reg[rl <= np.percentile(rl, 100 - frac)]    # 浅色主题取最暗文字像素
        return tuple(int(v) for v in np.median(sel, axis=0))

    title = pick(a[340:380, 270:528], 93)
    line = pick(a[391:394, 160:640], 90)
    return title, line


def draw_centered(draw, cx, ink_top, text, font, fill):
    bb = font.getbbox(text)
    x = cx - (bb[2] - bb[0]) / 2.0 - bb[0]
    y = ink_top - bb[1]
    draw.text((x, y), text, font=font, fill=fill)
    return bb[2] - bb[0]


def rebuild(a, idx):
    title_col, sub_col = sample_colors(a, idx)
    bg = remove_old_text(a, idx)
    if idx in (3, 5):
        bg = apply_scrim(bg)
    base = Image.fromarray(np.clip(bg + 0.5, 0, 255).astype(np.uint8), 'RGB').convert('RGBA')

    # 1) 标题
    ft_title = load_font(FONT_TITLE)
    ov = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(ov)
    draw_centered(d, CX, TITLE_TOP, TITLE_TEXT, ft_title, title_col + (255,))
    base = Image.alpha_composite(base, ov)

    # 2) 副标题 + 两侧自适应分隔线
    ft_sub = load_font([FONT_SUB_MED, FONT_SUB_BOLD, FONT_SUB_REG])
    ov = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(ov)
    sub_w = draw_centered(d, CX, SUB_TOP, SUB_TEXT, ft_sub, sub_col + (255,))
    line_y = SUB_TOP + 10
    gap = 34
    line_w = max(1, int(round(1.2)))
    x_in_l = int(round(CX - sub_w / 2.0 - gap))
    x_in_r = int(round(CX + sub_w / 2.0 + gap))
    d.line([(150, line_y), (x_in_l, line_y)], fill=sub_col + (235,), width=line_w)
    d.line([(x_in_r, line_y), (W - 150, line_y)], fill=sub_col + (235,), width=line_w)
    base = Image.alpha_composite(base, ov)

    # 3) 版本说明：轻量纯文字（去掉旧胶囊外框），字距 +1.5px，82% 不透明度
    ft_ver = load_font(FONT_VER)
    track = 1.5
    widths = [ft_ver.getlength(ch) for ch in VER_TEXT]
    total_w = sum(widths) + track * (len(VER_TEXT) - 1)
    ov = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(ov)
    bb_all = ft_ver.getbbox(VER_TEXT)
    x = CX - total_w / 2.0
    y = VER_TOP - bb_all[1]
    for ch, cw in zip(VER_TEXT, widths):
        d.text((x, y), ch, font=ft_ver, fill=sub_col + (210,))
        x += cw + track
    base = Image.alpha_composite(base, ov)
    return base.convert('RGB')


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 1
    src_dir, out_dir = sys.argv[1], sys.argv[2]
    os.makedirs(out_dir, exist_ok=True)
    for idx in ACTIVE:
        p = os.path.join(src_dir, 'boot%d.bmp' % idx)
        im = Image.open(p).convert('RGB')
        arr = np.asarray(im, dtype=np.float32)
        out = rebuild(arr, idx)
        out.save(os.path.join(out_dir, 'boot%d.bmp' % idx), 'BMP')
        if '--png' in sys.argv:
            out.save(os.path.join(out_dir, 'boot%d.png' % idx))
        print('boot%d' % idx, out.size)
    return 0


if __name__ == '__main__':
    sys.exit(main())