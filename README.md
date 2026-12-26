# GPS测速

简体中文 | [English](README_EN.md)

**GPS测速（GPSSpeed）** 是一款面向 Android 手机（16:9–21:9 横竖屏）、安卓车机（16:9 / 8:3 / 5:3）与 WinCE 6.0 车机（800×480 及以上等比缩放）的离线 GPS 数字测速仪表盘。Android 端使用原生 Java Canvas，WinCE 端使用原生 C + GDI，双端均不依赖网络与第三方服务。

界面以高对比 HUD 为设计语言：七段数字时速配幽灵前导位，横屏 / 车机采用三栏仪表布局，Android 竖屏采用纵向布局与居中大罗盘；内置 8 套主题与 136 张响应式背景，背景只保留平滑渐变、大面积柔光与细小星点（深色主题），不含硬边条框、雾带、云团或圆环；主界面与设置页全部按钮、芯片与开关统一为胶囊玻璃形态。横屏 / 车机带定位标记的静态地球与带航向角度的 16 方位罗盘，WinCE 另配 8 张主题开机画面，底图与 Android legacy 画布同源生成。

行车统计采用定时落盘、双槽原地覆写与 FNV-1a 校验，保留最近 5 次行程并默认跨断电 / 重启保留累计与上次行程；Android 未申请 `INTERNET` 权限，双端均在本地处理定位、卫星、WiFi / SIM（WinCE 为串口与波特率检测）与文件数据，不收集、不上传任何用户信息。支持 Android 6.0–17 与 WinCE 6.0（ARMv4T–ARMv7）；16:10 / 4:3 平板不在适配范围。

**版本**：v2.3.4　·　**平台**：Android 6.0+ / WinCE 6.0（ARMv4T 及以上）　·　**许可**：MIT License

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
- 七段数字实时时速配固定位宽与低对比幽灵前导位，时速 100 以内前导零调暗，统计幽灵位更暗，主读数一眼可读
- 最高时速、平均时速、本次里程、行驶时间四项统计：全平台自然数字、数值右对齐与单位固定列，无有效数据时显示 `--`
- 16 方位罗盘：中心显示方位文字 + 精确航向角度（`015°`，前导 0 幽灵位；无定位 `--` / `---°`）；行驶中航向低通滤波、16 方位切换 ±3° 滞回，低于 3 km/h 保持上一有效航向，无定位不伪造“正北”
- 横屏 / 车机显示高清静态地球（定位后叠加当前位置标记，Android 带轻微呼吸外晕、WinCE 静态）；Android 竖屏移除地球，仅保留居中放大的 16 方位罗盘
- 卫星信号数量与定位状态（已定位时显示参与定位星数）、实时海拔高度；均为自然数字，海拔 `m` 与“已定位”同字重、同基线并右缘对齐
- 日期、农历、节气、星座、秒级时间与十二时辰、实时经纬度；主界面时速区域长按 1.2 秒清零本次统计，避免行车误触
- 超速提醒：双端统一持续超过限速 +2 km/h 满 1 秒才触发，低于限速 −2 km/h 才解除；预设 关 / 30 / 40 / 50 / 60 / 70 / 80 / 100 / 120 km/h；支持蜂鸣脉冲 / 语音播报 / 关闭（仅红字+振动）与试听
- 速度口径：默认真实 GPS 速度（比例 100.0% / 偏移 0）；需要时双端可在高级设置按比例（±10%，步进 0.5%）+ 固定偏移（±5 km/h，步进 1）校准，并同步作用于超速判定、最高 / 平均时速与里程

### 主题、背景与双端界面
- **8 套主题皮肤**：星夜蓝、霓虹红、琥珀橙、萤火绿、暮光紫、月光银、晴空蓝、暖阳白；旧版极光青自动迁移为星夜蓝、旧版玫瑰粉自动迁移为霓虹红
- **136 张响应式背景**：Android 端为 8 套 × 17 组分辨率规格（对应 15 种响应式画布），覆盖 16:9 / 18:9 / 19:9 / 19.5:9 / 20:9 / 21:9 横竖屏、车机 16:9 / 8:3 / 5:3、1024×600 与 5:3 legacy 兜底；WinCE 为 8 张 800×480 皮肤；Android 另有 12 张设置页背景（6 横屏 + 6 竖屏）
- **干净的背景规则**：只保留三段平滑渐变、大面积柔光与细小星点（仅深色主题），不使用硬边条框、雾带、云团、光束或圆环；渐变转 8 位前加入微弱三角抖动抑制色带
- **3 档主题效果**：标准玻璃 / 霓虹辉光 / 极简哑光，双端一致，深色与浅色 8 套主题均适配
- **统一胶囊玻璃按钮**：主界面设置 / 退出 / 换肤，以及设置首页与全部子页的返回 / 刷新 / 搜索、操作按钮、文件芯片与开关，统一为圆角 = 高度一半的胶囊形态 + 外圈柔光 + 半透明主题填充 + 双层描边 + 顶部高光（禁用态低饱和灰蓝），Android 与 WinCE 同款
- **双端视觉统一**：卫星信号、顶栏齿轮 / 电源、罗盘指针、底部经纬度分隔线、设置首页 8 图标与文件列表图标采用同一套几何与配色（详见 [docs/UI_STYLE.md](docs/UI_STYLE.md)）；模块优先级统一为 时间 → 皮肤 → 卫星信号 → 海拔高度 → 经纬度
- **响应式与安全区**：Android 主界面与设置页均通过 `WindowInsets` / `DisplayCutout` 避让挖孔、刘海、系统栏、手势区与大 R 角并保留最小边距；荣耀 Magic9 1236×2664 竖屏日期避开前摄挖孔，整体等比缩小约 91%；16:10 / 4:3 平板不在适配范围
- **WinCE 开机画面**：8 套主题各配一张 800×480 精修开机画面（三级文字版式、去掉旧胶囊外框、底部安全留白约 38px，停留时间由 `splash_ms` 控制）；Android 使用系统启动画面
- **平台外观差异**：Android 支持显示模式三档（标准 / 夜间 35% / HUD 镜像）与「自动夜间」开关（19:00–07:00 自动 35% 亮度，手动选模式即退出自动）；WinCE 固定标准亮度，但同样提供 8 套深浅主题与 3 档主题效果

### GNSS 与 NMEA
- 完整解析 NMEA0183：GGA、RMC、VTG、GSV、GSA、ZDA
- 卫星状态页包含实时搜星柱状图、星座 / 频段表、信噪比与原始 NMEA 日志
- Android 使用系统 GNSS 并在权限受限时降级展示；GNSS 页显示 HDOP 与弱信号提示（HDOP > 5 或参与星数不足）
- WinCE 自动检测 COM 口与波特率（9600 → 4800 → 19200 → 38400 → 115200，失败回退），并可在 GNSS 检测页点「手动」直接选择 COM1–COM9 与常用波特率写入 `config.ini`；卫星状态页同步显示 HDOP 与弱信号提示，提供 NMEA 数据看门狗与串口错误分级

### 设置与诊断
- **Android 8 项**：统计设置、GNSS 检测、高级设置、文件管理、硬件信息、WiFi 检测、SIM 卡检测、关于详情
- **WinCE 8 项**：统计设置、GNSS 检测、高级设置、文件管理、硬件信息、关于详情、WinCE 桌面、退出设置；另提供处理器性能排行
- **高级设置（Android 6 张卡片 / WinCE 4 张卡片）**：超速提醒（关 / 30 / 40 / 50 / 60 / 70 / 80 / 100 / 120 km/h，红字 + 振动，1 秒去抖 + ±2 滞回；报警音支持蜂鸣脉冲 / 语音播报 / 关闭·仅振动与试听）、GPS 滤波（标准 / 平稳 / 灵敏）、速度校准（比例 + 偏移）、Android 独有：速度单位、显示模式与主题效果（含自动夜间）、语言 / Language；副标题 Android 为“超速 · 滤波 · 校准 · 显示 · 语言”，WinCE 为“超速 · 滤波 · 校准 · 主题”
- **统计设置**：本次行程、累计统计与最近行程（`history.dat`，最近 5 次摘要，点按卡片循环查看）仪表卡片，提供「归档本次」「清零本次」「清零累计」与导出 `stats.csv`（统一四列 `section,metric,value,unit`，含最近行程行）；累计与上次行程默认跨断电 / 重启保留，本次行程重启后自动归档为上次行程，可按需开启「停车 10 分钟自动归档」（默认关；WinCE `auto_archive=1`）与「重启清零全部统计」（WinCE `stats_clear_on_boot=1`）
- **关于详情**：展示版本、平台、主题、核心功能、隐私说明、制作信息与 GitHub 仓库地址（Android 另含应用包名，WinCE 另含硬件性能说明）；Android 横竖屏展示同一套完整事实，竖屏长文本自动折成两行
- **问题反馈**：Android 在关于详情点击「问题反馈」打开预填版本 / 机型的 GitHub Issue 表单并复制诊断模板，同时导出 `feedback.txt` 到应用目录（只打开浏览器，不上传数据）；WinCE 同样导出 `feedback.txt` 供拷到电脑后上传

### 数据可靠性与隐私
- 行车统计定时落盘（行驶时每 5 秒、静止时每 15 秒，数据无变化不写盘），Android 使用 `stats.dat` / `stats.bak` 双槽原地覆写，WinCE 主程序与设置程序同样双槽原地覆写 + FNV-1a 校验，任一时刻保留有效槽；最近 5 次行程保存在独立的 `history.dat`（176 字节、FNV-1a 校验，归档时低频写入）；GPS 丢失期间冻结里程与计时，异常跳点（NaN / 负值 / 超 400 km/h）不进入统计
- Android 未申请 `INTERNET` 权限；定位、WiFi、SIM 信息只在本机展示，不读取 IMEI、IMSI、短信或通讯录；`READ_PHONE_STATE` 仅在进入 SIM 卡检测页时按需申请，用于读取 SIM 状态、运营商、网络制式与信号强度，拒绝授权时页面降级展示
- Android 统计与设置保存在应用私有存储；`stats.csv` 导出与文件管理按需使用公共存储 / 所有文件访问权限，仅操作用户主动浏览或选择的文件
- WinCE 配置、统计与日志均使用程序同目录相对路径，不依赖固定盘符；`config.ini` 的 `screen_margin=0..60` 可适配大 R 角玻璃与过扫描屏

---

## 平台与规格

| 项目 | Android 安卓版 | WinCE 车机版 |
| --- | --- | --- |
| 系统要求 | Android 6.0–17（minSdk 23 / targetSdk 36） | WinCE 6.0 |
| 处理器基线 | ARM / 主流 Android 设备 | ARMv4T，兼容 ARMv4T–ARMv7 |
| 分辨率适配 | 手机 16:9–21:9 横竖屏（含 720p、1080p、1.5K、2K），车机 1920×1080、1920×720、1024×600；主界面随重力感应横竖屏，设置页随方向自适应（竖屏单列）；支持挖孔 / 大 R 角安全区；16:10 / 4:3 平板不在适配范围 | 800×480 设计画布，更高分辨率等比缩放居中；支持 `screen_margin` 安全边距 |
| 界面技术 | 原生 Java Canvas + 3.2× 抗锯齿字库 | 原生 C + GDI 位图缓冲 + 自绘抗锯齿 |
| 包名 / 主程序 | `io.github.hsdcy.gpsspeed` | `GPSSpeed.exe`（设置入口 `CarEntry.exe`） |
| 数据存储 | 统计保存在应用私有存储，断电安全落盘（累计默认保留，可设置清零）；`stats.csv` 导出与文件管理按需使用公共存储 / 所有文件访问权限 | 程序同目录相对路径（`stats_clear_on_boot` 默认 0 保留，可设 1 全部清零） |
| 主题与效果 | 8 套主题 + 3 档主题效果 | 8 套主题 + 3 档主题效果 |
| 开机画面 | 系统启动画面（无自定义开机文字） | 8 张主题开机画面（约 2.2 秒，可由 `splash_ms` 配置） |
| 地球 / 罗盘 | 地球定位标记 + 统一质感 + 呼吸外晕（定位后）；罗盘航向角度 + 防抖 | 地球定位标记 + 统一质感（静态）；罗盘航向角度 + 防抖 |
| 速度单位 | km/h · mph · knots | km/h |
| 速度校准 | 比例 ±10% + 固定偏移 ±5 km/h | 比例 ±10% + 固定偏移 ±5 km/h |
| 夜间柔和 / HUD 镜像 | 支持（标准 / 夜间 35% / HUD 镜像 / 19:00–07:00 自动夜间） | 不支持（固定标准亮度，提供 8 套深浅主题与 3 档主题效果） |
| 语言 | 中文 / English | 中文 |
| 防护与诊断 | 系统 GNSS + 卫星柱状图 + HDOP/弱信号提示 + 权限受限降级 | COM 口 / 波特率自动检测与手动覆盖 + HDOP/弱信号提示 + NMEA 看门狗 + 卫星柱状图 |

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

发布文件统一发布于 [Latest Release](https://github.com/hsdcy/GPSSpeed/releases/latest)（v2.3.4）：

| 发布文件 | 平台 | 说明 |
| --- | --- | --- |
| `GPSSpeed-v2.3.4-android.apk` | Android | 安卓版安装包 |
| `GPSSpeed-v2.3.4-android-source.zip` | Android | 安卓版完整源码包 |
| `GPSSpeed-v2.3.4-wince.zip` | WinCE | WinCE 车机版运行完整包（不含源码） |

### Android 安卓版

1. 安装 `GPSSpeed-v2.3.4-android.apk`（包名 `io.github.hsdcy.gpsspeed`，版本 `2.3.4`）；主界面随手机重力感应自动横竖屏切换，设置页随方向自适应（竖屏单列布局）。
2. 首次启动请授予 **定位权限（精确位置）** 与 **通知权限**（Android 13+）。
3. 使用 WiFi 检测时按系统提示授予 **附近设备（NEARBY_WIFI_DEVICES）**；使用 SIM 卡检测时授予 **电话状态（READ_PHONE_STATE）**（仅用于读取 SIM 状态、运营商、网络制式与信号强度，不读取 IMEI/IMSI/手机号/通话记录）。拒绝授权不会崩溃，页面会提示受限并展示可读信息。
4. **升级提示**：当前正式版保持包名与签名不变，可直接覆盖安装并保留设置与统计；更早的不同包名旧版需先卸载再安装。
5. 累计统计与最近行程默认跨断电/重启保留，本次行程在重启后自动归档，统计页可点按「最近行程」卡片切换最近 5 次；如需每次开机全部清零，可在「设置 → 统计设置」开启「重启清零全部统计」，也可开启「停车 10 分钟自动归档」。

### WinCE 车机版

1. 解压 `GPSSpeed-v2.3.4-wince.zip`，按包内 `使用说明.md` 修改 `config.ini` 中的 GPS 串口（COM）与波特率；大 R 角/过扫描屏可设置 `screen_margin=12..24`。
2. 将整个 `GPS测速_WinCE车机_v2.3.4` 文件夹复制到存储卡根目录或内置存储的任意可写目录。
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

安装时请以车机资源管理器中实际显示的目录名为准。程序所有配置、统计与日志均采用程序同目录相对路径读写，可直接将 `GPS测速_WinCE车机_v2.3.4` 文件夹放在任意可写存储卡根目录，例如 `\Storage Card\GPS测速_WinCE车机_v2.3.4\`、`\SDMMC\GPS测速_WinCE车机_v2.3.4\` 或 `\Storage Card2\GPS测速_WinCE车机_v2.3.4\`，无需修改路径配置。内置存储常见名称为 `ResidentFlash`、`NandFlash`、`MyFlash`、`内置存储` 等，同样以资源管理器实际显示为准，并确认目标目录可写。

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
3. 将整个 `GPS测速_WinCE车机_v2.3.4` 文件夹重命名为原导航目录名，并放到原导航所在位置（存储卡根目录或内置存储同级目录）；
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
│  ├─ index.html / index.en.html  中英双语项目主页（自动识别浏览器语言）
│  ├─ changelog.html / changelog.en.html  中英双语更新日志页面
│  ├─ data/                 自动同步的访客、国家/地区与下载统计 JSON
│  ├─ assets/               Favicon、分享封面与主页脚本
│  └─ screenshots/          界面预览与更新日志页面截图
├─ tools/                   更新日志页面生成与站点统计脚本
├─ .github/workflows/       CI 校验（validate.yml）与定时同步访客/下载统计（update-stats.yml）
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

当前版本 v2.3.4（2026-12-26）的主要改变记录见独立更新日志页面：[https://hsdcy.github.io/GPSSpeed/changelog.html](https://hsdcy.github.io/GPSSpeed/changelog.html)，仓库源文件为 [CHANGELOG.md](CHANGELOG.md)。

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

- 应用全程离线运行：Android 端未申请 `INTERNET` 权限，不收集或上传任何用户数据。定位与通知权限用于前台 GPS 测速与常驻通知；电话状态权限（`READ_PHONE_STATE`）仅在进入 SIM 卡检测页时按需申请，用于读取 SIM 状态、运营商、网络制式与信号强度，不读取 IMEI、IMSI、手机号或通话记录；公共存储 / 所有文件访问权限仅用于文件管理与导出 `stats.csv`。
- 项目主页的访客与下载统计只做匿名聚合：下载数来自 GitHub Release，仓库流量来自 GitHub 官方接口，访问量为无 Cookie 的匿名会话计数，国家/地区仅保存两位代码，不保存或展示访客 IP。
- 本项目源码采用 [MIT License](LICENSE)；项目中涉及的第三方字体与素材遵循各自原始许可证。
- 不同 Android 厂商 ROM 对 WiFi SSID/MAC、SIM 信息与传感器字段的开放程度不同，页面会在不可读时显示权限或系统限制提示。
- WinCE 车机硬件与 GPS 串口配置差异较大，首次使用请按 `config.ini` 说明确认 COM 口与波特率，并在修改存储卡或内置导航目录前做好备份。
- GitHub 仓库地址：`https://github.com/hsdcy/GPSSpeed`。