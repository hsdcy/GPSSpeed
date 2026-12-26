# GPS测速 (GPS Speed)

[简体中文](README.md) | English

An offline GPS digital speedometer HUD for Android phones (16:9–21:9, portrait & landscape), Android head units (16:9 / 8:3 / 5:3), and WinCE 6.0 head units.

The Android app uses a high-contrast HUD language: large seven-segment speed with dim ghost digits, capsule-glass buttons across the main screen and every settings page (corner radius = half of height), 8 themes and 136 responsive background images, a centered enlarged compass in portrait, and a three-column instrument layout in landscape. The WinCE 6.0 version uses an 800×480 design canvas (proportionally scaled and centered on larger screens) with the same three-column hierarchy, theme palette, capsule-glass buttons, and icon geometry as Android; its background skins are generated from the same source as the Android legacy canvas. Both apps run fully offline — native Java on Android and native C (GDI) on WinCE — with the foreground kept awake, debounced settings entry, and swipe paging in file manager / text viewer / hardware info. No user data is collected or uploaded. Android settings adapt to orientation (single-column in portrait); 16:10 and 4:3 tablets are not supported.

**Version**: v2.3.3 · **Platforms**: Android 6.0+ / WinCE 6.0 (ARMv4T and above) · **License**: MIT License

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
- Seven-segment live speed with fixed-width, low-contrast ghost placeholders so leading zeros never compete with the main reading
- 16-point compass with Chinese/English direction readout and heading pointer; the center also shows a precise compass heading angle (`015°`, leading zero dimmed; no-fix shows `--` / `---°`). No fake “North” heading when there is no fix
- Satellite count and fix status (used-in-fix count when fixed), live altitude; both use natural numbers without leading ghost zeros, altitude value right-aligned with a fixed gap before `m`, and the right edge of `m` aligned with “已定位 / Fixed”
- Trip stats — max speed, average speed, total distance, driving time — unified across platforms with natural digits, right-aligned values, fixed unit columns; driving time shows `00:09 h:m`, and `--` when no valid data
- Date, lunar date, solar term, constellation, second-level time, double-hour (十二时辰), and live latitude/longitude
- Long-press the speed area for 1.2 s to clear trip stats, preventing accidental touches; totals and last trip survive power-off/restart by default, while the current trip is archived as “Last trip” after restart. Distance and time freeze while GPS is lost. To clear everything on every boot, enable “Clear all stats on reboot (default off)” in Android Settings → Trip Stats, or set `stats_clear_on_boot=1` in WinCE `config.ini`

### Themes and visual design
- Unified app icon: deep navy background + cyan speed arc + white needle + green GPS dot; Android adaptive icon includes a monochrome layer
- 8 themes: Starry Blue, Neon Red, Amber Orange, Firefly Green, Twilight Purple, Moonlight Silver, Sky Blue, Warm White (old Aurora Cyan migrates to Starry Blue; old Rose Pink migrates to Neon Red)
- 136 responsive theme backgrounds on Android (17 resolution groups × 8 themes, covering 15 responsive canvases plus a 5:3 legacy fallback), spanning 16:9 / 18:9 / 19:9 / 19.5:9 / 20:9 / 21:9 landscape and portrait
- Safe-area adaptation: Android main screen and settings use `WindowInsets` / `DisplayCutout` to avoid punch-holes, notches, system bars, gesture areas, and large corner radii with minimum margins; on Honor Magic9 (1236×2664 portrait) the date avoids the front camera cutout and the UI scales to about 91% (48 backgrounds regenerated for 6 portrait ratios × 8 themes)
- Top bar uses capsule-glass Settings / Exit buttons (corner radius = half height), sharing the same base style as the bottom-right theme capsule (outer glow + translucent theme fill + double stroke + top highlight); icons fit 0.60h and stay vertically centered (Android portrait 54×46, phone landscape 44×36, 16:9 head unit & 1024×600 48×40; WinCE 44×36)
- Theme capsule on the main screen (bottom-right in landscape, centered below the time module in portrait) cycles through skins and remembers the choice
- **Unified capsule-glass buttons**: every button in the main screen (Settings / Exit / Theme) and all settings pages (Trip Stats, GNSS, NMEA log, Satellites, Advanced, File Manager, Hardware, WiFi / SIM, About, etc.) — back / refresh / search, actions, file chips, toggles — uses capsule shape + glass finish (outer glow + translucent theme fill + double stroke + top highlight); disabled state is low-saturation grey-blue, identical on Android and WinCE
- **Cross-platform visual unity**: satellite signal, top-bar gear, compass needle, bottom lat/lon divider, settings home icons, and file-list icons share the same geometry and palette on Android and WinCE (see [docs/UI_STYLE.md](docs/UI_STYLE.md)); module priority is Time → Theme → Satellites → Altitude → Lat/Lon (WinCE 800×480 landscape aligns within its columns)
- **Compass and heading**: center shows 16-point direction text + exact angle (`015°`, dim leading zero; no fix `--` / `---°`); heading low-pass filtering while moving, ±3° hysteresis on 16-point switches, holds the last valid heading below 3 km/h to remove jitter; outer theme halo + 1.2px rim, 45°/90° major ticks longer and bolder, 15° minor ticks dimmer, 1px dark needle outline; no-fix dims the whole rose by 15%; static on both platforms with no extra animation redraw
- Landscape/head-unit view uses a high-resolution static Earth image centered and enlarged between the satellite and altitude dividers (visible sphere about 76% of the divider band, no orbit ring). All 8 skins share mild desaturation/darkening, a theme halo and 1.4px rim; a current-location marker is projected by lat/lon (dimmed about 15% without a fix). Android adds a subtle breathing halo when fixed; WinCE stays static. Android portrait removes Earth and keeps only the enlarged centered compass
- Structural lines share a 1.0 canvas-pixel width and theme-blended color; speed stays pure white while stats values use a softer cool white (ink blue on light themes); removed the full-width top-bar line and redundant dividers; the four modules above/below Earth and compass are evenly spaced and centered; portrait speed digits are 80×96 with about 18 design units to the stats panel
- WinCE `config.ini` supports `screen_margin=0..60` for large corner radii or overscan screens
- Satellite and altitude labels are left-aligned; satellite count and altitude use natural digits; the `m` unit matches the weight/baseline of “已定位 / Fixed” and aligns right
- Right-side time divider matches the satellite divider height; time and double-hour modules are vertically centered

### GNSS and NMEA
- Full NMEA0183 parsing: GGA, RMC, VTG, GSV, GSA, ZDA
- Satellite page (live SNR bar chart, constellation/band table), SNR readout, and raw NMEA logs

### Settings and diagnostics
- Android 8 entries: Trip Stats, GNSS, Advanced, File Manager, Hardware, WiFi, SIM, About
- WinCE 8 entries: Trip Stats, GNSS, Advanced, File Manager, Hardware, About, WinCE Desktop, Exit Settings; plus a processor benchmark ranking
- About shows version, platform, themes, core features, privacy notes, and repository URL (Android also shows package name; WinCE also shows hardware performance notes); Android shows the same complete facts in portrait and landscape and wraps long values to two lines in portrait
- Android Advanced subtitle matches the actual six cards (Speed alert · Filter · Calibration · Display · Language; units/display mode/language are Android-only); WinCE shows “Speed alert · Filter · Calibration · Theme”

### Data reliability and privacy
- Trip stats flush on a timer (every 5 s while moving, 15 s when stationary; skipped when unchanged) using `stats.dat` / `stats.bak` in-place dual-slot writes with FNV-1a checksum on Android, and the same dual-slot in-place scheme in both WinCE apps; at least one valid slot is always kept. Totals survive power cycles by default; current trip archives on restart; `stats_clear_on_boot=1` restores the old clear-everything behavior
- Android does **not** request `INTERNET`; location, WiFi, and SIM info stay on-device; no IMEI, IMSI, SMS, or contacts access. The `READ_PHONE_STATE` permission requested when opening SIM Detection is used only for SIM state, carrier, network type, and signal strength; if denied, the page degrades gracefully
- WinCE config, stats, and logs use paths relative to the program directory, with no fixed drive letter dependency
- WinCE adds an NMEA watchdog and graded serial errors (distinguishing “port error” and “no data”), and scales the 800×480 design canvas proportionally on higher-resolution screens

---

## Platform and specifications

| Item | Android | WinCE |
| --- | --- | --- |
| OS | Android 6.0–17 (minSdk 23 / targetSdk 36) | WinCE 6.0 |
| CPU baseline | ARM / mainstream Android devices | ARMv4T, compatible with ARMv4T–ARMv7 |
| Resolution | Phones 16:9–21:9 portrait & landscape (720p, 1080p, 1.5K, 2K); head units 1920×1080, 1920×720, 1024×600; main UI follows gravity, settings adapt to orientation (single column in portrait); cutout/large-corner safe areas; 16:10 / 4:3 tablets not supported | 800×480 design canvas, scaled and centered on larger screens; `screen_margin` safe margin |
| UI stack | Native Java Canvas + 3.2× anti-aliased font | Native C + GDI back buffer + custom anti-aliasing |
| Package / entry | `io.github.hsdcy.gpsspeed` | `GPSSpeed.exe` (settings `CarEntry.exe`) |
| Data storage | App-private storage with power-safe flushing (totals kept by default, can clear on boot) | Paths relative to program folder (`stats_clear_on_boot` default 0 keeps stats; 1 clears all) |
| Themes | 8 themes + 3 theme effects | 8 themes + 3 theme effects |
| Earth / Compass | Earth location marker + unified finish + breathing halo when fixed; compass angle + debounce | Earth location marker + unified finish (static); compass angle + debounce |
| Speed units | km/h · mph · knots | km/h |
| Night dim / HUD mirror | Supported | Not supported (fixed dark UI) |
| Language | Chinese / English | Chinese |
| Diagnostics | System GNSS + satellite bar chart + permission fallback | COM port / baud auto-detect with fallback + NMEA watchdog + satellite bar chart |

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

All release files are published under [Latest Release](https://github.com/hsdcy/GPSSpeed/releases/latest) (v2.3.3):

| File | Platform | Description |
| --- | --- | --- |
| `GPSSpeed-v2.3.3-android.apk` | Android | Android APK |
| `GPSSpeed-v2.3.3-android-source.zip` | Android | Full Android source archive |
| `GPSSpeed-v2.3.3-wince.zip` | WinCE | WinCE head-unit full package |

### Android

1. Install `GPSSpeed-v2.3.3-android.apk` (package `io.github.hsdcy.gpsspeed`, version `2.3.3`); the main screen follows gravity between portrait/landscape and settings adapt to orientation (single column in portrait).
2. On first launch, grant **Location (precise)** and **Notifications** (Android 13+).
3. WiFi Detection requests **Nearby devices (NEARBY_WIFI_DEVICES)**; SIM Detection requests **Phone state (READ_PHONE_STATE)** (used only for SIM state, carrier, network type, and signal strength — never IMEI/IMSI/phone number/call logs). Denial never crashes the app: the page shows a limited-access notice and the readable fields.
4. **Upgrade note**: v2.2 and later keep the same package name and signature, so they can overwrite-install while keeping settings and stats. Builds before v2.1 used a different package name and must be uninstalled first.
5. Totals and last trip survive restarts by default; the current trip archives after restart. To clear everything on every boot, enable “Clear all stats on reboot” in Settings → Trip Stats.

### WinCE

1. Extract `GPSSpeed-v2.3.3-wince.zip` and follow `使用说明.md` inside to set the GPS COM port and baud rate in `config.ini`; for large corner radii or overscan panels, set `screen_margin=12..24`.
2. Copy the entire `GPS测速_WinCE车机_v2.3.3` folder to the root of a storage card or any writable directory.
3. Run `GPSSpeed.exe` for the main app and `CarEntry.exe` for settings.
4. The binaries target ARMv4T and run on ARMv4T–ARMv7 head units without extra DLLs.

---

## WinCE deployment notes

### Storage card names

WinCE head units mount storage cards under different names, including `Storage Card`, `Storage Card2`, `SDMMC`, `SD Card`, `Hard Disk`, `USB Disk`, `Storage`, `MMC`, or Chinese `存储卡` / `SD卡`. Use the name shown in the head unit’s file manager. All config, stats, and logs are read/written relative to the program directory, so the folder can be placed anywhere writable, e.g. `\Storage Card\GPS测速_WinCE车机_v2.3.3\`, `\SDMMC\GPS测速_WinCE车机_v2.3.3\`, or `\Storage Card2\GPS测速_WinCE车机_v2.3.3\`. Internal storage names such as `ResidentFlash`, `NandFlash`, `MyFlash`, or `内置存储` may also appear; confirm writability.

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
3. Rename the extracted `GPS测速_WinCE车机_v2.3.3` folder to the original navigation folder name and place it in the same parent directory.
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
│  ├─ index.html / .en      bilingual home pages (auto language detection)
│  ├─ changelog.html / .en  bilingual changelog pages
│  ├─ data/                 auto-synced visitor, country/region, and download stat JSON
│  ├─ assets/               favicon, share cover, and site script
│  └─ screenshots/          UI previews and changelog page preview
├─ tools/                   changelog page generators and site stats scripts
├─ .github/workflows/       scheduled workflows syncing visitor/download stats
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

Changes in current version v2.3.3 (2026-12-26) are documented on the [English changelog page](https://hsdcy.github.io/GPSSpeed/changelog.en.html) and in [CHANGELOG.en.md](CHANGELOG.en.md).

![Changelog page preview](docs/screenshots/changelog-page.png)

---

## Feedback

- **Bug reports**: fill in the [bug report form](https://github.com/hsdcy/GPSSpeed/issues/new?template=bug_report.yml) (platform, version, device and screen, steps, logs/screenshots); the `bug` label is applied automatically.
- **Feature requests**: use the [feature request form](https://github.com/hsdcy/GPSSpeed/issues/new?template=feature_request.yml) or start a thread in [Discussions](https://github.com/hsdcy/GPSSpeed/discussions).
- **In-app entry**: on Android, Settings → About → Feedback opens the prefilled form in the browser (the app uploads nothing); on WinCE, the same row exports `feedback.txt` (version, screen, config summary and a report template) to the program folder so it can be attached from a PC.
- The website feedback section also has a "Copy report template" button: <https://hsdcy.github.io/GPSSpeed/index.en.html#feedback>.
- Please search existing issues first and never include plate numbers, exact addresses or IMEI in a report.

## Privacy and license

- The app runs fully offline: Android does not request `INTERNET` and no app data is collected or uploaded. `READ_PHONE_STATE` is requested only when entering SIM Detection for SIM state, network type, and signal strength — never IMEI, IMSI, phone number, or call logs. Public storage permission is used for exporting `stats.csv` and file management.
- Website statistics are anonymous counts: downloads come from GitHub Releases, repository traffic from GitHub's official traffic API, homepage visits from a cookie-less serverless counter, and country/region stats store only two-letter country codes — visitor IPs are never stored or displayed.
- Source code is licensed under [MIT License](LICENSE); third-party fonts and assets follow their original licenses.
- Android vendors vary in exposing WiFi SSID/MAC, SIM info, and sensors; the UI shows a permission or system-limit notice when a field is unavailable.
- WinCE head-unit hardware and GPS serial settings vary widely; confirm the COM port and baud rate in `config.ini` on first use and back up any storage card / built-in navigation folder before changes.
- GitHub repository: `https://github.com/hsdcy/GPSSpeed`.