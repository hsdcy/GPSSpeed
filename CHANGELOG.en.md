# Changelog

## v2.0 · 2026-12-23

### Unified Brand & Release
- Unified the app name as **GPS测速** in Chinese and **GPSSpeed** in English/project naming; the Android launcher label remains “GPS测速” and the About page shows “GPS测速（GPSSpeed）”.
- New unified app icon: deep navy rounded square with a cyan 270° speed arc, white needle and green GPS dot, removing the old globe and small text; Android adaptive icons now include a monochrome layer, and the WinCE main/settings ICOs, site favicon and share cover are updated together.
- Unified the Android package name and namespace as `io.github.hsdcy.gpsspeed` and bumped the release to v2.0 (Android `versionCode 20 / versionName 2.0`, WinCE About `v2.0`). Because the package name changed, earlier builds cannot be installed over v2.0 — uninstall the old version first.
- Packages, source archives, docs, project site and GitHub Release all use the v2.0 identifier; only the latest release record is kept.

### Interface & Visuals
- Added bilingual Chinese/English switching and automatic browser-language detection to the project homepage (`index.html` / `index.en.html`, `changelog.html` / `changelog.en.html`), with Chinese browsers defaulting to Chinese and other languages to English; README now links to an English edition.
- Added visitor and download statistics to the project homepage, including page visits, 14-day GitHub traffic/clones, download counts per package and anonymous country/region distribution; the page requests only a two-letter country code, never stores or displays visitor IPs, uses no advertising cookies, and GitHub Actions syncs totals every 6 hours.
- Added a standalone GitHub Pages changelog page generated from `CHANGELOG.md` by `tools/gen_changelog_page.py`, with prominent links from README and Release pages.
- Corrected the Android and WinCE About pages: Android lists all 15 responsive canvases and portrait/landscape support; WinCE shows `v2.0` as Current Version, clarifies `Windows CE 6.0 · ARMv4T–ARMv7 · 800×480 and up scaling` under Platform, and mentions power-safe stats/clear settings in Core Features.
- Corrected README: removed unimplemented cold/warm start claims, standardized WinCE technical wording as GDI bitmap buffering, clarified that 160 backgrounds belong to 16 resolution sets matching 15 responsive canvases, and documented the portrait theme capsule position, Android Stats Settings and changelog page structure.
- Replaced the dynamic Earth with a high-resolution static Earth image, precisely centered inside the orbit rings, reducing memory use and redraw cost.
- Unified Android and WinCE layouts: the right-side time divider matches the satellite divider height and the clock group is vertically centered; satellite/altitude labels are left-aligned and the `m` unit matches the “located” text in weight, baseline and right-edge alignment.
- Main speed and auxiliary digits use high-contrast neutral colors, top-bar date and bottom coordinates are tuned per theme, and structure lines use a consistent 1.0-canvas-pixel width.
- The compass shows `--` when there is no fix and dims the pointer instead of faking a north heading.
- Fixed the WinCE font FID 3 missing Chinese double-hour glyphs, which caused the double-hour label to disappear and shifted the clock group left.
- Windows CE supports proportional scaling and centering of the 800×480 design canvas on screens 800×480 and larger.
- Added portrait and mainstream phone aspect-ratio support on Android: 16:9 / 18:9 / 19:9 / 19.5:9 / 20:9 / 21:9 in portrait and landscape (15 canvases, 160 theme backgrounds); the main screen rotates automatically with device orientation.
- Honor Magic9 standard edition 1236×2664 (19.4:9) maps to the 19.5:9 canvas with cover fill and no black bars; the portrait top bar uses two rows and reserves space for the front camera cutout.

### Positioning & Data
- Android maintains independent timestamps for NMEA position, GGA altitude and heading, avoiding altitude jumps between GGA orthometric height and Location ellipsoid height; it falls back to Location data only after NMEA timeout.
- Android 6 GSV visible-satellite counts are cached and summed per constellation (GPS/BeiDou/GLONASS/Galileo/QZSS), preventing talkers from overwriting each other.
- The main screen shows satellites used in the fix once located, and visible satellites when not located.
- WinCE fixes ZDA time-field parsing and checksum validation; invalid sentences are discarded.
- WinCE adds an NMEA watchdog: if no first sentence arrives within 6 seconds after opening the serial port, or no valid NMEA within 5 seconds, the main screen shows “No data” separately from “Port error”.
- WinCE simulation data now reports 12 visible satellites and shows a “Demo” badge in the top bar.

### Interaction & Performance
- Unified speed-statistics semantics: displayed speed, top speed, distance and average speed share the same compensation policy.
- Clearing stats now requires a 1.2-second long press on the main speed area to prevent accidental touches; WinCE enlarges settings/power touch targets and raises the swipe threshold to 24px.
- Removed the default +4 km/h speed compensation on all platforms so displayed, top, distance and average speed all use true GPS speed; WinCE keeps optional manual calibration via `speed_compensation` in `config.ini`.
- Added power-off/reboot stats clearing: Android “Settings → Stats Settings” provides a toggle and a two-step clear action; WinCE adds `stats_clear_on_boot` in `config.ini`, with usage docs updated.
- Android main screen redraws via a state fingerprint instead of a 10Hz full-screen loop; WinCE retains dirty-rectangle partial redraws.
- WinCE font generation script now uses source-relative paths and covers all fixed Chinese UI strings on the main screen.
