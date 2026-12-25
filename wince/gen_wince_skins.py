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
输出 8 套启用皮肤 skin1/3/4/5/6/7/9/10.bmp（800×480，24bit），--png 另存同名 png 预览。
"""
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "android", "tools"))

import gen_responsive_skins as G          # noqa: E402
import render_preview as RP               # noqa: E402

STAT_LABELS = ["最高时速", "平均时速", "本次里程", "行驶时间"]


def gen_skin(sk):
    """按 Android legacy 800×480 画布生成第 sk（0 基旧索引，启用 0,2,3,4,5,6,8,9）套 WinCE 主界面皮肤。"""
    L = dict(RP.LAYOUTS["legacy"])
    img = G.render_skin(sk, 800, 480, "legacy").convert("RGBA")
    cv = RP.Canvas(800, 480, 800, 480)
    cv.im = img

    # 地球：与 Android legacy 同尺寸、同位置（earthX=20, earthY=130, earthSize=218）；
    # 8 套统一轻度去饱和/压暗（暖/紫/暖白另加主题色柔光），并统一绘制主题色外晕 + 1.4px 边缘光
    ew = int(round(L["earthSize"] * cv.S))
    earth = RP.earth_for_skin(sk, ew)
    if earth is not None:
        ex, ey = cv.x(L["earthX"]), cv.x(L["earthY"])
        acc = RP.SKIN_ACCENT[sk]
        ecx, ecy = ex + ew / 2.0, ey + ew / 2.0
        rad = ew * RP.EARTH_GLOBE_RATIO
        halo = ew * 0.05
        ov = RP.Image.new("RGBA", cv.im.size, (0, 0, 0, 0))
        od = RP.ImageDraw.Draw(ov)
        od.ellipse([ecx - rad - halo, ecy - rad - halo, ecx + rad + halo, ecy + rad + halo], fill=acc + (20,))
        od.ellipse([ecx - rad, ecy - rad, ecx + rad, ecy + rad], outline=acc + (92,),
                   width=max(1, int(round(1.4 * cv.S))))
        cv.im = RP.Image.alpha_composite(cv.im, ov)
        cv.dr = RP.ImageDraw.Draw(cv.im)
        cv.im.alpha_composite(earth, (ex, ey))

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
    for sk in G.SKIN_ACTIVE:
        im = gen_skin(sk)
        sid = sk + 1
        im.save(os.path.join(out_dir, "skin%d.bmp" % sid), "BMP")
        if "--png" in sys.argv:
            im.save(os.path.join(out_dir, "skin%d.png" % sid))
        print("skin%d" % sid, im.size)
    return 0


if __name__ == "__main__":
    sys.exit(main())