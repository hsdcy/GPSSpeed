# Changelog

All releases are published on [GitHub Releases](https://github.com/hsdcy/GPSSpeed/releases/latest); project changelog page: [https://hsdcy.github.io/GPSSpeed/changelog.en.html](https://hsdcy.github.io/GPSSpeed/changelog.en.html).

> Only the current release (v2.3.3) changelog and upgrade notes are kept here; older release records are no longer shown.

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
