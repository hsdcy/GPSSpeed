# -*- coding: utf-8 -*-
"""WinCE 800×480 主界面皮肤生成器（与 Android legacy 画布同源）。

复用 android/tools 下的皮肤渲染器 (gen_responsive_skins) 与字体 / 图标绘制
(render_preview)，让 WinCE 的 skin1..10.bmp 与 Android 800×480 legacy 画布
使用同一套几何与配色：

  * 静态底图：三栏玻璃面板、分隔线、统计内板、罗盘底（无轨道刻度环）
  * 地球：earth.png，218 px，位于 (20,130)（占左栏 76% 分隔带）
  * 静态文字 / 图标：SPEED、KM/H、四行统计图标 + 标签 + 单位

运行时 ui.c 只绘制动态内容（时速大字、统计数值、时间 / 时辰、经纬度、
罗盘指针与方位文字、皮肤名胶囊、顶栏徽章），坐标与 Android legacy 一致。

用法：
    python3 wince/gen_wince_skins.py <out_dir> [--png]
输出 skin1.bmp .. skin10.bmp（800×480，24bit），--png 另存同名 png 预览。
"""
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "android", "tools"))

import gen_responsive_skins as G          # noqa: E402
import render_preview as RP               # noqa: E402

STAT_LABELS = ["最高时速", "平均时速", "本次里程", "行驶时间"]


def gen_skin(sk):
    """按 Android legacy 800×480 画布生成第 sk（0-9）套 WinCE 主界面皮肤。"""
    L = dict(RP.LAYOUTS["legacy"])
    img = G.render_skin(sk, 800, 480, "legacy").convert("RGBA")
    cv = RP.Canvas(800, 480, 800, 480)
    cv.im = img

    # 地球：与 Android legacy 同尺寸、同位置（earthX=20, earthY=130, earthSize=218）
    earth = RP.load_earth()
    if earth is not None:
        ew = int(round(L["earthSize"] * cv.S))
        cv.im.alpha_composite(earth.resize((ew, ew), RP.Image.BICUBIC),
                              (cv.x(L["earthX"]), cv.x(L["earthY"])))

    accent = RP.SKIN_ACCENT[sk]
    # 速度卡标题
    cv.draw_centered("font.dat", 8, "S P E E D", L["speedCenterX"], L["speedTitleY"], accent)
    cv.draw_centered("font.dat", 4, "KM/H", L["speedCenterX"], L["speedUnitY"], accent)
    # 统计四行：图标 + 标签（统一字号）+ 单位（固定列）
    rows = L["statRows"]
    for i in range(4):
        RP.draw_stat_icon(cv, i, L["statLabelX"] - 20, rows[i], accent)
        cv.draw_left("font.dat", 3, STAT_LABELS[i], L["statLabelX"], rows[i], accent)
    stat_unit_x = L["statUnitX"] - 46
    cv.draw_left("font.dat", 8, "KM/H", stat_unit_x, rows[0], accent)
    cv.draw_left("font.dat", 8, "KM/H", stat_unit_x, rows[1], accent)
    cv.draw_left("font.dat", 8, "KM", stat_unit_x, rows[2], accent)
    cv.draw_left("font.dat", 4, "时:分", stat_unit_x, rows[3], accent)

    return cv.im.convert("RGB")


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 1
    out_dir = sys.argv[1]
    os.makedirs(out_dir, exist_ok=True)
    for sk in range(10):
        im = gen_skin(sk)
        im.save(os.path.join(out_dir, "skin%d.bmp" % (sk + 1)), "BMP")
        if "--png" in sys.argv:
            im.save(os.path.join(out_dir, "skin%d.png" % (sk + 1)))
        print("skin%d" % (sk + 1), im.size)
    return 0


if __name__ == "__main__":
    sys.exit(main())