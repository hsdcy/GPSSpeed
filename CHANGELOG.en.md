# Changelog

All releases are published on [GitHub Releases](https://github.com/hsdcy/GPSSpeed/releases/latest); project changelog page: [https://hsdcy.github.io/GPSSpeed/changelog.en.html](https://hsdcy.github.io/GPSSpeed/changelog.en.html).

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
