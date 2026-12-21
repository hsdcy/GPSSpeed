# GPSSpeed · GPS测速

**GPSSpeed（GPS测速）** 是一款面向安卓手机 / 安卓车机与 WinCE 6.0 车机的离线 GPS 测速仪表盘。安卓兼容版与 WinCE 车机版分别以原生 Java Canvas 和原生 C 编写，共享统一的 HUD 视觉语言、10 套主题皮肤与核心仪表功能；全部功能离线运行，不联网、不上传、不收集用户数据。当前版本：**v1.0**。

安卓兼容版覆盖 3200×1440、2800×1260、2400×1080、1920×1080、1920×720、1024×600 六种分辨率，内置 60 张响应式主题背景与 10 套皮肤；WinCE 车机版适配 800×480，采用 ARMv4T 指令集基线，一份程序兼容 ARMv4T–ARMv7 车机。

## 车机 SD 卡命名与内置导航目录替换规则

### 不同车机的存储卡命名

WinCE 车机对存储卡的挂载名称并不统一，常见目录名包括：

- `Storage Card`、`Storage Card2`
- `SDMMC`、`SD Card`
- `Hard Disk`、`USB Disk`
- 部分车机显示为 `Storage`、`MMC` 或中文 `存储卡` / `SD卡`

安装时请以车机资源管理器中**实际显示的目录名**为准。本程序所有配置、统计与日志均采用**程序同目录相对路径**读写，因此可以直接把 `GPS测速_WinCE车机_v1.0` 文件夹放在任意可写的存储卡根目录，例如 `\Storage Card\GPS测速_WinCE车机_v1.0\`、`\SDMMC\GPS测速_WinCE车机_v1.0\` 或 `\Storage Card2\GPS测速_WinCE车机_v1.0\`，无需修改路径配置。若使用内置存储，常见名称为 `ResidentFlash`、`NandFlash`、`MyFlash`、`内置存储` 等，同样以资源管理器实际显示为准，并确认目标目录可写。

### 内置导航文件夹重新命名与替换

若车机开机后固定启动原厂内置导航，可按以下规则替换为 GPSSpeed（操作前请先备份原导航文件夹与启动配置）：

| 原导航目录（示例） | 原启动程序（示例） | 备份目录名 | 替换后目录名 | 替换后主程序名 |
| --- | --- | --- | --- | --- |
| `MobileNavigator` | `MobileNavigator.exe` | `MobileNavigator_bak` | `MobileNavigator` | `MobileNavigator.exe` |
| `NaviOne` | `NaviOne.exe` | `NaviOne_bak` | `NaviOne` | `NaviOne.exe` |
| `RtNavi` | `RtNavi.exe` | `RtNavi_bak` | `RtNavi` | `RtNavi.exe` |
| `CarelandNavi` | `CarelandNavi.exe` | `CarelandNavi_bak` | `CarelandNavi` | `CarelandNavi.exe` |
| `MyNavi` | `MyNavi.exe` | `MyNavi_bak` | `MyNavi` | `MyNavi.exe` |

具体步骤：

1. 在车机资源管理器中确认原导航目录名、启动 exe 名与启动路径（不同品牌也可能使用 `Navi`、`Navigation` 等名称，以实际为准）；
2. 将原导航文件夹整体重命名为 `原目录名_bak`；
3. 将整个 `GPS测速_WinCE车机_v1.0` 文件夹重命名为原导航目录名，并放到原导航所在位置（存储卡根目录或内置存储同级目录）；
4. 将文件夹内的 `GPSSpeed.exe` 重命名为车机启动项实际指向的主程序名（如 `MobileNavigator.exe`）；`CarEntry.exe` 保持原名，用于进入设置；
5. 车机启动脚本、`NaviShell.ini`、快捷方式或注册表启动路径保持原样即可（例如原指向 `\SDMMC\MobileNavigator\MobileNavigator.exe` 或 `\ResidentFlash\MobileNavigator\MobileNavigator.exe` 的无需改路径）；
6. 恢复原导航：将当前替换目录改名或移走，把 `原目录名_bak` 改回原目录名，并还原其中的原启动程序。

> 注意：不同车机的开机引导方式不同，修改前务必记录原始目录名、exe 名与启动路径；也可以不替换原导航，直接把车机启动项路径改为 `GPSSpeed.exe`。

## 界面预览（安卓兼容版 v1.0）

| 主界面（星夜蓝 2K） | 主界面（暖阳白 2K） |
| --- | --- |
| ![Android 主界面星夜蓝](docs/screenshots/android-main-2k-v10f.png) | ![Android 主界面暖阳白](docs/screenshots/android-main-light-2k-v10f.png) |

| 设置首页（2K） | 硬件信息（2K） |
| --- | --- |
| ![设置首页](docs/screenshots/android-settings-2k-v10.png) | ![硬件信息](docs/screenshots/android-hardware-2k-v10.png) |

| 关于详情（2K） | 主界面（琥珀橙 1.5K） |
| --- | --- |
| ![关于详情](docs/screenshots/android-about-2k-v10.png) | ![主界面琥珀橙](docs/screenshots/android-main-amber-15k-v10f.png) |

| 主界面（1920×720） | 主界面（1024×600） |
| --- | --- |
| ![主界面 1920×720](docs/screenshots/android-main-wide-1920x720-v10f.png) | ![主界面 1024×600](docs/screenshots/android-main-mid-1024x600-v10f.png) |

| 设置首页（1920×720） | 设置首页（1024×600） |
| --- | --- |
| ![设置首页 1920×720](docs/screenshots/android-settings-wide-1920x720-v10.png) | ![设置首页 1024×600](docs/screenshots/android-settings-mid-1024x600-v10.png) |

WinCE 车机版适配 800×480，界面共享相同布局、主题色与交互逻辑，皮肤名同样支持点击胶囊底框换肤。

## 功能特性

- **主界面仪表盘**：七段数字时速、16 方位罗盘、卫星信号、海拔高度、最高/平均时速、累计里程、行驶时间、日期/农历/节气/星座、秒级时间与十二时辰、经纬度与设置/退出圆形按钮。
- **10 套主题皮肤**：星夜蓝、极光青、霓虹红、琥珀橙、萤火绿、暮光紫、月光银、玫瑰粉、晴空蓝、暖阳白；安卓端 60 张响应式皮肤，WinCE 端 10 套 BMP 皮肤 + 10 张配套开机画面。
- **皮肤名胶囊底框**：主界面右下角皮肤名使用主题色胶囊底框（柔光、半透明主题填充、双层描边、顶部高光与左右切换箭头），点击即可循环切换皮肤并记忆。
- **全界面线条统一规范（安卓端）**：外框、面板边框、速度主卡边框、统计内板边框、角标折线、顶栏/底栏边线、左右栏分隔线、速度卡与统计区连接线及统计内板三行分隔线，全部统一为 1.0 画布像素线宽与同一融合色（主题框线色 + 20% 主题强调色，夜间透明度 170 / 日间 155），移除原先更粗更亮的顶部高亮覆盖条。
- **底栏圆形入口**：设置（齿轮）与退出（电源）入口采用与皮肤名胶囊按钮一致的设计语言（主题色柔光、半透明填充、双层圆环、顶部高光弧），图标圆头细化；左栏卫星信号（图标+标签+数值+状态）与海拔高度（图标+标签+数值）两行整组按左面板中轴线左右居中，并严格按行高中心垂直居中。
- **字体随主题色**：主界面 `SPEED` 与四条统计标签（最高/平均时速、累计里程、行驶时间）在安卓兼容版与 WinCE 车机版均统一跟随当前主题强调色；WinCE 左栏卫星/海拔两行图标与文字同步整组左右居中。
- **幽灵位显示**：时速、时间、海拔、卫星数、统计区固定位宽占位，前导零按主题极暗显示，不干扰有效读数。
- **GNSS / NMEA**：NMEA0183 解析（GGA/RMC/VTG/GSV/GSA/ZDA）、卫星状态、在轨卫星柱状图与原始 NMEA 日志。
- **设置模块**：硬件信息、文件管理、GNSS 检测、WiFi 检测、SIM 卡检测、关于详情；WinCE 端另含 WinCE 桌面与处理器性能排行等车机诊断内容。
- **抗锯齿绘制**：安卓端原生 Canvas 圆角描边与离线 3× 超采样预览；WinCE 端像素级覆盖率 Alpha 混合抗锯齿。
- **统计断电保护**：统计数据定时落盘，主备双文件 + FNV-1a 校验，异常自动回退备份。
- **离线与隐私**：安卓端未申请 `INTERNET` 权限；定位、WiFi、SIM 信息仅在本机展示，不读取 IMEI/IMSI/短信/通讯录。

## 平台版本

| 平台 | 系统要求 | 分辨率适配 | 界面技术 |
| --- | --- | --- | --- |
| 安卓兼容版 | Android 6.0–17（minSdk 23 / targetSdk 36） | 3200×1440、2800×1260、2400×1080、1920×1080、1920×720、1024×600 | 原生 Java Canvas + 3.2× 抗锯齿字库 |
| WinCE 车机版 | WinCE 6.0，ARMv4T 指令集基线，兼容 ARMv4T–ARMv7 | 800×480 | 原生 C + GAPI/GDI 位图缓冲 + 自绘抗锯齿 |

## 下载与安装

安装包与源码压缩包发布于 [v1.0 Release](https://github.com/hsdcy/GPSSpeed/releases/tag/v1.0)，发布附件按平台清晰区分命名：

- `GPSSpeed-AndroidCompat-v1.0.apk` — 安卓兼容版安装包（Release 显示标签：安卓兼容版 v1.0 安装包）
- `GPSSpeed-AndroidCompat-v1.0-source.zip` — 安卓兼容版源码压缩包（Release 显示标签：安卓兼容版 v1.0 源码包）
- `GPSSpeed-WinCECar-v1.0.zip` — WinCE 车机版完整包（Release 显示标签：WinCE 车机版 v1.0 完整包）
- `GPSSpeed-WinCECar-v1.0-upgrade.zip` — WinCE 车机版升级包（Release 显示标签：WinCE 车机版 v1.0 升级包）

安装提示：

- 安卓版包名为 `com.gpsspeed.app`，版本 `v1.0 · Build 10`；旧包名或旧签名版本请先卸载再安装。
- WinCE 版解压后按 `使用说明.md` 修改 `config.ini` 的 GPS 串口/波特率，并按上述 SD 卡与内置导航替换规则复制到车机；一份 exe 兼容 ARMv4T–ARMv7，无需额外 DLL。
- 关于详情页 GitHub 仓库地址：`https://github.com/hsdcy/GPSSpeed`。

## 仓库结构

```text
.
├─ android/                 Android 源码工程（纯 Java + Android SDK）
│  ├─ app/src/main/java/    主界面、设置、GNSS 服务、字库等
│  ├─ app/src/main/assets/  主题背景、开机画面、字库、地球帧
│  ├─ tools/                资源生成、预览渲染与布局断言脚本
│  └─ build.sh              JDK17 + Android SDK 36 直编脚本
├─ wince/                   WinCE 6.0 C 源码、图标资源与编译说明
├─ docs/screenshots/        README 预览截图
├─ LICENSE                  MIT License
└─ README.md
```

## 构建

### 安卓兼容版

需要 JDK 17、Android SDK 36（build-tools 36.0.0、platforms/android-36）：

```bash
cd android
ANDROID_SDK_ROOT=/path/to/android-sdk \
JAVA_HOME=/path/to/jdk17 \
bash build.sh
```

签名密钥不会提交到仓库；脚本默认在本地 `keystore/gpsspeed.jks` 自动生成开发密钥，也可以通过 `GPSSPEED_KEYSTORE` 与 `GPSSPEED_KS_PASS` 指定正式签名。`tools/render_preview.py` 可按 Java 布局坐标离线渲染多分辨率预览，`tools/check_layout.py` 用于执行布局与字形覆盖断言。

### WinCE 车机版

使用 cegcc（`arm-mingw32ce-gcc 4.4.0`）交叉编译，目标基线 `-march=armv4t -mtune=arm920t -marm -mfloat-abi=soft`。完整编译命令与兼容性自检见 [`wince/编译说明.txt`](wince/编译说明.txt)。

## 说明

- 本项目源码采用 [MIT License](LICENSE)；项目中涉及的第三方字体/素材仍遵循各自原始许可证。
- 不同安卓厂商 ROM 对 WiFi SSID/MAC、SIM 信息与传感器字段的开放程度不同，页面会在不可读时显示权限或系统限制提示。
- WinCE 车机硬件与 GPS 串口配置差异较大，首次使用请按 `config.ini` 说明确认 COM 口与波特率，并在修改 SD 卡或内置导航目录前先做好备份。
