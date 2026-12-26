# GPS测速

简体中文 | [English](README_EN.md)

面向 Android 手机（16:9–21:9，横竖屏主界面）、安卓车机（16:9 / 8:3 / 5:3）与 WinCE 6.0 车机的离线 GPS 数字测速仪表盘。

Android 端以高对比 HUD 为设计语言：大字七段时速配幽灵前导位、主界面与设置页全部按钮统一的胶囊玻璃形态（圆角 = 高度的一半）、8 套主题与 136 张响应式背景；竖屏罗盘居中放大、横屏三栏仪表布局。WinCE 6.0 版以 800×480 为设计画布（更高分辨率等比缩放居中），沿用同一套三栏信息层级、主题配色与胶囊玻璃按钮，图标几何与 Android 对齐，底图与 Android legacy 画布同源生成。Android 原生 Java 与 WinCE 原生 C（GDI）全程离线运行；前台常亮不息屏，设置入口点击防抖、文件管理 / 文本查看 / 硬件信息支持滑动翻页，不收集、不上传任何用户信息。Android 设置页随方向自适应（竖屏单列布局）；16:10 / 4:3 平板不在适配范围。

**版本**：v2.3.3　·　**平台**：Android 6.0+ / WinCE 6.0（ARMv4T 及以上）　·　**许可**：MIT License

[项目主页](https://hsdcy.github.io/GPSSpeed/)　·　[下载最新版本](https://github.com/hsdcy/GPSSpeed/releases/latest)　·　[更新日志页面](https://hsdcy.github.io/GPSSpeed/changelog.html)　·　[GitHub 仓库](https://github.com/hsdcy/GPSSpeed)

[![Release](https://img.shields.io/github/v/release/hsdcy/GPSSpeed?style=flat-square&color=22c8f0&label=release)](https://github.com/hsdcy/GPSSpeed/releases/latest)
[![Downloads](https://img.shields.io/endpoint?url=https%3A%2F%2Fhsdcy.github.io%2FGPSSpeed%2Fdata%2Fbadge-downloads.json)](https://hsdcy.github.io/GPSSpeed/#stats)
[![Visitors](https://img.shields.io/endpoint?url=https%3A%2F%2Fhsdcy.github.io%2FGPSSpeed%2Fdata%2Fbadge-visitors.json)](https://hsdcy.github.io/GPSSpeed/)
[![Platform](https://img.shields.io/badge/platform-Android%206%E2%80%9317%20%C2%B7%20WinCE%206.0-0ea5e9?style=flat-square)](#平台与规格)
[![License](https://img.shields.io/github/license/hsdcy/GPSSpeed?style=flat-square&color=3ee0a0)](LICENSE)

> 项目主页提供完整界面预览、**中英双语页面（可手动切换）**、**访客与下载统计**（含国家/地区分布，不保存原始 IP）及在线更新日志：[hsdcy.github.io/GPSSpeed](https://hsdcy.github.io/GPSSpeed/)。

---

## 功能概览

### 实时测速仪表盘
- 七段数字实时时速，固定位宽与低对比幽灵位占位，前导零不抢占主读数
- 16 方位电子罗盘，支持中文方位读数与航向指示；中心显示精确航向角度（细节见下方“罗盘与航向”）；无定位时显示 `-- / ---°` 占位，不伪造“正北”航向
- 卫星信号数量与定位状态（已定位时显示参与定位星数）、实时海拔高度；均以自然数字显示（无前导幽灵零），海拔数值在 `m` 左侧固定间距右对齐，`m` 右缘与“已定位”右缘对齐
- 最高时速、平均时速、累计里程、行驶时间四项行车统计：全平台统一自然数字、数值右对齐与单位固定列，行驶时间显示为 `00:09 时:分`，无有效数据时显示 `--`
- 日期、农历、节气、星座、秒级时间与十二时辰、实时经纬度
- 主界面时速区域长按 1.2 秒清零本次统计，避免行车误触；累计统计与上次行程默认跨断电/重启保留，本次行程在重启后自动归档为「上次行程」，GPS 丢失期间冻结里程与计时；如需每次开机全部清零，可在 Android「设置 → 统计设置」开启“断电/重启清零全部统计（默认关）”，或 WinCE `config.ini` 设 `stats_clear_on_boot=1`
- 默认不叠加速度补偿，显示时速、最高、里程与均速统一采用真实 GPS 速度（WinCE 保留可选手动校准）

### 主题与视觉界面
- 统一品牌图标：深海军蓝底 + 青色速度弧 + 白色指针 + 绿色 GPS 定位点，Android 自适应图标含单色主题层
- 8 套主题皮肤：星夜蓝、霓虹红、琥珀橙、萤火绿、暮光紫、月光银、晴空蓝、暖阳白（旧版极光青自动迁移为星夜蓝、旧版玫瑰粉自动迁移为霓虹红）
- Android 端内置 136 张响应式主题背景（17 组分辨率规格 × 8 套皮肤，对应 15 种响应式画布，含 5:3 兜底画布 legacy），覆盖 16:9 / 18:9 / 19:9 / 19.5:9 / 20:9 / 21:9 横屏与竖屏
- 屏幕安全区适配：Android 主界面横竖屏与设置页（设置页随方向自适应）通过 `WindowInsets` / `DisplayCutout` 避让挖孔、刘海、系统栏、手势区与大 R 角，并保留最小边距；荣耀 Magic9 1236×2664 竖屏下日期避开前摄挖孔，整体等比缩小约 91%（6 种竖屏比例 × 8 套主题同步重制 48 张背景）
- 主界面功能入口：取消底栏条，设置 / 退出移至顶栏左右胶囊玻璃按钮（圆角 = 高度的一半），与右下换肤胶囊共用同一套底框（外圈柔光 + 半透明主题填充 + 双描边 + 顶部高光），图标按按钮高度收敛到 0.60h 并上下等距居中（Android 竖屏 54×46、手机横屏 44×36、16:9 车机与 1024×600 48×40；WinCE 44×36），视觉面积更大并避开底部手势区；Android 经纬度并入扩展后的底部面板并去除两侧装饰线
- 主界面主题胶囊按钮（横屏右下角、竖屏时间模块下方居中），点击循环切换皮肤并自动记忆
- **统一胶囊玻璃按钮**：主界面（设置 / 退出 / 换肤）与设置入口全部页面（含统计设置、GNSS 检测、NMEA 日志、卫星状态、高级设置、文件管理、硬件信息、WiFi / SIM 检测、关于详情等所有子页）内的所有按钮——顶栏返回 / 刷新 / 搜索、操作按钮、文件芯片与开关——统一为胶囊形态（圆角 = 高度的一半）+ 玻璃质感（外圈柔光 + 半透明主题填充 + 双层描边 + 顶部高光），禁用态为低饱和灰蓝；Android 与 WinCE 双端同款
- **双端视觉统一**：主界面卫星信号 / 顶栏齿轮 / 罗盘指针 / 底部经纬度分隔线，以及设置首页 8 图标、文件列表图标在 Android 与 WinCE 采用同一套几何与配色（详见 [docs/UI_STYLE.md](docs/UI_STYLE.md)）；模块优先级统一为 时间 → 皮肤 → 卫星信号 → 海拔高度 → 经纬度（WinCE 固定 800×480 横屏按列内相对顺序对齐）
- **罗盘与航向**：16 方位罗盘中心显示方位文字 + 精确角度（`015°`，前导 0 幽灵位；无定位 `--` / `---°`）；行驶中航向低通滤波、16 方位切换 ±3° 滞回，低于 3km/h 保持上一有效航向，解决原地抖动；外圈主题外晕 + 1.2px 边缘光，45°/90° 主刻度加长加粗、15° 普通刻度降透明，指针加 1px 暗色描边；无定位整圈压暗 15%，双端静态无新增动画重绘
- 横屏与车机版采用高清静态地球图，在卫星信号 / 海拔高度两条分隔线之间居中放大（可见球体约占分隔带 76%，去掉轨道装饰环）；8 套皮肤统一轻度去饱和 / 压暗与主题色外晕 + 1.4px 边缘光，定位后按经纬度在地球上绘制当前位置标记（无定位压暗约 15%），Android 定位后带轻微呼吸外晕、WinCE 静态显示；Android 竖屏移除地球，仅保留居中放大的 16 方位罗盘
- 结构线统一为 1.0 画布像素线宽与主题融合色；主时速保持纯白，统计数值使用低一档的柔和冷白（浅色主题为墨蓝）；删除顶栏贯穿细线、地球轨道环 / 星轨弧线与速度统计内板间多余分隔线；地球上下、罗盘上下四个小模块（卫星信号 / 海拔高度 / 时间 / 皮肤名）上下带等高、内容居中；竖屏车速数码管 80×96 与统计内板间距约 18 个设计单位
- WinCE `config.ini` 支持 `screen_margin=0..60` 屏幕安全边距，适配大 R 角玻璃/过扫描屏
- 卫星信号与海拔高度标签左对齐；卫星数量与海拔自然数字无幽灵前导零，海拔单位 `m` 与“已定位”同字重、同基线并右缘对齐
- 右侧时间分隔线与卫星信号分隔线同高，时间与十二时辰模块垂直居中

### GNSS 与 NMEA
- 完整解析 NMEA0183：GGA、RMC、VTG、GSV、GSA、ZDA
- 卫星状态页（实时搜星柱状图、星座频段表）、信噪比显示与原始 NMEA 日志

### 设置与车载诊断
- Android 8 项：统计设置、GNSS 检测、高级设置、文件管理、硬件信息、WiFi 检测、SIM 卡检测、关于详情（按使用频率 + 语义成对排序）
- WinCE 8 项：统计设置、GNSS 检测、高级设置、文件管理、硬件信息、关于详情、WinCE 桌面、退出设置；另提供处理器性能排行
- 关于页展示版本、平台、主题、核心功能、隐私说明与仓库地址（Android 另展示应用包名，WinCE 另展示硬件性能说明）；Android 横竖屏展示同一套完整事实，竖屏长文本自动折成两行
- Android 高级设置副标题与实际 6 项卡片一致（超速 · 滤波 · 校准 · 显示 · 语言；单位/显示模式/语言为 Android 特有），WinCE 为“超速 · 滤波 · 校准 · 主题”

### 数据可靠性与隐私
- 行车统计定时落盘（运动时每 5 秒、静止时每 15 秒，数据无变化直接跳过不写盘），Android 使用 `stats.dat` / `stats.bak` 双槽原地覆写，WinCE 主程序与设置程序均使用双槽原地覆写 + FNV-1a 校验，任一时刻保留有效槽；累计统计默认跨断电/重启保留，本次行程重启后自动归档，`stats_clear_on_boot=1` 可恢复旧的全清零行为
- Android 端未申请 `INTERNET` 权限；定位、WiFi、SIM 信息仅在本机展示，不读取 IMEI、IMSI、短信或通讯录。SIM 检测所需的 `READ_PHONE_STATE` 权限只用于读取 SIM 状态、运营商、网络制式与信号强度，拒绝授权时页面降级显示可读信息
- WinCE 端配置、统计与日志均采用程序同目录相对路径读写，不依赖固定盘符
- WinCE 端增加 NMEA 数据看门狗与串口错误分级：区分“端口错误”和“无数据”，支持 800×480 设计画布在更高分辨率屏幕等比缩放居中

---

## 平台与规格

| 项目 | Android 安卓版 | WinCE 车机版 |
| --- | --- | --- |
| 系统要求 | Android 6.0–17（minSdk 23 / targetSdk 36） | WinCE 6.0 |
| 处理器基线 | ARM / 主流 Android 设备 | ARMv4T，兼容 ARMv4T–ARMv7 |
| 分辨率适配 | 手机 16:9–21:9 横竖屏（含 720p、1080p、1.5K、2K），车机 1920×1080、1920×720、1024×600；主界面随重力感应横竖屏，设置页随方向自适应（竖屏单列）；支持挖孔/大 R 角安全区；16:10 / 4:3 平板不在适配范围 | 800×480 设计画布，更高分辨率等比缩放居中；支持 `screen_margin` 安全边距 |
| 界面技术 | 原生 Java Canvas + 3.2× 抗锯齿字库 | 原生 C + GDI 位图缓冲 + 自绘抗锯齿 |
| 包名 / 主程序 | `io.github.hsdcy.gpsspeed` | `GPSSpeed.exe`（设置入口 `CarEntry.exe`） |
| 数据存储 | 本机私有存储，断电安全落盘（累计默认保留，可关闭） | 程序同目录相对路径（`stats_clear_on_boot` 默认 0 保留，可设 1 全部清零） |
| 主题与效果 | 8 套主题 + 3 档主题效果 | 8 套主题 + 3 档主题效果 |
| 地球 / 罗盘 | 地球定位标记 + 统一质感 + 呼吸外晕（定位后）；罗盘角度 + 防抖 | 地球定位标记 + 统一质感（静态）；罗盘角度 + 防抖 |
| 速度单位 | km/h · mph · knots | km/h |
| 夜间柔和 / HUD 镜像 | 支持 | 不支持（固定深色界面） |
| 语言 | 中文 / English | 中文 |
| 防护与诊断 | 系统 GNSS + 卫星柱状图 + 权限受限降级 | COM 口/波特率自动检测与回退 + NMEA 看门狗 + 卫星柱状图 |

---

## 界面预览

| 主界面 · 星夜蓝（2K） | 主界面 · 暖阳白（2K） |
| --- | --- |
| ![主界面 星夜蓝](docs/screenshots/android-main-starry-2k.png) | ![主界面 暖阳白](docs/screenshots/android-main-light-2k.png) |

| 主界面 · 琥珀橙（1.5K） | 主界面（1920×720） |
| --- | --- |
| ![主界面 琥珀橙](docs/screenshots/android-main-amber-15k.png) | ![主界面 1920×720](docs/screenshots/android-main-1920x720.png) |

| 荣耀 Magic9 标准版 · 竖屏（1236×2664） | 荣耀 Magic9 标准版 · 横屏（2664×1236） |
| --- | --- |
| ![荣耀 Magic9 竖屏](docs/screenshots/android-main-honor-magic9-portrait.png) | ![荣耀 Magic9 横屏](docs/screenshots/android-main-honor-magic9-landscape.png) |

| 主界面（1024×600） | 设置首页（2K） |
| --- | --- |
| ![主界面 1024×600](docs/screenshots/android-main-1024x600.png) | ![设置首页 2K](docs/screenshots/android-settings-2k.png) |

| 设置首页（1920×720） | 设置首页（1024×600） |
| --- | --- |
| ![设置首页 1920×720](docs/screenshots/android-settings-1920x720.png) | ![设置首页 1024×600](docs/screenshots/android-settings-1024x600.png) |

| 硬件信息（2K） | WinCE 6.0 主界面（同源离线渲染预览） |
| --- | --- |
| ![硬件信息](docs/screenshots/android-hardware-2k.png) | ![WinCE 主界面](docs/screenshots/wince-main-800.png) |

| WinCE 6.0 设置首页（模拟器实拍） |
| --- |
| ![WinCE 设置首页](docs/screenshots/wince-settings-800.png) |

---

## 下载与安装

发布文件统一发布于 [Latest Release](https://github.com/hsdcy/GPSSpeed/releases/latest)（v2.3.3）：

| 发布文件 | 平台 | 说明 |
| --- | --- | --- |
| `GPSSpeed-v2.3.3-android.apk` | Android | 安卓版安装包 |
| `GPSSpeed-v2.3.3-android-source.zip` | Android | 安卓版完整源码包 |
| `GPSSpeed-v2.3.3-wince.zip` | WinCE | WinCE 车机版完整包 |

### Android 安卓版

1. 安装 `GPSSpeed-v2.3.3-android.apk`（包名 `io.github.hsdcy.gpsspeed`，版本 `2.3.3`）；主界面随手机重力感应自动横竖屏切换，设置页随方向自适应（竖屏单列布局）。
2. 首次启动请授予 **定位权限（精确位置）** 与 **通知权限**（Android 13+）。
3. 使用 WiFi 检测时按系统提示授予 **附近设备（NEARBY_WIFI_DEVICES）**；使用 SIM 卡检测时授予 **电话状态（READ_PHONE_STATE）**（仅用于读取 SIM 状态、运营商、网络制式与信号强度，不读取 IMEI/IMSI/手机号/通话记录）。拒绝授权不会崩溃，页面会提示受限并展示可读信息。
4. **升级提示**：v2.2 及之后版本包名与签名不变，可直接覆盖安装并保留设置与统计；v2.1 之前的旧版包名不同，需先卸载再安装。
5. 累计统计与上次行程默认跨断电/重启保留，本次行程在重启后自动归档；如需每次开机全部清零，在「设置 → 统计设置」开启“断电/重启清零全部统计”。

### WinCE 车机版

1. 解压 `GPSSpeed-v2.3.3-wince.zip`，按包内 `使用说明.md` 修改 `config.ini` 中的 GPS 串口（COM）与波特率；大 R 角/过扫描屏可设置 `screen_margin=12..24`。
2. 将整个 `GPS测速_WinCE车机_v2.3.3` 文件夹复制到存储卡根目录或内置存储的任意可写目录。
3. 运行 `GPSSpeed.exe` 启动主程序，运行 `CarEntry.exe` 进入设置。
4. 程序以 ARMv4T 为指令集基线，兼容 ARMv4T–ARMv7 车机，无需额外 DLL。

---

## WinCE 部署说明

### 存储卡命名

WinCE 车机对存储卡的挂载名称并不统一，常见目录名包括：

- `Storage Card`、`Storage Card2`
- `SDMMC`、`SD Card`
- `Hard Disk`、`USB Disk`
- `Storage`、`MMC`，或中文 `存储卡`、`SD卡`

安装时请以车机资源管理器中实际显示的目录名为准。程序所有配置、统计与日志均采用程序同目录相对路径读写，可直接将 `GPS测速_WinCE车机_v2.3.3` 文件夹放在任意可写存储卡根目录，例如 `\Storage Card\GPS测速_WinCE车机_v2.3.3\`、`\SDMMC\GPS测速_WinCE车机_v2.3.3\` 或 `\Storage Card2\GPS测速_WinCE车机_v2.3.3\`，无需修改路径配置。内置存储常见名称为 `ResidentFlash`、`NandFlash`、`MyFlash`、`内置存储` 等，同样以资源管理器实际显示为准，并确认目标目录可写。

### 内置导航目录替换

若车机开机后固定启动内置导航，可按以下规则将导航目录替换为 GPS测速。**操作前请先备份原导航文件夹与启动配置。**

| 原导航目录（示例） | 原启动程序（示例） | 备份目录名 | 替换后目录名 | 替换后主程序名 |
| --- | --- | --- | --- | --- |
| `MobileNavigator` | `MobileNavigator.exe` | `MobileNavigator_bak` | `MobileNavigator` | `MobileNavigator.exe` |
| `NaviOne` | `NaviOne.exe` | `NaviOne_bak` | `NaviOne` | `NaviOne.exe` |
| `RtNavi` | `RtNavi.exe` | `RtNavi_bak` | `RtNavi` | `RtNavi.exe` |
| `CarelandNavi` | `CarelandNavi.exe` | `CarelandNavi_bak` | `CarelandNavi` | `CarelandNavi.exe` |
| `MyNavi` | `MyNavi.exe` | `MyNavi_bak` | `MyNavi` | `MyNavi.exe` |

操作步骤：

1. 在车机资源管理器中确认原导航目录名、启动 exe 名与启动路径（部分品牌可能使用 `Navi`、`Navigation` 等名称，以实际为准）；
2. 将原导航文件夹整体重命名为 `原目录名_bak`；
3. 将整个 `GPS测速_WinCE车机_v2.3.3` 文件夹重命名为原导航目录名，并放到原导航所在位置（存储卡根目录或内置存储同级目录）；
4. 将文件夹内的 `GPSSpeed.exe` 重命名为车机启动项实际指向的主程序名（如 `MobileNavigator.exe`）；`CarEntry.exe` 保持原名，用于进入设置；
5. 车机启动脚本、`NaviShell.ini`、快捷方式或注册表启动路径保持原样即可；
6. 恢复原导航：将当前替换目录改名或移走，把 `原目录名_bak` 改回原目录名，并还原其中的原启动程序。

> 提示：不同车机的开机引导方式不同，修改前务必记录原始目录名、exe 名与启动路径；也可以不替换原导航，直接将车机启动项路径改为 `GPSSpeed.exe`。

---

## 仓库结构

```text
.
├─ android/                 Android 源码工程（纯 Java + Android SDK）
│  ├─ app/src/main/java/    主界面、设置、GNSS 服务、字库等
│  ├─ app/src/main/assets/  主题背景、字库、静态地球图
│  ├─ tools/                资源生成、预览渲染、字库与布局断言脚本
│  └─ build.sh              JDK 17 + Android SDK 36 直编脚本
├─ wince/                   WinCE 6.0 C 源码、图标资源、字库与编译说明
├─ docs/                    GitHub Pages 项目主页、更新日志与界面截图
│  ├─ index.html / .en      中英双语项目主页（自动识别浏览器语言）
│  ├─ changelog.html / .en  中英双语更新日志页面
│  ├─ data/                 自动同步的访客、国家/地区与下载统计 JSON
│  ├─ assets/               Favicon、分享封面与主页脚本
│  └─ screenshots/          界面预览与更新日志页面截图
├─ tools/                   更新日志页面生成与站点统计脚本
├─ .github/workflows/       定时同步访客、国家/地区与下载统计的 Actions
├─ CHANGELOG.md / .en       中英双语更新日志源文件
├─ README_EN.md             英文项目简介
├─ LICENSE                  MIT License
└─ README.md
```

---

## 构建

### Android 安卓版

需要 JDK 17、Android SDK 36（build-tools 36.0.0、platforms/android-36）：

```bash
cd android
ANDROID_SDK_ROOT=/path/to/android-sdk \
JAVA_HOME=/path/to/jdk17 \
bash build.sh
```

签名密钥不提交到仓库；脚本默认在本地 `keystore/gpsspeed.jks` 自动生成开发密钥，也可通过 `GPSSPEED_KEYSTORE` 与 `GPSSPEED_KS_PASS` 指定正式签名。`tools/render_preview.py` 可按 Java 布局坐标离线渲染多分辨率预览，`tools/check_layout.py` 用于执行布局与字形覆盖断言。

### WinCE 车机版

使用 cegcc（`arm-mingw32ce-gcc 4.4.0`）交叉编译，目标基线 `-march=armv4t -mtune=arm920t -marm -mfloat-abi=soft`。完整编译命令与兼容性自检见 [`wince/编译说明.txt`](wince/编译说明.txt)。

---

## 更新日志

当前版本 v2.3.3（2026-12-26）的主要改变记录见独立更新日志页面：[https://hsdcy.github.io/GPSSpeed/changelog.html](https://hsdcy.github.io/GPSSpeed/changelog.html)，仓库源文件为 [CHANGELOG.md](CHANGELOG.md)。

![更新日志页面预览](docs/screenshots/changelog-page.png)

---

## 问题反馈

- **Bug 反馈**：到 [Issues 新建 Bug 反馈](https://github.com/hsdcy/GPSSpeed/issues/new?template=bug_report.yml) 填写表单（平台、版本、机型与屏幕、复现步骤、日志/截图），提交后自动带上 `bug` 标签。
- **功能建议**：到 [Issues 提交功能建议](https://github.com/hsdcy/GPSSpeed/issues/new?template=feature_request.yml)，或到 [Discussions](https://github.com/hsdcy/GPSSpeed/discussions) 发帖讨论。
- **应用内入口**：Android 在「设置 → 关于详情 → 问题反馈」点击即可打开已预填版本与机型的反馈表单（只打开浏览器，不上传任何数据）；WinCE 在「设置 → 关于详情 → 问题反馈」导出 `feedback.txt`（含版本、分辨率、config 摘要与反馈模板），拷到电脑后作为附件提交。
- 项目主页的问题反馈区还提供「复制反馈模板」按钮：<https://hsdcy.github.io/GPSSpeed/#feedback>。
- 提交前请先搜索已有 Issue；请勿填写车牌号、精确住址、IMEI 等隐私信息。

---

## 隐私与许可

- 应用全程离线运行：Android 端未申请 `INTERNET` 权限，不收集或上传任何用户数据。电话状态权限（`READ_PHONE_STATE`）仅在进入 SIM 卡检测页时按需申请，用于读取 SIM 状态/网络制式/信号强度，不读取 IMEI、IMSI、手机号或通话记录；公共存储权限用于导出 `stats.csv` 与文件管理。
- 本项目源码采用 [MIT License](LICENSE)；项目中涉及的第三方字体与素材遵循各自原始许可证。
- 不同 Android 厂商 ROM 对 WiFi SSID/MAC、SIM 信息与传感器字段的开放程度不同，页面会在不可读时显示权限或系统限制提示。
- WinCE 车机硬件与 GPS 串口配置差异较大，首次使用请按 `config.ini` 说明确认 COM 口与波特率，并在修改存储卡或内置导航目录前做好备份。
- GitHub 仓库地址：`https://github.com/hsdcy/GPSSpeed`。