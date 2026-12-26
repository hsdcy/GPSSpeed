# GPS测速 (GPS Speed)

[简体中文](README.md) | English

**GPSSpeed** is an offline GPS digital speedometer HUD for Android phones (16:9–21:9, portrait & landscape), Android head units (16:9 / 8:3 / 5:3) and WinCE 6.0 head units (800×480 design canvas, proportionally scaled on larger screens). Android is built with native Java Canvas, WinCE with native C + GDI; both run without any network or third-party service.

The interface uses a high-contrast HUD language: seven-segment speed with dim ghost leading digits, a three-column instrument layout in landscape / head-unit mode and a vertical layout with an enlarged centered compass in Android portrait. It ships with 8 themes and 136 responsive background images; backgrounds keep only smooth gradients, broad soft glows and fine star dots (dark themes), with no hard-edged bars, fog strips, cloud blobs or rings. Every button, chip and toggle on the main screen and all Settings pages shares the capsule-glass finish. Landscape / head-unit views include a static Earth with a location marker and a 16-point compass with a compass heading angle; WinCE adds 8 matching boot screens, generated from the same source as the Android legacy canvas.

Trip statistics use timed flushing, dual-slot in-place writes and an FNV-1a checksum, keeping totals and the last trip across power cycles by default. Android does not request `INTERNET`; location, satellites, WiFi/SIM data (serial port and baud detection on WinCE) and files are handled on-device, with no data collected or uploaded. Supports Android 6.0–17 and WinCE 6.0 (ARMv4T–ARMv7); 16:10 / 4:3 tablets are not supported.

**Version**: v2.3.4 · **Platforms**: Android 6.0+ / WinCE 6.0 (ARMv4T and above) · **License**: MIT License

[Website](https://hsdcy.github.io/GPSSpeed/index.en.html) · [Latest release](https://github.com/hsdcy/GPSSpeed/releases/latest) · [Changelog](https://hsdcy.github.io/GPSSpeed/changelog.en.html) · [GitHub repository](https://github.com/hsdcy/GPSSpeed)

[![Release](https://img.shields.io/github/v/release/hsdcy/GPSSpeed?style=flat-square&color=22c8f0&label=release)](https://github.com/hsdcy/GPSSpeed/releases/latest)
[![Downloads](https://img.shields.io/endpoint?url=https%3A%2F%2Fhsdcy.github.io%2FGPSSpeed%2Fdata%2Fbadge-downloads.json)](https://hsdcy.github.io/GPSSpeed/index.en.html#stats)
[![Visitors](https://img.shields.io/endpoint?url=https%3A%2F%2Fhsdcy.github.io%2FGPSSpeed%2Fdata%2Fbadge-visitors.json)](https://hsdcy.github.io/GPSSpeed/index.en.html)
[![Platform](https://img.shields.io/badge/platform-Android%206%E2%80%9317%20%C2%B7%20WinCE%206.0-0ea5e9?style=flat-square)](#platform-and-specifications)
[![License](https://img.shields.io/github/license/hsdcy/GPSSpeed?style=flat-square&color=3ee0a0)](LICENSE)

> The project site offers full UI previews, **bilingual pages (Chinese / English)**, **visitor and download statistics** (including country/region distribution without storing raw IPs), and a web changelog: [hsdcy.github.io/GPSSpeed](https://hsdcy.github.io/GPSSpeed/index.en.html).

---

## Features

### Live speed HUD
- Seven-segment live speed with fixed-width, low-contrast ghost placeholders; leading zeros dim below 100 km/h and stat ghosts are dimmer still, keeping the main reading clear
- Four trip stats — max speed, average speed, current distance, driving time — with natural digits, right-aligned values and fixed unit columns; `--` when no valid data is available
- 16-point compass: center direction text plus a compass heading angle (`015°`, dim leading zero; no fix shows `--` / `---°`); low-pass heading filtering while moving, ±3° hysteresis on 16-point switches, and holds the last valid heading below 3 km/h; never fakes “North” without a fix
- Landscape / head-unit views show a high-resolution static Earth with a projected Earth location marker (subtle breathing halo on Android when fixed, static on WinCE); Android portrait removes Earth and keeps only the enlarged centered 16-point compass
- Satellite count and fix status (used-in-fix count when fixed), live altitude; both use natural digits, with `m` matching the weight/baseline of “已定位 / Fixed” and right-aligned
- Date, lunar date, solar term, constellation, second-level time, double-hour (十二时辰) and live latitude/longitude; long-press the speed area for 1.2 s to clear trip stats and prevent accidental touches
- Overspeed alert: both platforms require speed above limit +2 km/h for 1 second before entering overspeed and clear below limit −2 km/h; presets Off / 30 / 40 / 50 / 60 / 70 / 80 / 100 / 120 km/h; beep pulse / voice / off (red digits + vibration only) with preview
- Speed basis: real GPS speed by default (ratio 100.0% / offset 0). When needed, both platforms offer ratio (±10%, 0.5% step) + fixed offset (±5 km/h, 1 km/h step) calibration, which also applies to overspeed alerts, max/average speed and distance

### Themes, backgrounds and cross-platform UI
- **8 themes**: Starry Blue, Neon Red, Amber Orange, Firefly Green, Twilight Purple, Moonlight Silver, Sky Blue, Warm White; old Aurora Cyan migrates to Starry Blue and old Rose Pink to Neon Red
- **136 responsive backgrounds**: Android has 8 themes × 17 resolution groups (15 responsive canvases), covering 16:9 / 18:9 / 19:9 / 19.5:9 / 20:9 / 21:9 portrait and landscape, head units 16:9 / 8:3 / 5:3, 1024×600 and a 5:3 legacy fallback; WinCE has 8 skins at 800×480; Android also has 12 Settings backgrounds (6 landscape + 6 portrait)
- **Clean background rule**: only smooth three-stop gradients, broad soft glows and tiny star dots (dark themes only) — no hard-edged bars, fog strips, cloud blobs, light beams or rings; faint triangular dithering before 8-bit quantization suppresses visible gradient banding
- **3 theme effects**: Standard glass / Neon glow / Minimal matte, identical on both platforms and tuned for all 8 dark and light themes
- **Unified capsule-glass buttons**: Settings / Exit / Theme on the main screen, plus back / refresh / search, action buttons, file chips and toggles on every Settings page, share a capsule shape (corner radius = half height) with outer glow, translucent theme fill, double stroke and top highlight (low-saturation grey-blue when disabled), identical on Android and WinCE
- **Cross-platform visual unity**: satellite icon, top-bar gear / power, compass needle, bottom lat/lon divider, 8 Settings home icons and file-list icons share geometry and palette (see [docs/UI_STYLE.md](docs/UI_STYLE.md)); module priority is Time → Theme → Satellites → Altitude → Lat/Lon
- **Responsive layout & safe areas**: Android main screen and Settings pages use `WindowInsets` / `DisplayCutout` to avoid punch-holes, notches, system bars, gesture areas and large corners with minimum margins; on Honor Magic9 1236×2664 portrait the date clears the front camera cutout and the UI scales to about 91%; 16:10 / 4:3 tablets are not supported
- **WinCE boot screens**: each of the 8 themes has a refined 800×480 boot screen (three-level text layout, old capsule frame removed, ~38px bottom safe margin, dwell time set by `splash_ms`); Android uses the system launch screen
- **Appearance differences**: Android offers three display modes (Standard / Night 35% / HUD mirror) plus an Auto night toggle (35% brightness from 19:00 to 07:00; selecting a mode manually exits auto); WinCE uses standard brightness but still offers all 8 dark/light themes and 3 theme effects

### GNSS and NMEA
- Full NMEA0183 parsing: GGA, RMC, VTG, GSV, GSA, ZDA
- Satellite page with a live SNR bar chart, constellation / band table, SNR readout and raw NMEA log
- Android uses system GNSS and degrades gracefully when permissions are limited; the GNSS page shows HDOP and a weak-signal hint (HDOP > 5 or too few used satellites)
- WinCE auto-detects the COM port and baud rate (9600 → 4800 → 19200 → 38400 → 115200 with fallback) and offers a Manual dialog on GNSS Detection to set COM1–COM9 and common baud rates in `config.ini`; Satellite Status shows HDOP and weak-signal hints alongside the NMEA data watchdog and graded serial errors

### Settings and diagnostics
- **Android (8 entries)**: Trip Stats, GNSS, Advanced, File Manager, Hardware, WiFi, SIM, About
- **WinCE (8 entries)**: Trip Stats, GNSS, Advanced, File Manager, Hardware, About, WinCE Desktop, Exit Settings; plus a processor benchmark ranking
- **Advanced (Android 6 cards / WinCE 4 cards)**: Speed alert (Off / 30 / 40 / 50 / 60 / 70 / 80 / 100 / 120 km/h, red digits + vibration, 1 s debounce + ±2 km/h hysteresis; alarm sound: beep / voice / off·vibe with preview), GPS filter (Standard / Smooth / Responsive), Speed calibration (ratio + offset), Android only: Speed units, Display mode & theme effects (with Auto night), Language / 语言. Subtitles: Android “Alert · Filter · Calib · Display · Language”; WinCE “Alert · Filter · Calib · Theme”
- **Trip Stats**: Current trip / Totals / Recent Trips cards (the last 5 trips live in `history.dat`, tap to cycle), “Archive current”, “Clear current”, “Clear totals” and `stats.csv` export (unified four-column `section,metric,value,unit`, including recent-trip rows); totals and last trip survive power cycles / reboots by default, the current trip archives after reboot, with optional “Auto-archive after 10 min parked” (off by default; WinCE `auto_archive=1`) and “Clear all stats on reboot” (WinCE `stats_clear_on_boot=1`)
- **About**: version, platform, themes, core features, privacy notes, build info and GitHub repository URL (Android also shows package name; WinCE adds hardware performance notes); Android shows the same complete facts in portrait and landscape, wrapping long values to two lines in portrait
- **Feedback**: on Android, About → Feedback opens the GitHub Issue form prefilled with version / device, copies the diagnostic template and exports `feedback.txt` to the app folder (browser only, nothing uploaded); on WinCE the same row exports `feedback.txt` for upload from a PC

### Data reliability and privacy
- Trip stats flush on a timer (every 5 s while moving, 15 s when stationary; skipped when unchanged). Android uses `stats.dat` / `stats.bak` in-place dual-slot writes; WinCE main and settings apps use the same dual-slot in-place scheme with FNV-1a checksum, always keeping one valid slot; the recent 5 trips live in a separate `history.dat` (176 bytes, FNV-1a, low-frequency writes on archive); distance and time freeze while GPS is lost, and abnormal jumps (NaN / negative / over 400 km/h) are rejected
- Android does **not** request `INTERNET`; location, WiFi and SIM data stay on-device, with no IMEI, IMSI, SMS or contacts access. `READ_PHONE_STATE` is requested only when entering SIM Detection for SIM state, carrier, network type and signal strength, with graceful fallback if denied
- Android settings and stats live in app-private storage; `stats.csv` export and File Manager use public storage / all-files access on demand and only touch files the user browses or selects
- WinCE config, stats and logs use paths relative to the program directory with no fixed drive letter; `screen_margin=0..60` in `config.ini` adapts to large corner radii and overscan panels

---

## Platform and specifications

| Item | Android | WinCE |
| --- | --- | --- |
| OS | Android 6.0–17 (minSdk 23 / targetSdk 36) | WinCE 6.0 |
| CPU baseline | ARM / mainstream Android devices | ARMv4T, compatible with ARMv4T–ARMv7 |
| Resolution | Phones 16:9–21:9 portrait & landscape (720p, 1080p, 1.5K, 2K); head units 1920×1080, 1920×720, 1024×600; main UI follows gravity, settings adapt to orientation (single column in portrait); cutout/large-corner safe areas; 16:10 / 4:3 tablets not supported | 800×480 design canvas, scaled and centered on larger screens; `screen_margin` safe margin |
| UI stack | Native Java Canvas + 3.2× anti-aliased font | Native C + GDI back buffer + custom anti-aliasing |
| Package / entry | `io.github.hsdcy.gpsspeed` | `GPSSpeed.exe` (settings `CarEntry.exe`) |
| Data storage | Stats in app-private storage with power-safe flushing (totals kept by default, can clear on boot); `stats.csv` export and File Manager use public storage / all-files access on demand | Paths relative to program folder (`stats_clear_on_boot` default 0 keeps stats; 1 clears all) |
| Themes | 8 themes + 3 theme effects | 8 themes + 3 theme effects |
| Boot screen | System launch screen (no custom boot text) | 8 themed boot screens (~2.2 s, configurable via `splash_ms`) |
| Earth / Compass | Earth location marker + unified finish + breathing halo when fixed; compass heading angle + debounce | Earth location marker + unified finish (static); compass heading angle + debounce |
| Speed units | km/h · mph · knots | km/h |
| Speed calibration | Ratio ±10% + fixed offset ±5 km/h | Ratio ±10% + fixed offset ±5 km/h |
| Night dim / HUD mirror | Supported (Standard / Night 35% / HUD mirror / Auto night 19:00–07:00) | Not supported (standard brightness only; all 8 dark/light themes and 3 theme effects available) |
| Language | Chinese / English | Chinese |
| Diagnostics | System GNSS + satellite bar chart + HDOP/weak-signal hints + permission fallback | COM port / baud auto-detect with manual override + HDOP/weak-signal hints + NMEA watchdog + satellite bar chart |

---

## Screenshots

| Main · Starry Blue (2K) | Main · Warm White (2K) |
| --- | --- |
| ![Main Starry Blue](docs/screenshots/android-main-starry-2k.png) | ![Main Warm White](docs/screenshots/android-main-light-2k.png) |

| Main · Amber Orange (1.5K) | Main (1920×720) |
| --- | --- |
| ![Main Amber Orange](docs/screenshots/android-main-amber-15k.png) | ![Main 1920×720](docs/screenshots/android-main-1920x720.png) |

| Honor Magic9 · Portrait (1236×2664) | Honor Magic9 · Landscape (2664×1236) |
| --- | --- |
| ![Honor Magic9 portrait](docs/screenshots/android-main-honor-magic9-portrait.png) | ![Honor Magic9 landscape](docs/screenshots/android-main-honor-magic9-landscape.png) |

| Main (1024×600) | Settings home (2K) |
| --- | --- |
| ![Main 1024x600](docs/screenshots/android-main-1024x600.png) | ![Settings 2K](docs/screenshots/android-settings-2k.png) |

| Settings home (1920×720) | Settings home (1024×600) |
| --- | --- |
| ![Settings 1920x720](docs/screenshots/android-settings-1920x720.png) | ![Settings 1024x600](docs/screenshots/android-settings-1024x600.png) |

| Hardware info (2K) | WinCE 6.0 main screen (offline render, shared canvas) |
| --- | --- |
| ![Hardware info](docs/screenshots/android-hardware-2k.png) | ![WinCE main screen](docs/screenshots/wince-main-800.png) |

| WinCE 6.0 settings home (emulator capture) |
| --- |
| ![WinCE settings home](docs/screenshots/wince-settings-800.png) |

---

## Download and installation

All release files are published under [Latest Release](https://github.com/hsdcy/GPSSpeed/releases/latest) (v2.3.4):

| File | Platform | Description |
| --- | --- | --- |
| `GPSSpeed-v2.3.4-android.apk` | Android | Android APK |
| `GPSSpeed-v2.3.4-android-source.zip` | Android | Full Android source archive |
| `GPSSpeed-v2.3.4-wince.zip` | WinCE | WinCE head-unit runtime package (source excluded) |

### Android

1. Install `GPSSpeed-v2.3.4-android.apk` (package `io.github.hsdcy.gpsspeed`, version `2.3.4`); the main screen follows gravity between portrait/landscape and settings adapt to orientation (single column in portrait).
2. On first launch, grant **Location (precise)** and **Notifications** (Android 13+).
3. WiFi Detection requests **Nearby devices (NEARBY_WIFI_DEVICES)**; SIM Detection requests **Phone state (READ_PHONE_STATE)** (used only for SIM state, carrier, network type, and signal strength — never IMEI/IMSI/phone number/call logs). Denial never crashes the app: the page shows a limited-access notice and the readable fields.
4. **Upgrade note**: the current release keeps the same package name and signature, so it can overwrite-install while keeping settings and stats; older builds with a different package name must be uninstalled first.
5. Totals and the last 5 trips survive restarts by default; the current trip archives after restart and the Recent Trips card cycles on tap. Optional switches: “Auto-archive after 10 min parked” and “Clear all stats on reboot”.

### WinCE

1. Extract `GPSSpeed-v2.3.4-wince.zip` and follow `使用说明.md` inside to set the GPS COM port and baud rate in `config.ini`; for large corner radii or overscan panels, set `screen_margin=12..24`.
2. Copy the entire `GPS测速_WinCE车机_v2.3.4` folder to the root of a storage card or any writable directory.
3. Run `GPSSpeed.exe` for the main app and `CarEntry.exe` for settings.
4. The binaries target ARMv4T and run on ARMv4T–ARMv7 head units without extra DLLs.

---

## WinCE deployment notes

### Storage card names

WinCE head units mount storage cards under different names, including `Storage Card`, `Storage Card2`, `SDMMC`, `SD Card`, `Hard Disk`, `USB Disk`, `Storage`, `MMC`, or Chinese `存储卡` / `SD卡`. Use the name shown in the head unit’s file manager. All config, stats, and logs are read/written relative to the program directory, so the folder can be placed anywhere writable, e.g. `\Storage Card\GPS测速_WinCE车机_v2.3.4\`, `\SDMMC\GPS测速_WinCE车机_v2.3.4\`, or `\Storage Card2\GPS测速_WinCE车机_v2.3.4\`. Internal storage names such as `ResidentFlash`, `NandFlash`, `MyFlash`, or `内置存储` may also appear; confirm writability.

### Replacing the built-in navigation folder

If the head unit always launches built-in navigation, you can swap its folder for GPS测速. **Back up the original navigation folder and startup config first.**

| Original folder (example) | Original exe (example) | Backup folder | Replacement folder | Replacement exe |
| --- | --- | --- | --- | --- |
| `MobileNavigator` | `MobileNavigator.exe` | `MobileNavigator_bak` | `MobileNavigator` | `MobileNavigator.exe` |
| `NaviOne` | `NaviOne.exe` | `NaviOne_bak` | `NaviOne` | `NaviOne.exe` |
| `RtNavi` | `RtNavi.exe` | `RtNavi_bak` | `RtNavi` | `RtNavi.exe` |
| `CarelandNavi` | `CarelandNavi.exe` | `CarelandNavi_bak` | `CarelandNavi` | `CarelandNavi.exe` |
| `MyNavi` | `MyNavi.exe` | `MyNavi_bak` | `MyNavi` | `MyNavi.exe` |

Steps:

1. Confirm the original navigation folder name, startup exe name, and path in the head unit file manager (some brands use `Navi`, `Navigation`, etc.).
2. Rename the original folder to `原目录名_bak`.
3. Rename the extracted `GPS测速_WinCE车机_v2.3.4` folder to the original navigation folder name and place it in the same parent directory.
4. Rename `GPSSpeed.exe` inside to the exact exe name the head unit launches (e.g. `MobileNavigator.exe`); keep `CarEntry.exe` as-is for settings.
5. Leave startup scripts, `NaviShell.ini`, shortcuts, or registry launch paths unchanged.
6. To restore: move the replacement folder away, rename `原目录名_bak` back, and restore the original exe.

> Tip: boot mechanisms vary. Record the original folder name, exe name, and launch path before changing anything. You can also skip replacement and point the startup item directly to `GPSSpeed.exe`.

---

## Repository layout

```text
.
├─ android/                 Android project (pure Java + Android SDK)
│  ├─ app/src/main/java/    main UI, settings, GNSS service, fonts, etc.
│  ├─ app/src/main/assets/  theme backgrounds, fonts, static Earth image
│  ├─ tools/                asset generators, offline preview renderers, font & layout assertions
│  └─ build.sh              direct build script for JDK 17 + Android SDK 36
├─ wince/                   WinCE 6.0 C sources, icons, fonts, build notes
├─ docs/                    GitHub Pages site, changelog pages, and screenshots
│  ├─ index.html / index.en.html  bilingual home pages (auto language detection)
│  ├─ changelog.html / changelog.en.html  bilingual changelog pages
│  ├─ data/                 auto-synced visitor, country/region, and download stat JSON
│  ├─ assets/               favicon, share cover, and site script
│  ├─ screenshots/          UI previews and changelog page preview
│  └─ UI_STYLE.md           cross-platform visual spec (tokens, capsule buttons, icons, layout)
├─ tools/                   changelog page generators and site stats scripts
├─ .github/workflows/       CI validation (validate.yml) and scheduled stats sync (update-stats.yml)
├─ CHANGELOG.md / .en       bilingual changelog sources
├─ README.md                Chinese project intro
├─ LICENSE                  MIT License
└─ README_EN.md             this file
```

---

## Building

### Android

Requires JDK 17 and Android SDK 36 (build-tools 36.0.0, platforms/android-36):

```bash
cd android
ANDROID_SDK_ROOT=/path/to/android-sdk \
JAVA_HOME=/path/to/jdk17 \
bash build.sh
```

Signing keys are not committed; by default `build.sh` creates a local development key at `keystore/gpsspeed.jks`, or you can pass `GPSSPEED_KEYSTORE` and `GPSSPEED_KS_PASS` for a release key. `tools/render_preview.py` renders offline previews from the same layout coordinates as Java, and `tools/check_layout.py` runs layout and font-coverage assertions.

### WinCE

Cross-compiled with cegcc (`arm-mingw32ce-gcc 4.4.0`), baseline `-march=armv4t -mtune=arm920t -marm -mfloat-abi=soft`. Full commands and compatibility self-checks are in [`wince/编译说明.txt`](wince/编译说明.txt).

---

## Changelog

Changes in current version v2.3.4 (2026-12-26) are documented on the [English changelog page](https://hsdcy.github.io/GPSSpeed/changelog.en.html) and in [CHANGELOG.en.md](CHANGELOG.en.md).

![Changelog page preview](docs/screenshots/changelog-page.png)

---

## Feedback

- **Bug reports**: fill in the [bug report form](https://github.com/hsdcy/GPSSpeed/issues/new?template=bug_report.yml) (platform, version, device and screen, steps, logs/screenshots); the `bug` label is applied automatically.
- **Feature requests**: use the [feature request form](https://github.com/hsdcy/GPSSpeed/issues/new?template=feature_request.yml) or start a thread in [Discussions](https://github.com/hsdcy/GPSSpeed/discussions).
- **In-app entry**: on Android, Settings → About → Feedback opens the prefilled form in the browser (the app uploads nothing); on WinCE, the same row exports `feedback.txt` (version, screen, config summary and a report template) to the program folder so it can be attached from a PC.
- The website feedback section also has a "Copy report template" button: <https://hsdcy.github.io/GPSSpeed/index.en.html#feedback>.
- Please search existing issues first and never include plate numbers, exact addresses or IMEI in a report.

## Privacy and license

- The app runs fully offline: Android does not request `INTERNET` and no app data is collected or uploaded. Location and notification permissions support foreground GPS speed measurement and its persistent notification; `READ_PHONE_STATE` is requested only when entering SIM Detection for SIM state, carrier, network type, and signal strength — never IMEI, IMSI, phone number, or call logs; public storage / all-files access is used only for File Manager and exporting `stats.csv`.
- Website statistics are anonymous aggregates: downloads come from GitHub Releases, repository traffic from GitHub’s official API, visits from a cookieless anonymous session counter, and country/region stats store only two-letter codes — visitor IPs are never stored or displayed.
- Website statistics are anonymous counts: downloads come from GitHub Releases, repository traffic from GitHub's official traffic API, homepage visits from a cookie-less serverless counter, and country/region stats store only two-letter country codes — visitor IPs are never stored or displayed.
- Source code is licensed under [MIT License](LICENSE); third-party fonts and assets follow their original licenses.
- Android vendors vary in exposing WiFi SSID/MAC, SIM info, and sensors; the UI shows a permission or system-limit notice when a field is unavailable.
- WinCE head-unit hardware and GPS serial settings vary widely; confirm the COM port and baud rate in `config.ini` on first use and back up any storage card / built-in navigation folder before changes.
- GitHub repository: `https://github.com/hsdcy/GPSSpeed`.