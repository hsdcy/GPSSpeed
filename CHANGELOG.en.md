# Changelog

All releases are published on [GitHub Releases](https://github.com/hsdcy/GPSSpeed/releases/latest); project changelog page: [https://hsdcy.github.io/GPSSpeed/changelog.en.html](https://hsdcy.github.io/GPSSpeed/changelog.en.html).

## v2.3.0 · 2026-12-23

### Highlights
- **Unified capsule glass buttons on every screen**: the main screen (top-bar Settings / Exit and the theme pill) and every Settings page and sub-page (Stats, GNSS detection, NMEA log, satellite status, Advanced, Files, Hardware, CPU benchmark, WiFi / SIM detection, text viewer, About and more) now share one capsule-shaped glass button — corner radius = half the height with the same glass frame (outer glow + translucent theme fill + double stroke + top highlight) and a low-saturation grey-blue disabled state; covers top-bar back / refresh / search icon buttons, action buttons, file chips and the stats toggles.
- **WinCE Settings rewritten in integer fixed-point**: the capsule glass frame is rendered with a pure integer fixed-point distance field (1/32 px, integer square root) to avoid soft-float overhead on ARMv4T without an FPU, bringing page repaint latency back to about 1 s; the main screen top-bar Settings / Exit icons and theme capsule switch to the same capsule radius.
- **Preview and checks synced**: offline renderers, docs and site copy now describe capsule glass buttons; `check_consistency.py` asserts radius = half the height on both platforms with no chamfer badges left, guarding against shape regressions.
- **Version and release**: `versionCode 31 / versionName 2.3.0`, WinCE About v2.3.0; publishes the APK, WinCE package (with retaken v2.3.0 screenshots) and Android source zip.

## v2.2.8 · 2026-12-23

### Highlights
- **Repo-wide logic audit fixed**: 14 cross-document / code / metadata mismatches corrected — the "Settings always landscape" claim on the English homepage and README_EN, the English upgrade note, the issue-template placeholder, README top-bar button sizes, the repo About blurb, WinCE manual/builder exe sizes and source path, the CHANGELOG v2.2.6 About version, the English meta description and stale "chamfer" comments; WinCE settings and GNSS captures retaken, changelog-page screenshot and share cover redone.
- **Android About renamed**: the status banner changes from "安卓兼容版" to "安卓版" (`Android Edition` in English; `strings.xml` app description synced).
- **File manager back fixed**: the top-left back arrow now exits straight to Settings home (the bottom "Up" button still walks up one level); reaching the top of the readable chain no longer traps the user inside the file manager; landscape hint now reads "左上角退出".
- **WinCE GNSS page absorbs NMEA log**: Settings home is trimmed from 9 to 8 tiles (Stats / GNSS / Advanced / Files / Hardware / About / WinCE Desktop / Exit, same order as Android); the standalone NMEA tile is removed and a "NMEA 日志" button now sits next to "卫星状态" in the GNSS header; back / ESC from the NMEA and satellite pages returns to GNSS, matching Android; the GNSS tile subtitle is shortened to "端口 · NMEA · 卫星状态" so it no longer truncates.
- **Version and release**: `versionCode 30 / versionName 2.2.8`, WinCE About v2.2.8; publishes the APK, WinCE package and Android source zip.

## v2.2.7 · 2026-12-23

### Highlights
- **WinCE package deduplicated**: the source subfolder no longer carries a second copy of `GPSSpeed.exe`, `CarEntry.exe`, `font.dat` and `entry_font.dat` (byte-identical to the root copies, 2.77 MB uncompressed saved); the folder is renamed to `源码\` so it no longer nests under the same name.
- **WinCE About version fixed**: `CarEntry.exe` is rebuilt from the v2.2.7 source, so Settings → About and the exported `feedback.txt` now report v2.2.7 (the previous build still said v2.2.5).
- **Manual synced**: the root `使用说明.md` is the current text (rounded-capsule top-bar entries, file list points at `源码\`).
- **Version and release**: `versionCode 29 / versionName 2.2.7`, WinCE About v2.2.7; publishes the APK, WinCE package and Android source zip.

## v2.2.6 · 2026-12-23

### Highlights
- **File manager empty state no longer overflows**: the permission notice is now a width-limited, word-wrapped card (CJK per-character wrapping, Latin fallback on spaces/slashes, no leading/trailing punctuation), so it never gets clipped on narrow canvases.
- **Back key no longer repeats the same error**: `goUp()` walks up the parent chain and skips equally unreadable directories; when nothing is readable it falls back to the app directory with a single toast, and Back at the root returns to the main screen.
- **Hardware info page breathes at the bottom**: the pager moved up, 12-row card slack 6→20 px, portrait pager buttons 150→118 px, page label shortened to `第 2/3 页 · 36 项` — text no longer overlaps the buttons.
- **Touch gestures**: vertical swipe paging in file/text pages and horizontal swipe paging in hardware info (56 design-px threshold, primary axis > 1.3× secondary), plus a 240 ms tap debounce; the hint text now advertises swipe paging.
- **Keep-awake**: both WinCE programs call `SystemIdleTimerReset` every 10 s so car units no longer blank the screen (Android already used `FLAG_KEEP_SCREEN_ON`).
- **Unified button shape**: the top-bar Settings / Exit entries now reuse the theme-pill rounded glass frame (outer glow + translucent theme fill + double stroke + top highlight), with glyphs capped at 0.60× button height and equal top/bottom margins; one shared routine across Android, WinCE and the offline preview, guarded by a new consistency check.
- **WinCE file page empty state**: a two-line card notice when a folder cannot be read, matching Android.
- **Fonts**: `entry_font.dat` regenerated to cover the new swipe-hint characters.
- **Docs & site**: home page intro, README and manuals now describe “rounded capsule top-bar entries”; every Android preview screenshot and the hardware page shot were re-rendered.
- **Version & release**: `versionCode 28 / versionName 2.2.6`, WinCE About v2.2.5 (CarEntry.exe was not rebuilt in this release; fixed in v2.2.7); publishes APK, WinCE package and Android source zip.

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
