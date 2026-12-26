# 更新日志

所有版本发布记录统一发布于 [GitHub Releases](https://github.com/hsdcy/GPSSpeed/releases/latest)，项目主页更新日志页面：[https://hsdcy.github.io/GPSSpeed/changelog.html](https://hsdcy.github.io/GPSSpeed/changelog.html)。

> 仅保留当前最新版本（v2.3.4）的更新日志与升级提示；历史版本发布记录不再展示。

## v2.3.4 · 2026-12-26

### 功能新增
- **最近 5 次行程与停车自动归档**：新增 `history.dat`（最新在前），统计页点按「最近行程」卡片循环查看，升级后用旧「上次行程」补第一条；新增「停车 10 分钟自动归档」开关（默认关，WinCE `auto_archive=1`）。
- **自动夜间亮度**：Android「显示与主题」弹窗新增「自动夜间」胶囊，19:00–07:00 自动 35% 亮度，手动选择显示模式即退出自动。
- **WinCE 手动串口兜底**：GNSS 检测页新增「手动」弹窗，可直接选择 COM1–COM9 与 4800/9600/19200/38400/115200 并写入 `config.ini`，自动检测失败或缺少配置文件时仍可保存。
- **GNSS 弱信号提示与反馈导出**：Android GNSS 页、WinCE 卫星状态页同步显示 HDOP 与黄色弱信号提示；Android 问题反馈额外导出 `feedback.txt` 到应用目录。

### 修复与一致性
- **Android 英文界面补齐**：补全速度校准、显示与主题、报警音试听、文件管理、卫星图例、通知等 45+ 条翻译，消除 `Standard玻璃` 等半翻译输出；新增 `check_lang.py` 校验译文覆盖与关键宽度。
- **NMEA / Location 融合修复**：有效 GGA/RMC 无条件刷新定位时间，修复仅 GGA / 无速度设备定位闪断；仅 RMC 有速度或 VTG 被采用时抑制 Location 速度；WinCE 同步修正 GGA 刷新。
- **超速与稳定性加固**：双端统一持续超限 +2 km/h 满 1 秒触发、低于限速 −2 km/h 解除，预设扩展为 30/50/70 等 9 档，关闭态标注「关闭·仅振动」；Android 修复前台服务权限异常，并改用 `BOOT_COUNT` 判定重启。
- **CSV 与文档对齐**：Android 导出统一为 `stats.csv` 四列 `section,metric,value,unit`（含最近行程行）；修正 README 高级设置卡片数（Android 6 / WinCE 4）与 WinCE 定位超时（3 秒）等关联表述。

### 升级提示
- **Android 覆盖升级**：包名与签名不变，`versionCode 35`（`versionName 2.3.4`）；设置与统计保留，首次运行自动生成 `history.dat`。
- **WinCE 覆盖升级**：程序名与配置键兼容，覆盖旧目录即可；`history.dat` 运行后自动生成，`config.ini` 可设 `auto_archive=1`。
- **发布包与双端同步**：WinCE 运行包仅含运行文件（不含源码）；Android / WinCE 同步更新版本号、文档、主页、更新日志与 GitHub Release。
