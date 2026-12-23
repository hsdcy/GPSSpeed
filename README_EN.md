# GPSSpeed

[简体中文](README.md) | English

**Version**: v2.3.1 · **Platforms**: Android 6.0+ / WinCE 6.0 (ARMv4T and above) · **License**: MIT License

[Project homepage](https://hsdcy.github.io/GPSSpeed/) · [Download latest](https://github.com/hsdcy/GPSSpeed/releases/latest) · [Changelog](https://hsdcy.github.io/GPSSpeed/changelog.en.html) · [GitHub repository](https://github.com/hsdcy/GPSSpeed)

[![Release](https://img.shields.io/github/v/release/hsdcy/GPSSpeed?style=flat-square&color=22c8f0&label=release)](https://github.com/hsdcy/GPSSpeed/releases/latest)
[![Downloads](https://img.shields.io/endpoint?url=https%3A%2F%2Fhsdcy.github.io%2FGPSSpeed%2Fdata%2Fbadge-downloads.json)](https://hsdcy.github.io/GPSSpeed/#stats)
[![Visitors](https://img.shields.io/endpoint?url=https%3A%2F%2Fhsdcy.github.io%2FGPSSpeed%2Fdata%2Fbadge-visitors.json)](https://hsdcy.github.io/GPSSpeed/)
[![Platform](https://img.shields.io/badge/platform-Android%206%E2%80%9317%20%C2%B7%20WinCE%206.0-0ea5e9?style=flat-square)](#platform-and-specs)
[![License](https://img.shields.io/github/license/hsdcy/GPSSpeed?style=flat-square&color=3ee0a0)](LICENSE)

GPSSpeed is an offline GPS digital speedometer for Android phones (16:9–21:9, portrait and landscape main screen), Android head units (16:9 / 8:3 / 5:3) and WinCE 6.0 car stereos. The Android edition uses a high-contrast HUD design language: large seven-segment speed digits with ghost leading zeros, unified capsule glass buttons across the main screen and every Settings page (corner radius = half the height), 10 themes and 170 responsive backgrounds; a centered, enlarged compass in portrait and a three-column dashboard in landscape. The WinCE 6.0 edition uses an 800×480 design canvas (proportionally scaled and centered on higher-resolution screens), keeping the same three-column hierarchy, theme palette and capsule glass buttons with icon geometry aligned with Android, with backgrounds generated from the same source as the Android legacy canvas. Android Java and WinCE C (GDI), fully on-device with the screen kept awake while in the foreground, tap debounce in Settings and swipe paging in file manager / text viewer / hardware info, and no data collection or upload. Android Settings follows device orientation (single-column portrait); 16:10 / 4:3 tablets are out of scope.

The project homepage offers interface previews, Chinese/English pages (manual switch), visitor and download statistics (including anonymous country/region distribution — raw IPs are never stored or displayed) and an online changelog: [hsdcy.github.io/GPSSpeed](https://hsdcy.github.io/GPSSpeed/).

## Highlights

- **Unified brand icon**: deep navy square, cyan speed arc, white needle and green GPS dot, with a monochrome Android adaptive layer.
- **Live speed dashboard**: seven-segment speed digits with low-contrast ghost leading zeros, 16-point compass (`--` when no fix), satellite count and fix status, altitude (natural numbers without ghost leading zeros; altitude right-aligned at a fixed gap before `m`, whose right edge aligns with “已定位”), trip distance, moving time, date/lunar calendar/solar term/zodiac, seconds clock and Chinese double-hours, live coordinates.
- **Top-bar function entries**: the bottom strip is removed and Settings / Exit move to capsule glass buttons at top-left/top-right (corner radius = half the height) that reuse the theme-pill frame (outer glow + translucent theme fill + double stroke + top highlight), with glyphs scaled to 0.60h and equal top/bottom margins (Android portrait 54×46, phone landscape 44×36, 16:9 head unit & 1024×600 48×40; WinCE 44×36), avoiding the bottom gesture area and increasing visual/touch size; Android coordinates move into the extended bottom panel with side decorations removed.
- **Unified capsule glass buttons**: every button on the main screen (Settings / Exit / theme switch) and in Settings and all of its pages (Stats, GNSS detection, NMEA log, satellite status, Advanced, Files, Hardware, WiFi / SIM detection, About, and the rest) — top-bar back / refresh / search, action buttons, file chips and toggles — is a true capsule (corner radius = half the height) with the same glass treatment (outer glow + translucent theme fill + double stroke + top highlight), and a low-saturation grey-blue disabled state; identical on Android and WinCE.
- **Cross-platform visual parity**: the satellite glyph, top-bar gear, compass pointer and coordinate divider on the main screen, plus the eight Settings home icons and file-list icons, share one geometry and palette on Android and WinCE (see [docs/UI_STYLE.md](docs/UI_STYLE.md)); module priority is Time → Theme → Satellite → Altitude → Coordinates (WinCE aligns the same order within its fixed 800×480 columns).
- **Unified statistics**: natural numbers (no ghost leading zeros), right-aligned values, fixed unit column, `00:09 时:分`, and `--` when no valid data on all platforms; softer secondary cool-white values. The redundant divider above the stats panel is removed, portrait speed digits 80×96 keep ~18 design units of clearance above the inner panel, and the satellite row is optically centered vertically.
- **Portrait redesign**: Android portrait removes the Earth and orbit rings, centers and enlarges the compass (60 portrait backgrounds regenerated); landscape and WinCE keep the Earth.
- **Screen safe areas**: Android portrait/landscape main screens and Settings avoid punch-holes, notches, system bars, gesture areas and large rounded corners via `WindowInsets` / `DisplayCutout`; on Honor Magic9 1236×2664 portrait the date clears the punch-hole and the dashboard scales to about 91%. WinCE adds configurable `screen_margin=0..60`.
- **10 themes · 15 responsive canvases**: 170 responsive theme backgrounds (including the 5:3 legacy canvas) covering 16:9 / 18:9 / 19:9 / 19.5:9 / 20:9 / 21:9 in landscape and portrait; Honor Magic9 1236×2664 maps to the 19.5:9 canvas with safe-area fitting. One-tap theme capsule on the main screen.
- **True GPS speed**: no default speed compensation; displayed, top, distance and average speeds share one true-GPS policy (WinCE keeps optional manual calibration).
- **Power-safe trip statistics**: periodic persistence (every 5s moving / 15s at rest, skipped when unchanged) with dual-slot in-place writes and FNV-1a checks on both Android and WinCE (main app and CarEntry), keeping one valid slot at all times; cumulative stats and the last trip are retained across power loss/reboot by default while the current trip is archived as the last trip; set `stats_clear_on_boot=1` (WinCE) or enable the toggle in Android Settings → Stats Settings to restore full clearing; long-press the speed area for 1.2s to reset the current trip.
- **GNSS / NMEA diagnostics**: full GGA/RMC/VTG/GSV/GSA/ZDA parsing, satellite charts, SNR, raw NMEA logs and serial watchdog messages.
- **Offline & private**: Android does not request `INTERNET`; location, WiFi and SIM details stay on-device; IMEI, IMSI, SMS and contacts are never read.
- **WinCE 6.0**: ARMv4T baseline compatible with ARMv4T–ARMv7; 800×480 design canvas scales proportionally on higher-resolution screens; `screen_margin` config for rounded-corner/overscan panels; only depends on `COREDLL.dll`.

## Platform and specs

| Item | Android | WinCE car edition |
| --- | --- | --- |
| OS | Android 6.0–17 (minSdk 23 / targetSdk 36) | WinCE 6.0 |
| CPU baseline | ARM / mainstream Android devices | ARMv4T, compatible with ARMv4T–ARMv7 |
| Display | Phones 16:9–21:9 portrait & landscape (720p/1080p/1.5K/2K), head units 1920×1080, 1920×720, 1024×600; main screen rotates with the device, Settings follows orientation (single-column portrait); cutout & large-corner safe areas; 16:10 / 4:3 tablets out of scope | 800×480 design canvas, proportional scaling and centering; `screen_margin` safe margin |
| UI | Native Java Canvas + 3.2× anti-aliased font atlas | Native C + GDI bitmap buffer + self-rendered anti-aliased text |
| Package / entry | `io.github.hsdcy.gpsspeed` | `GPSSpeed.exe` (settings entry `CarEntry.exe`) |

## Screenshots

| Main · Starry Blue (2K) | Main · Warm White (2K) |
| --- | --- |
| ![Starry Blue 2K](docs/screenshots/android-main-starry-2k.png) | ![Warm White 2K](docs/screenshots/android-main-light-2k.png) |

| Honor Magic9 portrait (1236×2664) | Honor Magic9 landscape (2664×1236) |
| --- | --- |
| ![Honor Magic9 portrait](docs/screenshots/android-main-honor-magic9-portrait.png) | ![Honor Magic9 landscape](docs/screenshots/android-main-honor-magic9-landscape.png) |

| Settings home (2K) | Hardware info (2K) |
| --- | --- |
| ![Settings 2K](docs/screenshots/android-settings-2k.png) | ![Hardware 2K](docs/screenshots/android-hardware-2k.png) |

| WinCE 6.0 main screen (emulator capture) | WinCE 6.0 settings home (emulator capture) |
| --- | --- |
| ![WinCE main screen](docs/screenshots/wince-main-800.png) | ![WinCE settings](docs/screenshots/wince-settings-800.png) |

## Download and install

All releases are published on [Latest Release](https://github.com/hsdcy/GPSSpeed/releases/latest) (v2.3.1):

| File | Platform | Description |
| --- | --- | --- |
| `GPSSpeed-v2.3.1-android.apk` | Android | Android APK |
| `GPSSpeed-v2.3.1-android-source.zip` | Android | Full Android source archive |
| `GPSSpeed-v2.3.1-wince.zip` | WinCE | Complete WinCE car package |

### Android

1. Install `GPSSpeed-v2.3.1-android.apk` (package `io.github.hsdcy.gpsspeed`, version `2.3.1`); the main screen rotates with device orientation and Settings follows orientation (single-column portrait).
2. Grant **Location (precise)** and **Notifications** (Android 13+) on first launch.
3. WiFi detection requests **Nearby devices**; SIM detection requests **Phone state**. Denying permissions never crashes the app.
4. **Package migration note**: v2.2 and later share the package name `io.github.hsdcy.gpsspeed` and the same signing key, so they install in place and keep settings and stats; builds older than v2.1 use a different package name and must be uninstalled first (local settings and stats are not migrated).
5. Cumulative stats and the last trip survive power loss/reboot by default, and the current trip is archived on restart; enable “断电/重启清零累计” in Settings → Stats Settings if you want a full reset on every boot.

### WinCE

1. Extract `GPSSpeed-v2.3.1-wince.zip` and edit COM port/baud rate in `config.ini` following the bundled manual; set `screen_margin=12..24` for large rounded-corner or overscan panels.
2. Copy the entire `GPS测速_WinCE车机_v2.3.1` folder to a writable SD card or internal storage folder.
3. Run `GPSSpeed.exe` for the speedometer and `CarEntry.exe` for settings. No extra DLLs required.

## Build

### Android

Requires JDK 17 and Android SDK 36 (build-tools 36.0.0, platforms/android-36):

```bash
cd android
ANDROID_SDK_ROOT=/path/to/android-sdk \
JAVA_HOME=/path/to/jdk17 \
bash build.sh
```

### WinCE

Cross-compiled with cegcc (`arm-mingw32ce-gcc 4.4.0`), baseline `-march=armv4t -mtune=arm920t -marm -mfloat-abi=soft`. Full commands and compatibility self-checks are in [`wince/编译说明.txt`](wince/编译说明.txt).

## Changelog

Current version v2.3.1 (2026-12-24) is documented on the [English changelog page](https://hsdcy.github.io/GPSSpeed/changelog.en.html) and in [CHANGELOG.en.md](CHANGELOG.en.md).

## Feedback

- **Bug reports**: fill in the [bug report form](https://github.com/hsdcy/GPSSpeed/issues/new?template=bug_report.yml) (platform, version, device and screen, steps, logs/screenshots); the `bug` label is applied automatically.
- **Feature requests**: use the [feature request form](https://github.com/hsdcy/GPSSpeed/issues/new?template=feature_request.yml) or start a thread in [Discussions](https://github.com/hsdcy/GPSSpeed/discussions).
- **In-app entry**: on Android, Settings → About → Feedback opens the prefilled form in the browser (the app uploads nothing); on WinCE, the same row exports `feedback.txt` (version, screen, config summary and a report template) to the program folder so it can be attached from a PC.
- The website feedback section also has a "Copy report template" button: <https://hsdcy.github.io/GPSSpeed/index.en.html#feedback>.
- Please search existing issues first and never include plate numbers, exact addresses or IMEI in a report.

## Privacy and license

- The app is fully offline; Android does not request `INTERNET` and no app data is collected or uploaded.
- Website statistics are anonymous counts: downloads come from GitHub Releases, repository traffic from GitHub's official traffic API, homepage visits from a cookie-less serverless counter, and country/region stats store only two-letter country codes — visitor IPs are never stored or displayed.
- Source code is licensed under [MIT License](LICENSE); third-party fonts and assets follow their original licenses.
