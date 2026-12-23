# Changelog

All releases are published on [GitHub Releases](https://github.com/hsdcy/GPSSpeed/releases/latest); project changelog page: [https://hsdcy.github.io/GPSSpeed/changelog.en.html](https://hsdcy.github.io/GPSSpeed/changelog.en.html).

## v2.2.2 · 2026-12-23

### Feedback channels (GitHub + website + in-app)
- The repository now ships GitHub Issue form templates: `.github/ISSUE_TEMPLATE/bug_report.yml` (platform dropdown, app version, device and screen, theme, steps, expected/actual result, extra info, privacy confirmation; applies the `bug` label automatically), `feature_request.yml` (feature ideas; `enhancement` label) and `config.yml` (blank issues disabled; links to Discussions, the changelog page and the latest release). GitHub Discussions is enabled.
- The project homepage (Chinese and English) gains a Feedback section and a nav entry: three cards — open the bug report form, submit a feature request (with a Discussions link) and copy the report template — plus a note about the `feedback.txt` / `stats.csv` exports. "Copy report template" copies the matching-language template purely on the client. The homepage and both changelog pages add feedback and Discussions links to the footer; the Chinese and English READMEs gain a Feedback section.
- Android About page now has three buttons — Feedback / Refresh / Back to Settings — and the GitHub repo row opens the repository. Tapping Feedback opens the bug report form in the system browser prefilled with platform, version, model and resolution, and copies the diagnostic template (Chinese or English) to the clipboard; the app requests no network permission and uploads nothing.
- The WinCE About page now shows 10 rows (row height 40→36, step 42→38, still fitting a single 800×480 screen) with a new final row, Feedback. Tapping it exports `feedback.txt` (UTF-8 with BOM) to the program folder: version, screen resolution, config summary (COM port, baud rate, speed offset, filter, skin, timezone, flush interval, clear-on-boot, speed limit) plus a report template and the submission URL.

### Version and release
- Version bumped to v2.2.2 (patch): Android `versionCode 24 / versionName 2.2.2`, WinCE About page `v2.2.2`; both `entry_font.dat` fonts regenerated and the offline About preview updated.
- Assets: `GPSSpeed-v2.2.2-android.apk`, `GPSSpeed-v2.2.2-android-source.zip`, `GPSSpeed-v2.2.2-wince.zip`.

## v2.2.1 · 2026-12-23

### Storage-card wear reduction (stats flush)
- WinCE stats now alternate between `stats.dat` and `stats.bak` with in-place overwrite, removing the create-tmp / write / delete-bak / rename-twice chain; directory-entry churn per flush drops from about 4 to 0 while one intact copy is always kept.
- Both platforms compare the stats payload (ignoring sequence, timestamp and checksum) before writing and skip the write when nothing changed, so idle sessions no longer write at all.
- Flush interval changed from 2 s driving / 10 s idle to 5 s / 15 s, so at most the last 5 seconds of distance can be lost on power loss (about 167 m at 120 km/h). WinCE gains a new `stats_flush_ms` key in `config.ini` (default 5000, range 1000-60000).
- Android no longer mirrors the whole stats record into SharedPreferences on every `saveStats()`; the legacy keys are synced only on archive, reset and boot-archive paths.
- Estimated yearly card writes drop from roughly 30-70 GB to 1.5-11 GB for two hours of driving per day.

### Satellite page naming and table layout
- "Orbital satellites" was renamed to "卫星状态 / Satellite Status", since the page shows live satellites, C/N0 bars and the constellation/band table rather than only an on-orbit count.
- Constellation and country are now separate columns: constellation left-aligned, country right-aligned to a shared column, so "美国 / 中国 / 俄罗斯 / 欧盟 / 日本" line up on the right edge.
- On WinCE at 800x480, more than 18 live satellites now show PRN codes only (no band captions) to avoid cramped two-line labels.

### About-page version fix
- Fixed the About page always showing v2.1 · Build 21: `android/build.sh` hard-coded `--version-code 21 --version-name 2.1` and never read `app/build.gradle`. The script now extracts both values from `build.gradle` and prints them during the build; `aapt2 dump badging` confirms the packaged version.
- The About page feature line now reads GNSS/卫星状态.

### Fonts and assets
- WinCE font sets 2/3/4/9 now carry the full CJK character table, fixing strings that vanished entirely (satellite status, country and band names) because glyphs were missing.

### Version and release
- Version bumped to v2.2.1 (patch): Android `versionCode 23 / versionName 2.2.1`, WinCE About page `v2.2.1`.
- Assets: `GPSSpeed-v2.2.1-android.apk`, `GPSSpeed-v2.2.1-android-source.zip`, `GPSSpeed-v2.2.1-wince.zip`.

## v2.2 · 2026-12-23

### Settings center rebuild and bilingual UI
- Settings home now has 8 function cards: Stats Settings, GNSS Test, Advanced Settings, File Manager, Hardware Info, WiFi Test, SIM Test and About; card borders, radii, chamfered icons and text hierarchy are unified.
- Settings home cards are reordered by usage frequency and semantic pairing: Stats Settings / GNSS Test → Advanced Settings / File Manager → Hardware Info / WiFi Test → SIM Test / About, putting frequent entries first; WinCE mirrors it as Stats Settings / GNSS Test → Advanced Settings / NMEA Log → File Manager / Hardware Info with About / WinCE Desktop / Exit Settings at the bottom, and both platforms drive drawing and touch hit-testing from the same order table so icons and targets cannot drift.
- Added full Chinese/English switching: dashboard, Settings home, Stats Settings, Advanced Settings, Satellites, File Manager, Hardware Info, GNSS/WiFi/SIM tests and About are translated; language can be switched instantly in Advanced Settings without restarting.
- Stats Settings is redesigned as dashboard cards: This Trip (top/average speed, trip distance, moving time and GPS-loss count/seconds), Totals (total distance, total moving time, trip count) and Last Trip (distance, moving time, top speed); actions include Archive Trip, Reset Trip, Reset Totals with confirmation, plus CSV export (Trip / Totals / Last).
- Added Advanced Settings: Android uses a 2×3 tile grid (single column on narrow screens), WinCE uses three full-width cards. Android supports speed alert (Off / 40 / 60 / 80 / 100 / 120 km/h with red digits, beep and vibration), GPS filter (Standard / Smooth / Responsive), speed offset (-5 to +5 km/h), speed units (km/h + km / mph + mi / knots + nmi with synchronized conversion), display mode (Standard / Night 35% / HUD Mirror) and language; WinCE supports speed alert, GPS filter, speed offset and CSV export.
- Unified Hardware Info, GNSS Test, WiFi Test, SIM Test, About, File Manager and Text Viewer pages with consistent card borders, radii, status bars, label sizes and colors; Android File Manager adds app/public directory switch, sorting, search, hidden files, multi-select delete and system sharing; Text Viewer reads files up to 512 KB; Hardware Info paginates SoC, CPU, memory, storage, GPU and uptime details.

### Satellite page and GNSS diagnostics
- Satellites page is rebuilt into four sections: summary card (live count, ~136 in orbit, main search band) → bar-chart card (SNR 0–50 dB-Hz grid lines, constellation colors, centered empty state) → constellation/band table (GPS / BeiDou / GLONASS / Galileo / QZSS with live “found N” column) → band axis (1176 / 1227 / 1269 / 1561 / 1575.42 / 1602 MHz, main band highlighted).
- Android plots up to the strongest 32 satellites with an overflow note; WinCE plots up to the strongest 24 at 800×480 to avoid crowding; empty states and English text are fully adapted.
- WinCE adds a GPS COM port / baud-rate detection and settings page (scans COM ports and saves config); the main program adds automatic baud fallback: after 3.2 s without valid NMEA at the preferred rate it retries 4800 / 19200 / 38400 / 115200, reducing failures from mismatched serial settings.
- Faster speed/time response: Android location update interval increases from 1000 ms to 500 ms; WinCE removes duplicate RMC/VTG sampling, applies adaptive speed filtering and combines GPS fractional seconds with a system millisecond anchor for time display, removing about 1 s of truncation delay.

### Trip recording and power-loss protection
- Both platforms upgrade to stats format v3 storing This Trip, Totals and Last Trip separately; Android uses `stats.dat` / `stats.bak` / `stats.tmp` with sequence and checksum, WinCE uses primary/backup files with FNV-1a checksum; writes rotate through temp files with fsync so at least one valid copy always remains, with automatic fallback and rebuild.
- Default retention policy changes: total distance, total moving time, trip count and Last Trip survive reboots; This Trip is archived as Last Trip after reboot/power loss; during GPS loss distance and moving time freeze while loss count/seconds accumulate separately. The legacy full-clear behavior remains available by disabling cumulative retention in Android Stats Settings or setting `stats_clear_on_boot=1` in WinCE `config.ini`.
- Stats flush frequency increases to about every 2 s while moving and every 10 s while stationary, limiting power-loss loss to the last 1–2 s; GPS filter, speed alert and unit conversion apply consistently to dashboard and statistics.

### Boot screens and dashboard refinements
- Android removes the old 10 custom boot images that did not fit portrait screens and uses the system splash screen (black background + app icon, compatible with Android 12+ SplashScreen); WinCE updates all 10 boot images with revised wording and version mark.
- Dashboard top-bar buttons, compass arrow, coordinate separators, symmetric divider lengths, portrait module order (time → skin → satellites → altitude → latitude) and larger compass direction text are unified; skin backgrounds and font atlases are regenerated on both platforms.
- Android adds the `VIBRATE` permission for speed alerts and a `FileShareProvider` for secure in-app file sharing; WinCE settings/main fonts, resources and text are updated in sync.

### Version and release
- Version bumped to v2.2: Android `versionCode 22 / versionName 2.2`, WinCE About `v2.2`.
- Release assets are named `GPSSpeed-v2.2-android.apk`, `GPSSpeed-v2.2-android-source.zip` and `GPSSpeed-v2.2-wince.zip`; only the latest release record is kept.

## v2.1 · 2026-12-23

### Portrait experience, top-bar entries and screen safe areas
- Android portrait now removes the Earth and its orbit rings; the compass becomes centered and enlarged (radius 92 → 132 on 19.5:9). All 60 portrait backgrounds (6 ratios × 10 themes) are regenerated.
- Android phone portrait, landscape and Settings all use `WindowInsets` / `DisplayCutout` safe areas to avoid punch-holes, notches, system bars, gesture areas and large rounded corners, with minimum breathing margins and edge-sampled background gradients (no stretching or black bars).
- On Honor Magic9 standard edition portrait, the date clears the punch-hole and the dashboard scales down to about 91% with full visible frame margins.
- Main-screen function entries move from the bottom bar to the top-bar corners: the bottom strip is removed and Settings / Exit become chamfered HUD badges (Android portrait 52×48 with 1.55× icons; landscape 42×34–46×38; WinCE 44×36 with 1.45× icons), giving a larger visual area and touch target while avoiding the bottom gesture area. Coordinates move into the extended bottom panel on Android, while WinCE keeps coordinates centered in its footer.
- Android landscape phone ratios also adopt safe-area fitting; car/wide/4:3 fixed canvases keep contain.

### Main-screen details and unified statistics module
- Removed the redundant horizontal divider between the speed digits and the statistics inner panel, keeping only the rounded inner-panel border; the portrait speed title/unit move up, digits resize from 82×98 to 80×96, and the clearance above the statistics panel grows from about 13 to 18 design units.
- Removed decorative side lines/dots around coordinates so long coordinate strings stay clean; the portrait satellite row shifts by 2 units for optical vertical centering of label, value and status.
- Satellite count and altitude remove ghost leading zeros and show natural numbers (`9 已定位`, `128 m`, `--` when unavailable); altitude values are right-aligned at a fixed gap before `m`, whose right edge aligns with “已定位”; WinCE follows the same rules.
- Android portrait, Android landscape and WinCE all use unified statistics rules: natural numbers, right-aligned values, fixed unit column, driving time shown as `00:09 时:分`, and `--` when no valid data exists.
- Statistics values use a softer secondary cool white (dark themes ~`#D4E0EF`, light themes deep ink blue) while main speed stays pure white; WinCE skins remove legacy colon dots and `font.dat` is regenerated with `时:分` glyphs; `config.ini` adds `screen_margin=0..60` as a configurable safe margin for rounded-corner/overscan panels.
- Trip stats now clear on power loss/reboot by default: Android `clear_stats_on_boot` defaults to enabled and WinCE `stats_clear_on_boot` defaults to `1`; both can still be disabled in Android Settings → Stats Settings or WinCE `config.ini` to retain cumulative stats across reboots.

### Version and release
- Version remains v2.1 (Android `versionCode 21 / versionName 2.1`, WinCE About `v2.1`); UI refinements are merged into the v2.1 changelog and release assets.
- Release assets are named `GPSSpeed-v2.1-android.apk`, `GPSSpeed-v2.1-android-source.zip` and `GPSSpeed-v2.1-wince.zip`; only the latest v2.1 release is kept.
