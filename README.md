# GPS测速车机手机兼容版

面向 Android 手机 / 安卓车机与 WinCE 6.0 车机的离线 GPS 数字测速仪表盘。

GPS测速车机手机兼容版采用原生 Java（Android Canvas）与原生 C（WinCE GAPI/GDI）分别实现，共享统一的 HUD 视觉体系、10 套主题皮肤与核心仪表逻辑。所有功能在设备本地离线运行，不联网、不上传、不收集用户数据。

**当前版本：v1.0** · Android 6.0+ · WinCE 6.0（ARMv4T 及以上）

**更新日志**：[v1.0 更新说明](CHANGELOG.md) · [Release v1.0](https://github.com/hsdcy/GPSSpeed/releases/tag/v1.0)

---

## 核心特性

### 数字仪表盘
- 七段数字实时时速，固定位宽与低对比幽灵位占位，前导零不抢占主读数
- 16 方位电子罗盘，支持中文方位读数与航向指示
- 卫星信号数量与定位状态、实时海拔高度
- 最高时速、平均时速、累计里程、行驶时间四项行车统计
- 日期、农历、节气、星座、秒级时间与十二时辰、实时经纬度

### 主题与响应式界面
- 10 套主题皮肤：星夜蓝、极光青、霓虹红、琥珀橙、萤火绿、暮光紫、月光银、玫瑰粉、晴空蓝、暖阳白
- Android 端内置 60 张响应式主题背景（6 种分辨率 × 10 套皮肤），主界面整图铺满、不拉伸、无黑边
- 主界面右下角皮肤名胶囊底框，点击即可循环切换皮肤并自动记忆
- 全界面结构线统一规范：外框、面板边框、主卡片边框、内板边框、角标折线与所有分隔线统一为 1.0 画布像素线宽，采用统一的主题融合色与明暗透明度
- 主界面标题与统计标签、左栏卫星/海拔模块、底栏设置/退出圆钮均随主题色与响应式布局统一排版

### GNSS 与 NMEA
- 完整解析 NMEA0183：GGA、RMC、VTG、GSV、GSA、ZDA
- 卫星状态、在轨卫星柱状图、信噪比与原始 NMEA 日志
- 支持冷启动、热启动与定位状态提示

### 设置与车机诊断
- 硬件信息、文件管理、GNSS 检测、WiFi 检测、SIM 卡检测、关于详情
- WinCE 车机版提供 WinCE 桌面入口与处理器性能排行
- 关于页展示版本、包名、平台、主题、隐私说明与仓库地址

### 数据可靠性与隐私
- 行车统计定时落盘，主备双文件 + FNV-1a 校验，异常自动回退备份，断电不丢统计
- Android 端未申请 `INTERNET` 权限；定位、WiFi、SIM 信息仅在本机展示，不读取 IMEI、IMSI、短信或通讯录
- WinCE 端所有配置、统计与日志均采用程序同目录相对路径读写，不依赖固定盘符

---

## 更新日志

### v1.0 · 2026-12-21

- 统一 HUD 视觉体系与 10 套主题皮肤，主界面右下角皮肤胶囊支持点击切换并自动记忆
- Android 支持 6 种分辨率 × 10 套皮肤响应式布局，共 60 张主题背景
- 主时速及辅助数字采用高对比中性色，顶栏日期与底栏经纬度按主题调色，幽灵位采用低对比中性灰
- 主界面改用高清静态地球图，移除原 24 帧动态地球数据与轮播代码
- 静态地球在轨道环内居中，右侧时间分隔线与卫星信号线对齐且时间模块垂直居中
- 全界面边框、分隔线与角标统一为 1.0 画布像素线宽及主题融合色
- 完整 GNSS／NMEA 解析、行车断电统计保护与全离线隐私设计

完整内容见 [CHANGELOG.md](CHANGELOG.md)。

---

## 平台与规格

| 项目 | Android 兼容版 | WinCE 车机版 |
| --- | --- | --- |
| 系统要求 | Android 6.0–17（minSdk 23 / targetSdk 36） | WinCE 6.0 |
| 处理器基线 | ARM / 主流 Android 设备 | ARMv4T，兼容 ARMv4T–ARMv7 |
| 分辨率适配 | 3200×1440、2800×1260、2400×1080、1920×1080、1920×720、1024×600 | 800×480 |
| 界面技术 | 原生 Java Canvas + 3.2× 抗锯齿字库 | 原生 C + GAPI/GDI 位图缓冲 + 自绘抗锯齿 |
| 包名 / 主程序 | `com.gpsspeed.app` | `GPSSpeed.exe`（设置入口 `CarEntry.exe`） |

---

## 界面预览

### Android 兼容版

| 主界面 · 星夜蓝（2K） | 主界面 · 暖阳白（2K） |
| --- | --- |
| ![Android 主界面星夜蓝](docs/screenshots/android-main-starry-2k.png) | ![Android 主界面暖阳白](docs/screenshots/android-main-light-2k.png) |

| 设置首页（2K） | 硬件信息（2K） |
| --- | --- |
| ![设置首页](docs/screenshots/android-settings-2k.png) | ![硬件信息](docs/screenshots/android-hardware-2k.png) |

| 关于详情（2K） | 主界面 · 琥珀橙（1.5K） |
| --- | --- |
| ![关于详情](docs/screenshots/android-about-2k.png) | ![主界面琥珀橙](docs/screenshots/android-main-amber-15k.png) |

| 主界面（1920×720） | 主界面（1024×600） |
| --- | --- |
| ![主界面 1920×720](docs/screenshots/android-main-1920x720.png) | ![主界面 1024×600](docs/screenshots/android-main-1024x600.png) |

| 设置首页（1920×720） | 设置首页（1024×600） |
| --- | --- |
| ![设置首页 1920×720](docs/screenshots/android-settings-1920x720.png) | ![设置首页 1024×600](docs/screenshots/android-settings-1024x600.png) |

### WinCE 车机版

适配 800×480 车机屏幕，与 Android 版共享相同布局逻辑、主题色体系与皮肤切换交互。

---

## 下载与安装

全部安装包与源码包统一发布于 [Latest Release](https://github.com/hsdcy/GPSSpeed/releases/latest)（v1.0）：

| 发布文件 | 平台 | 说明 |
| --- | --- | --- |
| `GPSSpeed-AndroidCompat-v1.0.apk` | Android | 安卓兼容版安装包 |
| `GPSSpeed-AndroidCompat-v1.0-source.zip` | Android | 安卓兼容版完整源码包 |
| `GPSSpeed-WinCECar-v1.0.zip` | WinCE | WinCE 车机版完整包 |

### Android 兼容版

1. 安装 `GPSSpeed-AndroidCompat-v1.0.apk`（包名 `com.gpsspeed.app`，版本 `v1.0 · Build 10`）。
2. 首次启动请授予 **定位权限（精确位置）** 与 **通知权限**（Android 13+）。
3. 使用 WiFi 检测时按系统提示授予 **附近设备（NEARBY_WIFI_DEVICES）**；使用 SIM 卡检测时授予 **电话状态（READ_PHONE_STATE）**。拒绝授权不会崩溃，页面会提示受限并展示可读信息。
4. 如设备已存在不同签名或不同包名的同款安装，请先卸载后再安装。

### WinCE 车机版

1. 解压 `GPSSpeed-WinCECar-v1.0.zip`，按包内 `使用说明.md` 修改 `config.ini` 中的 GPS 串口（COM）与波特率。
2. 将整个 `GPS测速_WinCE车机_v1.0` 文件夹复制到存储卡根目录或内置存储的任意可写目录。
3. 运行 `GPSSpeed.exe` 启动主程序，运行 `CarEntry.exe` 进入设置。
4. 程序以 ARMv4T 为指令集基线，兼容 ARMv4T–ARMv7 车机，无需额外 DLL。

---

## WinCE：SD 卡命名与内置导航目录替换规则

### 不同车机的存储卡命名

WinCE 车机对存储卡的挂载名称并不统一，常见目录名包括：

- `Storage Card`、`Storage Card2`
- `SDMMC`、`SD Card`
- `Hard Disk`、`USB Disk`
- `Storage`、`MMC`，或中文 `存储卡`、`SD卡`

安装时请以车机资源管理器中**实际显示的目录名**为准。本程序所有配置、统计与日志均采用**程序同目录相对路径**读写，因此可直接将 `GPS测速_WinCE车机_v1.0` 文件夹放在任意可写存储卡根目录，例如 `\Storage Card\GPS测速_WinCE车机_v1.0\`、`\SDMMC\GPS测速_WinCE车机_v1.0\` 或 `\Storage Card2\GPS测速_WinCE车机_v1.0\`，无需修改路径配置。内置存储常见名称为 `ResidentFlash`、`NandFlash`、`MyFlash`、`内置存储` 等，同样以资源管理器实际显示为准，并确认目标目录可写。

### 内置导航文件夹重命名与替换

若车机开机后固定启动内置导航，可按以下规则将导航目录替换为 GPS测速。**操作前请先备份原导航文件夹与启动配置。**

| 原导航目录（示例） | 原启动程序（示例） | 备份目录名 | 替换后目录名 | 替换后主程序名 |
| --- | --- | --- | --- | --- |
| `MobileNavigator` | `MobileNavigator.exe` | `MobileNavigator_bak` | `MobileNavigator` | `MobileNavigator.exe` |
| `NaviOne` | `NaviOne.exe` | `NaviOne_bak` | `NaviOne` | `NaviOne.exe` |
| `RtNavi` | `RtNavi.exe` | `RtNavi_bak` | `RtNavi` | `RtNavi.exe` |
| `CarelandNavi` | `CarelandNavi.exe` | `CarelandNavi_bak` | `CarelandNavi` | `CarelandNavi.exe` |
| `MyNavi` | `MyNavi.exe` | `MyNavi_bak` | `MyNavi` | `MyNavi.exe` |

操作步骤：

1. 在车机资源管理器中确认原导航目录名、启动 exe 名与启动路径（部分品牌也可能使用 `Navi`、`Navigation` 等名称，以实际为准）；
2. 将原导航文件夹整体重命名为 `原目录名_bak`；
3. 将整个 `GPS测速_WinCE车机_v1.0` 文件夹重命名为原导航目录名，并放到原导航所在位置（存储卡根目录或内置存储同级目录）；
4. 将文件夹内的 `GPSSpeed.exe` 重命名为车机启动项实际指向的主程序名（如 `MobileNavigator.exe`）；`CarEntry.exe` 保持原名，用于进入设置；
5. 车机启动脚本、`NaviShell.ini`、快捷方式或注册表启动路径保持原样即可（例如原指向 `\SDMMC\MobileNavigator\MobileNavigator.exe` 或 `\ResidentFlash\MobileNavigator\MobileNavigator.exe` 的无需改路径）；
6. 恢复原导航：将当前替换目录改名或移走，把 `原目录名_bak` 改回原目录名，并还原其中的原启动程序。

> 提示：不同车机的开机引导方式不同，修改前务必记录原始目录名、exe 名与启动路径；也可以不替换原导航，直接将车机启动项路径改为 `GPSSpeed.exe`。

---

## 仓库结构

```text
.
├─ android/                 Android 源码工程（纯 Java + Android SDK）
│  ├─ app/src/main/java/    主界面、设置、GNSS 服务、字库等
│  ├─ app/src/main/assets/  主题背景、开机画面、字库、静态地球图
│  ├─ tools/                资源生成、预览渲染与布局断言脚本
│  └─ build.sh              JDK 17 + Android SDK 36 直编脚本
├─ wince/                   WinCE 6.0 C 源码、图标资源与编译说明
├─ docs/screenshots/        README 预览截图
├─ LICENSE                  MIT License
└─ README.md
```

---

## 构建

### Android 兼容版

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

## 说明

- 本项目源码采用 [MIT License](LICENSE)；项目中涉及的第三方字体与素材仍遵循各自原始许可证。
- 不同 Android 厂商 ROM 对 WiFi SSID/MAC、SIM 信息与传感器字段的开放程度不同，页面会在不可读时显示权限或系统限制提示。
- WinCE 车机硬件与 GPS 串口配置差异较大，首次使用请按 `config.ini` 说明确认 COM 口与波特率，并在修改存储卡或内置导航目录前做好备份。
- 关于详情页 GitHub 仓库地址：`https://github.com/hsdcy/GPSSpeed`。