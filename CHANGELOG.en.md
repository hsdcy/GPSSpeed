# Changelog

All releases are published on [GitHub Releases](https://github.com/hsdcy/GPSSpeed/releases/latest); project changelog page: [https://hsdcy.github.io/GPSSpeed/changelog.en.html](https://hsdcy.github.io/GPSSpeed/changelog.en.html).

> Only the current release (v2.3.4) changelog and upgrade notes are kept here; older release records are no longer shown.

## v2.3.4 · 2026-12-26

### New features
- **Recent 5 trips & parked auto-archive**: added `history.dat` (latest first); the Recent Trips card cycles on tap and upgrades seed the first entry from Last Trip; new "Auto-archive after 10 min parked" switch (off by default, `auto_archive=1` on WinCE).
- **Automatic night dim**: Android Display & Theme modal adds an "Auto night" capsule for 35% brightness from 19:00 to 07:00; selecting a display mode manually exits auto mode.
- **WinCE manual serial fallback**: GNSS Detection adds a "Manual" dialog to pick COM1–COM9 and 4800/9600/19200/38400/115200 and write `config.ini`, working even when auto-detect fails or config.ini is missing.
- **GNSS weak-signal hints & feedback export**: Android GNSS and WinCE Satellite Status show HDOP and yellow weak-signal hints; Android Feedback also exports `feedback.txt` to the app folder.

### Fixes and consistency
- **Android English completeness**: added 45+ missing translations across speed calibration, Display & Theme, alarm preview, File Manager, satellite legend and notifications, removing mixed output such as `Standard玻璃`; new `check_lang.py` checks coverage and key widths.
- **NMEA / Location fusion fix**: valid GGA/RMC always refresh the fix timestamp, fixing periodic fix timeouts on GGA-only / speedless devices; Location speed is suppressed only when RMC speed or VTG is active; WinCE GGA refresh aligned.
- **Overspeed & stability hardening**: both platforms require speed above limit +2 km/h for 1 second and clear below limit −2 km/h; presets expanded to 9 steps including 30/50/70; alarm-off state labelled "Off·Vibe"; Android guards foreground-service permission failures and uses `BOOT_COUNT` for reboot detection.
- **CSV & docs alignment**: Android export is now `stats.csv` with four columns `section,metric,value,unit` (including recent-trip rows); fixed README advanced-settings card counts (Android 6 / WinCE 4) and WinCE fix timeout (3 s) wording.

### Upgrade notes
- **Android overwrite upgrade**: same package and signing key, `versionCode 35` (`versionName 2.3.4`); settings and stats are kept and `history.dat` is created automatically on first run.
- **WinCE overwrite upgrade**: executable names and config keys stay compatible — overwrite the old folder; `history.dat` is created at runtime and `auto_archive=1` enables parked auto-archive.
- **Packages & parity**: the WinCE runtime zip excludes source; version, docs, site, changelog and GitHub Release are refreshed on both platforms together.
