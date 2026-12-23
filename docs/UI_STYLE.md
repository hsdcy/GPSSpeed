# 双端视觉规范（Android / WinCE）

本文件是主界面与设置中心的跨端视觉基线：**功能可以保留平台特点，形态、尺寸、布局层级与配色必须一致**。
Android（`MainView.java` / `EntryView.java`）、WinCE（`ui.c` / `设置入口_main.c`）与离线预览（`android/tools/render_preview.py`、`render_settings_portrait.py`）三处同步维护，并由 `tools/check_consistency.py` 守护。

## 1. 配色 Token

| Token | 值 | 用途 |
|---|---|---|
| `C_BG` | `#050B15` | 设置页底色 |
| `C_ROW` | `#091321` | 列表 / 数据行 |
| `C_BTNHI` | `#112A40` | 选中 / 高亮行 |
| `C_FRAME` / `C_FRAME_D` | `#2A5478` / `#1A3046` | 卡片边框 / 弱分隔 |
| `C_ACCENT` | `#00C8DB` | 主强调色（图标、按钮边框、选中态） |
| `C_GREEN` | `#48D080` | 统计 / 成功 |
| `C_YEL` | `#F4CA40` | 文件 / 注意 |
| `C_TEXT` / `C_SUB` / `C_LABEL` | `#E8F0F8` / `#96B0D6` / `#547EA2` | 主文字 / 次文字 / 标签 |

主界面 10 套皮肤配色由 `SKIN_ACCENT` / `SKIN_LABEL_COL` / `SKIN_STAT_COL` 等表定义，Android 与 WinCE 表值逐项一致。

## 2. 胶囊玻璃按钮

- 形状：真胶囊，**圆角 = 高度的一半**（主界面顶栏设置 / 退出、换肤胶囊；设置页返回 / 刷新 / 搜索、操作按钮、文件芯片、开关）。
- 质感：外圈柔光（4.5px / α26）+ 半透明主题填充（α34）+ 主边框（1.2px / α205）+ 内描边（0.8px / α62，内缩 3.5）+ 顶部高光（0.8px / α92）。
- 禁用态：低饱和灰蓝（填充 α22 / 边框 α110）。
- 尺寸：顶栏功能按钮 44×36（主界面 `btnW+6 × btnH-2`），设置页顶栏返回 / 刷新 44×36；换肤胶囊 144×30。
- 实现：Android `MainView.drawGlassFrame` / `EntryView.drawGlassCapsule`；WinCE `DrawTopBadge` / `AA_StrokeRoundRect…`；WinCE 设置程序 `DrawGlassPill`（纯整数定点距离场，ARMv4T 无 FPU 也能保持约 1 秒切页）。

## 3. 主界面模块顺序与布局

- 优先级（自 1 到 5）：**时间 → 皮肤 → 卫星信号 → 海拔高度 → 经纬度**。
- Android 竖屏：顶栏日期/功能入口 → 车速主卡片 + 统计 → 大罗盘 → 底部综合面板（时间 / 皮肤 / 卫星信号 / 海拔 / 经纬度，五行顺序固定）。
- Android 横屏与 WinCE 800×480 三栏：右列 时间 → 罗盘 → 皮肤；左列 卫星信号 → 地球 → 海拔；底部经纬度分段居中（细竖线分隔）。WinCE 为固定横屏，没有罗盘下方的竖排五行面板，但列内相对顺序与优先级一致。

## 4. 主界面图标与细节

| 元素 | 规范 | Android | WinCE |
|---|---|---|---|
| 卫星信号图标 | 圆角卫星主体 + 左右太阳翼（带栅格）+ 顶部天线 | `MainView.drawSatModuleIcon` | `DrawRowSatIcon` |
| 顶栏设置按钮 | 中空圆环 + 8 个梯形齿 | `drawGearIcon` | `DrawGearIcon` |
| 顶栏退出按钮 | 缺口圆环 + 竖线，圆弧 38°–322° | `drawPowerIcon` | `DrawPowerIcon` |
| 罗盘指针 | 细尾针 + 缺口箭头 + 中轴高光，无定位时灰蓝 | `drawCompass` | `DrawCompass` |
| 底部经纬度 | 两段各自居中，间距 28，低亮细竖线（1px / α95） | `composeMain` | `ComposeMain` |

## 5. 设置中心图标（设置首页 8 项）

双端同一套几何（`EntryView.icon*`、WinCE `Icon*`、离线预览 `draw_icon`）：

| 图标 | 几何 | 颜色 |
|---|---|---|
| 统计设置 | 圆环 R23 + 指针 + 中心点 + 底部双刻度 | `C_GREEN` |
| GNSS 检测 | 4 根递增圆角信号柱（宽 9 / 间隔 3 / 高 10·19·28·37） | `C_ACCENT` |
| 高级设置 | 三条滑杆（间隔 14）+ 圆点 | `C_ACCENT` |
| 文件管理 | 实心圆角文件夹（52×32, r5）+ 左上标签（22×14, r4） | `C_YEL` |
| 硬件信息 | 圆角芯片外框（40×40, r6）+ 内方框（16×16）+ 四边各 5 根引脚 | `C_ACCENT` |
| 关于详情 | 圆环 R24 + 圆点 + 竖线 info「i」 | `C_ACCENT` |
| 平台专有 | WinCE 桌面 / 退出设置 | `C_ACCENT` / `C_SUB` |

- 设置首页卡片不使用图标外框容器，图标直接落在卡片上（与 Android 一致）；卡片圆角 14。
- 文件管理列表：文件夹为 20×15 实心圆角图标 + 左上标签；文件为 16×19 文档框 + 两行内容线；行圆角 10。

## 6. 平台差异（允许保留）

- WinCE 无 WiFi / SIM 检测，设置首页末两行为「WinCE 桌面 / 退出设置」；Android 为「WiFi 检测 / SIM 卡检测」。
- WinCE GNSS 检测带串口 / 波特率检测；Android 走系统定位服务。
- 字体：Android 使用内置思源黑体字库；WinCE 使用同源字模烘焙的抗锯齿字库（`font.dat` / `entry_font.dat`）。

## 7. 维护约定

- 改图标 / 配色 / 尺寸时，**同时改** Java、WinCE C、预览脚本三处，并更新本文件。
- 新增 / 修改版本时更新 `CHANGELOG.md` 与 `CHANGELOG.en.md`：每个版本只保留 2–3 条主要改变，单条尽量不超过 120 字。
- 运行 `python3 tools/check_consistency.py` 与 `cd android/tools && python3 check_layout.py` 作为提交前门禁。
