# GPS测速（GPS Speedometer）

> 面向安卓手机 / 安卓车机与 WinCE 6.0 车机的离线 GPS 测速仪表盘应用。当前版本：**v0.8**（2026-12-21）。

本项目采用原生代码分别实现两个平台版本：**安卓兼容版**与 **WinCE 车机版**。安卓兼容版支持 3200×1440、2800×1260、2400×1080、1920×1080、1920×720、1024×600 六种分辨率与 10 套主题（共 60 张主题皮肤），WinCE 车机版适配 800×480；两者共享相同的视觉语言与核心功能，但不依赖网络，不采集、不上传用户数据。

## 预览

以下为 v0.8 最新界面预览（含新增 1920×720 / 1024×600 分辨率，以及主界面底栏、主题名、统计模块对齐与左栏轨道环收边修复）。

### 安卓兼容版

| 主界面（星夜蓝 2K） | 主界面（暖阳白 2K） |
| --- | --- |
| ![Android 主界面星夜蓝](docs/screenshots/android-main-2k-v08b.png) | ![Android 主界面暖阳白](docs/screenshots/android-main-light-2k-v08b.png) |

| 设置首页 | 硬件信息 |
| --- | --- |
| ![设置首页](docs/screenshots/android-settings-2k-v08.png) | ![硬件信息](docs/screenshots/android-hardware-2k-v08.png) |

| 关于详情（含 GitHub 仓库地址） | 主界面（琥珀橙 1.5K） |
| --- | --- |
| ![关于详情](docs/screenshots/android-about-2k-v08b.png) | ![主界面琥珀橙](docs/screenshots/android-main-amber-15k-v08b.png) |

| 主界面（星夜蓝 1920×720） | 主界面（星夜蓝 1024×600） |
| --- | --- |
| ![主界面 1920×720](docs/screenshots/android-main-wide-1920x720-v08b.png) | ![主界面 1024×600](docs/screenshots/android-main-mid-1024x600-v08b.png) |

| 设置首页（1920×720） | 设置首页（1024×600） |
| --- | --- |
| ![设置首页 1920×720](docs/screenshots/android-settings-wide-1920x720.png) | ![设置首页 1024×600](docs/screenshots/android-settings-mid-1024x600.png) |

### WinCE 车机版

| 主界面（v0.8 抗锯齿） | 关于详情（v0.8） |
| --- | --- |
| ![WinCE 主界面](docs/screenshots/wince-main-v08.png) | ![WinCE 关于详情](docs/screenshots/wince-about-v08.png) |

## 功能特性

- **主界面仪表盘**：七段数字时速、16 方位罗盘、海拔高度、卫星信号与定位状态、最高/平均时速、累计里程、行驶时间、日期/农历/节气/星座、秒级时间与十二时辰；顶栏日期与顶栏以下全部数值统一随当前主题强调色变化，亮度与七段时速一致。
- **幽灵位显示**：时速、时间、海拔、卫星数、统计区均保留固定位宽占位；统计区幽灵位按主题极暗显示，不干扰读数。
- **10 套主题皮肤**：星夜蓝、极光青、霓虹红、琥珀橙、萤火绿、暮光紫、月光银、玫瑰粉、晴空蓝、暖阳白；支持一键换肤并记忆上次主题。
- **GNSS / NMEA**：支持 NMEA0183 解析（GGA/RMC/VTG/GSV/GSA/ZDA）、卫星状态、在轨卫星图表与原始 NMEA 日志查看。
- **设置模块**：
  - 硬件信息：设备、系统、CPU、内存、存储、屏幕、电池、传感器、摄像头、WiFi/蓝牙/NFC 等详细识别；
  - 文件管理：路径浏览、分页、文本查看；
  - GNSS 检测 / NMEA 日志 / 在轨卫星；
  - WiFi 检测与 SIM 卡检测（权限不可读时如实提示，不伪造数据）；
  - 关于详情（含 GitHub 仓库地址 `https://github.com/hsdcy/GPS-Speedometer`）；
  - WinCE 版额外提供处理器性能排行等车机硬件诊断内容。
- **抗锯齿绘制**：安卓端原生画布圆角描边与离线预览 3× 超采样；WinCE 端像素级覆盖率 Alpha 混合抗锯齿。
- **统计断电保护**：统计数据定时落盘并使用主备双文件 + FNV-1a 校验，异常时自动回退备份。
- **离线与隐私**：安卓端未申请 `INTERNET` 权限；定位、WiFi、SIM 信息仅在本机展示，不读取 IMEI/IMSI/短信/通讯录。

## 平台版本

| 平台 | 系统要求 | 分辨率适配 | 界面技术 |
| --- | --- | --- | --- |
| 安卓兼容版 | Android 6.0–17（minSdk 23 / targetSdk 36） | 3200×1440（2K）、2800×1260（1.5K）、2400×1080（手机 1080P）、1920×1080（车机 1080P）、**1920×720（8:3 超宽屏）**、**1024×600** | 原生 Java Canvas + AAFN 3.2× 抗锯齿字库 |
| WinCE 车机版 | WinCE 6.0，ARMv4T 指令集基线，兼容 ARMv4T–ARMv7 | 800×480 | 原生 C + GAPI/GDI 位图缓冲 + 自绘抗锯齿 |

## 下载与安装

安装包与源码压缩包发布于仓库的 [Releases](../../releases) 页面：

- `GPS-Speedometer-Android-v0.8.apk` — 安卓兼容版安装包
- `GPS-Speedometer-WinCE-v0.8.zip` — WinCE 车机版完整包
- `GPS-Speedometer-WinCE-v0.8-upgrade.zip` — WinCE 车机版升级包（仅程序/字库/说明）
- `GPS-Speedometer-Android-v0.8-source.zip` — 安卓兼容版源码压缩包

也可以直接从 [v0.8 Release](https://github.com/hsdcy/GPS-Speedometer/releases/tag/v0.8) 下载以上全部附件。

注意事项：

- 安卓版包名为 `com.gpsspeed.app`，使用新签名；旧包名的历史版本需先卸载，再安装 v0.8。
- WinCE 版解压后按 `使用说明.md` 修改 `config.ini` 的 GPS 串口/波特率，再复制到车机存储卡。
- WinCE 版一份 exe 兼容 ARMv4T–ARMv7，不需要额外 DLL。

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
├─ CHANGELOG.md             版本更新记录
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

签名密钥不会提交到仓库；脚本默认在本地 `keystore/gpsspeed.jks` 自动生成开发密钥，也可以通过 `GPSSPEED_KEYSTORE` 与 `GPSSPEED_KS_PASS` 指定正式签名。

`tools/render_preview.py` 可按 Java 布局坐标离线渲染多分辨率预览，`tools/check_layout.py` 用于执行布局与字形覆盖断言。

### WinCE 车机版

使用 cegcc（`arm-mingw32ce-gcc 4.4.0`）交叉编译，目标基线 `-march=armv4t -mtune=arm920t -marm -mfloat-abi=soft`。完整编译命令与兼容性自检见 [`wince/编译说明.txt`](wince/编译说明.txt)。

## 更新日志

### v0.8（2026-12-21）

- 双平台版本号统一重置为 **0.8**，并按平台拆分发布名称与文案；
- 安卓兼容版新增 **1920×720** 与 **1024×600** 两种分辨率：主界面与设置页全套适配，新增 20 张主题皮肤与 2 张设置背景（共 60 张皮肤 + 6 张设置背景）；
- 安卓兼容版修复主界面底栏图标/经纬度文字垂直居中、右栏主题名居中，时速统计模块图标/标签/数值/单位全部收进内板边框内并逐行居中；
- 清除源码与界面中的旧品牌字样，安卓包名调整为 `com.gpsspeed.app`；
- 设置首页改版：去掉顶栏时间日期，统一 6 个功能卡片，并为设置页加入返回箭头；
- 硬件识别扩展、WiFi/SIM 检测、GNSS 检测与在轨卫星整合、关于详情；
- 主界面幽灵位、主题色罗盘、统计断电保护与定位缓存修复；
- 双平台几何图形与底栏图标抗锯齿优化；
- 源码文件夹名称同步为最终 APP 打包名称。

完整更新详情见 [CHANGELOG.md](CHANGELOG.md)。

## 说明

- 本项目源码采用 [MIT License](LICENSE)；项目中涉及的第三方字体/素材仍遵循各自原始许可证。
- 不同安卓厂商 ROM 对 WiFi SSID/MAC、SIM 信息与传感器字段的开放程度不同，页面会在不可读时显示权限或系统限制提示。
- WinCE 车机硬件与 GPS 串口配置差异较大，首次使用请按 `config.ini` 说明确认 COM 口与波特率。