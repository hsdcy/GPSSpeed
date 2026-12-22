# 更新日志

所有版本发布记录统一发布于 [GitHub Releases](https://github.com/hsdcy/GPSSpeed/releases/latest)，项目主页更新日志页面：[https://hsdcy.github.io/GPSSpeed/changelog.html](https://hsdcy.github.io/GPSSpeed/changelog.html)。

## v2.1 · 2026-12-23

### 竖屏体验与屏幕安全区
- Android 竖屏移除地球与地球轨道环，罗盘（方向指示）在中间面板居中并放大（19.5:9 半径由 92 提升至 132）；重新生成竖屏 6 种比例 × 10 套主题共 60 张背景图。
- Android 手机横竖屏与设置页统一接入 `WindowInsets` / `DisplayCutout` 安全区：自动避让挖孔、刘海、系统栏、手势区与大 R 角，并增加最小呼吸边距；安全区外使用皮肤边缘采样色渐变背景，不拉伸、无黑边。
- 荣耀 Magic9 标准版竖屏下日期避开前摄挖孔，底部按钮抬升至安全区内，整体等比缩小约 91%，左右与底部留白完整显示大 R 角屏幕边框。
- Android 横屏手机各比例同步接入安全区适配；车机/宽屏/4:3 固定画布保持 contain 不变。

### 统计模块全平台统一
- Android 竖屏、Android 横屏各比例与 WinCE 车机版统一统计显示规则：自然数字（去除前导幽灵零）、数值右对齐、单位固定列、行驶时间显示为 `00:09 时:分`，无有效数据时显示 `--`。
- 统计数值改为低一档的柔和冷白（暗色主题约 `#D4E0EF`，浅色主题用墨蓝），主车速保持纯白；竖屏适度上移车速标题并把数码管高度 102→98，使主车速与统计内板间距由约 4 增至约 13 个设计单位。
- WinCE 皮肤底图清理旧冒号圆点，重新生成包含 `时:分` 字形的 `font.dat`；新增 `config.ini` 的 `screen_margin=0..60` 可配置屏幕安全边距，适配大 R 角/过扫描工控屏。

### 版本与发布
- 版本升级至 v2.1（Android `versionCode 21 / versionName 2.1`，WinCE 关于页 `v2.1`）。
- 发布文件统一命名为 `GPSSpeed-v2.1-android.apk`、`GPSSpeed-v2.1-android-source.zip`、`GPSSpeed-v2.1-wince.zip`，仅保留最新 v2.1 发布记录。
