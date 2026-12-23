# Changelog

All releases are published on [GitHub Releases](https://github.com/hsdcy/GPSSpeed/releases/latest); project changelog page: [https://hsdcy.github.io/GPSSpeed/changelog.en.html](https://hsdcy.github.io/GPSSpeed/changelog.en.html).

> Only major changes are listed per release; see Release notes and commit history for minor fixes.

## v2.3.1 · 2026-12-23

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
