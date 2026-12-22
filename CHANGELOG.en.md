# Changelog

All releases are published on [GitHub Releases](https://github.com/hsdcy/GPSSpeed/releases/latest); project changelog page: [https://hsdcy.github.io/GPSSpeed/changelog.en.html](https://hsdcy.github.io/GPSSpeed/changelog.en.html).

## v2.1 · 2026-12-23

### Portrait experience and screen safe areas
- Android portrait now removes the Earth and its orbit rings; the compass becomes centered and enlarged (radius 92 → 132 on 19.5:9). All 60 portrait backgrounds (6 ratios × 10 themes) are regenerated.
- Android phone portrait, landscape and Settings all use `WindowInsets` / `DisplayCutout` safe areas to avoid punch-holes, notches, system bars, gesture areas and large rounded corners, with minimum breathing margins and edge-sampled background gradients (no stretching or black bars).
- On Honor Magic9 standard edition portrait, the date clears the punch-hole, bottom buttons move above the gesture area, and the dashboard scales down to about 91% with full visible frame margins.
- Android landscape phone ratios also adopt safe-area fitting; car/wide/4:3 fixed canvases keep contain.

### Unified statistics module on all platforms
- Android portrait, Android landscape and WinCE all use the same statistics rules: natural numbers (no ghost leading zeros), right-aligned values, fixed unit column, driving time shown as `00:09 时:分`, and `--` when no valid data exists.
- Statistics values use a softer secondary cool white (dark themes ~`#D4E0EF`, light themes deep ink blue) while main speed stays pure white; the portrait speed title moves up slightly and digit height 102→98, increasing the gap above the statistics panel from ~4 to ~13 design units.
- WinCE skins remove legacy colon dots and `font.dat` is regenerated with `时:分` glyphs; `config.ini` adds `screen_margin=0..60` as a configurable safe margin for rounded-corner/overscan panels.

### Version and release
- Version bumped to v2.1 (Android `versionCode 21 / versionName 2.1`, WinCE About `v2.1`).
- Release assets are named `GPSSpeed-v2.1-android.apk`, `GPSSpeed-v2.1-android-source.zip` and `GPSSpeed-v2.1-wince.zip`; only the latest v2.1 release is kept.
