# Changelog

All releases are published on [GitHub Releases](https://github.com/hsdcy/GPSSpeed/releases/latest); project changelog page: [https://hsdcy.github.io/GPSSpeed/changelog.en.html](https://hsdcy.github.io/GPSSpeed/changelog.en.html).

> Changes are grouped by module, with upgrade notes (affected platforms and caveats); older releases remain below and on GitHub Releases.

## v2.3.3 · 2026-12-26

### Themes and visuals
- **Hard-edged background art removed**: eliminated every hard-edged shape — Moonlight Silver's full-width rectangular fog bars and hard moon rings, Sky Blue's large hard ellipses and straight light beams, Warm White's rays/cloud blobs, plus hard bands, grids and rings in Aurora, Nebula, Neon, Amber and Rose; backgrounds now keep only the smooth three-stop gradient, broad soft glows and tiny star dots (dark themes only).
- **Gradient banding suppressed**: added faint triangular dithering before 8-bit quantization to break up concentric banding from glows and vignettes; all 136 Android backgrounds (8 themes × 17 groups) and 12 Settings backgrounds were regenerated.
- **WinCE skins refreshed from the same source**: all 8 WinCE 800×480 main-screen skins were regenerated with the same renderer, keeping light/dark background quality consistent with Android.
- **Lighter assets**: removing large decorative shapes reduced the background WebP sizes, with no increase in package weight.

### UI and consistency
- **Previews and screenshots refreshed**: Settings home screenshots at 2K / 1024×600 / 1920×720, About landscape/portrait previews, the WinCE 800×480 main-screen screenshot and the changelog page screenshot were all re-rendered for v2.3.3.
- **Docs and site aligned**: Chinese/English README, homepage, About details and changelog now read v2.3.3 / Build 34 and record this background cleanup.

### Upgrade notes
- **Overwrite upgrade**: Android package name and signing key are unchanged with a higher versionCode; WinCE executable names and config are unchanged — overwriting the old folder replaces `skin*.bmp` in place.
- **No logic changes**: this release only changes background rendering and release metadata; GPS, stats, compass, Earth and Settings behavior are untouched.
- **WinCE package excludes source**: the WinCE install archive now keeps only runtime files — executables, fonts, 8 skins, 8 boot screens, alarm audio, config, manual and screenshots — with the `源码\` folder removed and the runtime `alarm_beep.wav` / `alarm_voice.wav` files placed in the package root; source and build notes remain in the GitHub repository, with the Android source archive distributed as a separate asset.

## v2.3.2 · 2026-12-26

### Themes and visuals
- **Trimmed to 8 themes**: removed Aurora Cyan (old ID 2) and Rose Pink (old ID 8); the fixed set is Starry Blue, Neon Red, Amber Orange, Firefly Green, Twilight Purple, Moonlight Silver, Sky Blue, Warm White. Android backgrounds are now 136 (8 themes × 17 groups); old `skin=2/8` configs migrate automatically to Starry Blue / Neon Red.
- **Unified Earth module upgrade**: all 8 skins share mild desaturation/darkening plus a theme halo and 1.4px rim; landscape / head-unit views project a current-location marker by lat/lon (dimmed about 15% without a fix); Android adds a subtle breathing halo when fixed while WinCE stays static.
- **Compass module upgrade**: a heading angle is added under the center direction text (`015°`, dim leading zero; no fix `--` / `---°`); low-pass heading filtering while moving, ±3° hysteresis on 16-point switches, hold last valid heading below 3 km/h; outer theme halo + 1.2px rim, longer/bolder 45°/90° major ticks, 1px dark needle outline, and darker center text on light themes.
- **WinCE boot screens 2.0**: all 8 share a three-level text layout (raised title, aligned subtitle divider, light version caption without the old capsule frame, ~38px bottom safe margin); the two light skins smooth the background, and Neon Red / Firefly Green keep a text safety pad.

### UI and consistency
- **Cross-platform unity and safe areas**: top-bar / module buttons and every Settings page button use the capsule-glass style; main-screen icons, Settings home icons, and file-manager icons share geometry and palette across Android and WinCE; decorative effects were cleared from theme safe zones so stars/beams no longer clash with ghost digits or text.
- **About and privacy wording unified**: Android shows the same complete facts in portrait and landscape (long portrait values wrap to two lines instead of dropping platform/feature/privacy info); privacy copy states no IMEI/IMSI/SMS/contacts access; the phone-state permission requested by SIM Detection is documented as used only for SIM state, network type, and signal strength; WinCE About adds “no device identity or communication info access”.
- **Settings and stats wording aligned**: Android Advanced subtitle is now “Alert · Filter · Calib · Display · Language” and WinCE “Alert · Filter · Calib · Theme”, matching the actual cards; Android's stats toggle is now “Clear all stats on reboot (default off)”, matching `resetAllLocked()` and WinCE `stats_clear_on_boot`; the SIM permission-denied banner states the permission purpose.
- **Docs and site synced**: Chinese README, English README, and English homepage now state 8 themes / 136 backgrounds and cover Earth, compass, boot screens 2.0, and a platform capability matrix; the homepage hero is shortened to a lead + feature pills + scope line with the new matrix; Android / WinCE manuals fix the background arithmetic and match the latest specs.

### Upgrade notes
- Package name, signing key, and executable names are unchanged on both platforms; overwrite upgrade keeps settings and stats. When overwriting an old WinCE folder, delete obsolete `skin2/8.bmp` and `boot2/8.bmp` files first.
- The WinCE full package includes only `GPSSpeed.exe` and `CarEntry.exe`, no `MobileNavigator.exe`; rename to the original navigation entry per the manual if needed.
- The changelog now groups items by module (Themes & visuals / UI & consistency / Upgrade notes); older entries remain below, while the web page shows only the latest version.

## v2.3.1 · 2026-12-24

### Key changes
- **Cross-platform visual parity**: WinCE satellite glyph, gear, compass pointer and coordinate divider, plus the 8 Settings icons and file-list icons, match Android geometry and palette; extra WinCE icon boxes removed.
- **Docs and checks**: new `docs/UI_STYLE.md` visual spec; preview icons match the Android Java app; changelog trimmed to 2–3 key changes per release.
- **Version and release**: `versionCode 32 / versionName 2.3.1`, WinCE About shows v2.3.1, packages and screenshots refreshed.

## v2.3.0 · 2026-12-23

### Key changes
- **Capsule glass buttons everywhere**: every button, chip and toggle on the main screen and all Settings pages is now a capsule (corner radius = half height) with the same glass frame.
- **WinCE integer fixed-point redraw**: the capsule frame uses a pure integer fixed-point distance field, bringing page switches back to about 1 s.
- **Version and release**: `versionCode 31 / versionName 2.3.0`, with docs, screenshots and all three packages refreshed.

## v2.2.8 · 2026-12-23

### Key changes
- **Repo-wide audit**: 14 doc / code / metadata mismatches fixed; Android About renamed to "Android Edition", file-manager back exits straight to Settings.
- **WinCE NMEA merged into GNSS**: Settings home trimmed to 8 tiles; GNSS page header links NMEA log and satellite status.
- **Version and release**: `versionCode 30 / versionName 2.2.8`.

## v2.2.7 · 2026-12-23

### Key changes
- **WinCE package deduplicated**: no duplicate exe/font copies in the source subfolder; `CarEntry.exe` rebuilt so About reports the right version.
- **Version and release**: `versionCode 29 / versionName 2.2.7`.

## v2.2.6 · 2026-12-23

### Key changes
- **Interaction and layout fixes**: file-manager empty-state wrapping, smarter parent navigation, hardware page spacing, swipe paging, always-on screens.
- **Top-bar entries unified**: Settings / Exit share the theme-pill rounded glass frame.
- **Version and release**: `versionCode 28 / versionName 2.2.6`.

## v2.2.5 · 2026-12-23

### Key changes
- **WinCE main screen synced**: skin bitmaps generated from the Android legacy canvas; theme contrast and settings subtitle truncation fixed.
- **Cleanup**: dead code removed, cross-platform geometry and theme-colour checks added.
- **Version and release**: `versionCode 27 / versionName 2.2.5`.

## v2.2.4 · 2026-12-23

### Key changes
- **Portrait Settings**; redundant main-screen lines removed, Earth enlarged and four modules centered.
- **800×480 legacy canvas rebuilt** from the same source as WinCE skins.
- **Version and release**: `versionCode 26 / versionName 2.2.4`.

## v2.2.3 · 2026-12-23

### Key changes
- **Full project fixes**: stats persistence, archive-trip, top-bar badges, compass directions, WinCE dual-slot writes.
- **Site and docs synced**: automated size/download stats, `release.json` and consistency checks added.
- **Version and release**: `versionCode 25 / versionName 2.2.3`.

## v2.2.2 · 2026-12-23

### Key changes
- **Feedback channels**: GitHub issue forms, Discussions, site feedback section, About feedback button and WinCE `feedback.txt` export.
- **Version and release**: `versionCode 24 / versionName 2.2.2`.

## v2.2.1 · 2026-12-23

### Key changes
- **Lower-wear stats persistence**: dual-slot writes with FNV checks, skipped when idle; satellite status page and About version fixed.
- **Version and release**: `versionCode 23 / versionName 2.2.1`.

## v2.2 · 2026-12-23

### Key changes
- **Settings hub rebuilt**: 8 tiles, stats dashboard with CSV export, advanced settings, satellite page, bilingual UI; WinCE serial-port detection with fallback.
- **Stats schema v3**: current / total / last trip with power-loss protection.
- **Version and release**: `versionCode 22 / versionName 2.2`.

## v2.1 · 2026-12-23

### Key changes
- **Android portrait redesign**: Earth removed, compass enlarged, WindowInsets safe areas; WinCE gains `screen_margin`.
- **Version and release**: `versionCode 21 / versionName 2.1`.
