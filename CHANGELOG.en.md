# Changelog

All releases are published on [GitHub Releases](https://github.com/hsdcy/GPSSpeed/releases/latest); project changelog page: [https://hsdcy.github.io/GPSSpeed/changelog.en.html](https://hsdcy.github.io/GPSSpeed/changelog.en.html).

## v2.2.5 · 2026-12-23

### Highlights
- **WinCE main screen matches the new design**: `skin1..10.bmp` are generated from the same source as the Android 800×480 legacy canvas — orbit ring removed, Earth enlarged to 218 px, unified stat-label typography; `ui.c` compass / satellite / altitude / clock / stat value columns now align with the legacy layout.
- **WinCE Settings home**: the About tile is wider so its "版本 · 功能 · 隐私" subtitle is no longer truncated.
- **Theme contrast**: auxiliary labels in 6 dark themes brightened (2.94–4.05 → 4.7–4.8); light-theme accent and the yellow "北" deepened to 4.7 (WCAG AA).
- **Cleanup**: removed 3 write-only fields and 9 unused methods; `supportsRtl` set to false; `check_consistency.py` now guards main-screen geometry and theme colours across Python / Java / WinCE.
- **Docs & site**: homepage and READMEs separate the "Android design language" from the "WinCE compatibility edition" and add real WinCE emulator captures; changelog wording shortened.
- **Version & release**: `versionCode 27 / versionName 2.2.5`, WinCE About v2.2.5; publishes APK, WinCE package and Android source zip.

## v2.2.4 · 2026-12-23

### Highlights
- **Portrait Settings**: `EntryActivity` now follows device orientation (`fullSensor`) and Settings gains a `por()` portrait branch; all 12 pages (Home / Stats / Advanced / Hardware / Files / Text / GNSS / NMEA / Satellites / WiFi / SIM / About) are re-laid out single-column on a 450-wide canvas; NMEA's four bottom buttons become 2×2 in portrait. Landscape paths are untouched.
- **Main-screen line cleanup**: backgrounds no longer bake the full-width top-bar hairline, the Earth orbit ring (rings + arcs + ticks), the landscape star-trail arcs or the portrait outer Earth arcs; every main background is regenerated (160 + 10 legacy).
- **Larger Earth, centred modules**: with the rings gone, the Earth fills ~76% of its divider band (phone 228, car 262, ultra-wide 228, 1024×600 300, 800×480 218); the panel bottom now derives from the top band height so the four small modules (satellite / altitude / clock / skin) share equal bands (46/46, 52/52, 56/56) with Earth and compass vertically centred (the compass used to sit 12 px low on car, 9 on 1024×600 and 1 on phones).
- **800×480 legacy canvas rebuilt**: MODE_LEGACY now uses ten generator-made `skin_legacy_*.webp` (2400×1440) instead of the old baked `skin1..10.png` (old text + orbit ring, 13.4 MB); satellite/altitude rows use the unified layout and the English "Trip Time" label no longer collides with its value.
- **Version and release**: `versionCode 26 / versionName 2.2.4`, WinCE About v2.2.4; publishes APK, WinCE package and Android source zip.

## v2.2.3 · 2026-12-23

### Highlights
- **Android stats flush fix**: the unchanged-data comparison now ignores the FNV checksum that changes with sequence, so idle sessions really skip writes and cut flash wear.
- **Stats feature parity**: Android Stats Settings regains the Archive Trip action as a three-button row; GPS outliers (NaN / negative / over 400 km/h) no longer pollute speed, top speed or distance.
- **Cross-platform visual unity**: both platforms use chamfered HUD badges; Chinese intercardinal compass labels become 东北 / 东南 / 西南 / 西北; the standard display mode reads "标准"; the satellite band axis gains bottom breathing room.
- **WinCE save policy**: CarEntry now uses dual-slot in-place stats writes without delete/rename, matching the main app's `gps.c`.
- **Website and feedback**: download names, sizes and counts sync from `stats.json` (no rate-limited GitHub API calls); the English page no longer auto-redirects by browser language; theme English names and Toast/notification strings are unified.
- **Scope and docs**: homepage lead now states the design language; documentation clarifies Android phones 16:9–21:9 (portrait/landscape) and head units 16:9 / 8:3 / 5:3 (Settings stays landscape; 16:10 / 4:3 tablets out of scope); adds `release.json` and a consistency checker.
- **Version and release**: `versionCode 25 / versionName 2.2.3`, WinCE About v2.2.3; publishes APK, WinCE package and Android source zip.

## v2.2.2 · 2026-12-23

### Highlights
- Adds GitHub Issue forms (bug report / feature request) with automatic `bug` / `enhancement` labels, and enables Discussions.
- Chinese and English homepages gain a Feedback section (open form, submit idea, copy diagnostic template); footer and changelog pages link to it.
- Android About adds a Feedback button prefilled with version / device / resolution and copies the template; WinCE About exports `feedback.txt`.
- Version v2.2.2 (versionCode 24); both fonts and the About preview are regenerated.

## v2.2.1 · 2026-12-23

### Highlights
- WinCE stats switch to dual-slot in-place writes (`stats.dat` / `stats.bak`); both platforms skip unchanged writes; flush interval becomes 5 s driving / 15 s idle.
- Android stops mirroring the whole stats record into SharedPreferences on every `saveStats()`, reducing card and XML writes.
- "Orbital satellites" is renamed Satellite Status with right-aligned country column; WinCE shows PRN codes only when too many satellites fit at 800×480.
- Fixes hard-coded versions in `build.sh` that left About stuck at v2.1; version v2.2.1 (versionCode 23).

## v2.2 · 2026-12-23

### Highlights
- Settings home expands to 8 cards with a reordered layout; the whole UI supports instant Chinese/English switching.
- Stats Settings becomes dashboard cards (This Trip / Totals / Last Trip) with CSV export and clear/archive actions; Advanced Settings adds speed alert, filter, offset, units, display mode and language.
- Satellite Status is rebuilt into summary, SNR chart, constellation table and band axis; WinCE adds COM/baud detection and automatic fallback.
- Stats v3 stores This Trip / Totals / Last Trip with power-loss protection and GPS-loss freezing; Android drops portrait-unfriendly boot images; top-bar badges, compass, coordinates and portrait module order are unified.
- Version v2.2 (versionCode 22).

## v2.1 · 2026-12-23

### Highlights
- Android portrait drops the Earth and enlarges the centered compass; phone portrait/landscape and Settings adopt `WindowInsets` safe areas, clearing the punch-hole on Honor Magic9 portrait.
- Settings / Exit entries move to chamfered HUD top-bar badges and coordinates move into the bottom panel.
- Both platforms unify statistics typography: natural digits, fixed unit columns, softer cool-white values; WinCE fonts add `时:分` glyphs.
- `config.ini` adds `screen_margin` safe margins; version v2.1 (versionCode 21).
