#!/usr/bin/env python3
"""Generate docs/changelog.en.html from CHANGELOG.en.md using the styles of docs/changelog.html."""
from pathlib import Path
import html
import re

ROOT = Path(__file__).resolve().parent.parent
md = (ROOT / 'CHANGELOG.en.md').read_text(encoding='utf-8')
base = (ROOT / 'docs' / 'changelog.html').read_text(encoding='utf-8')
style = re.search(r'<style>.*?</style>', base, re.S).group(0)

m = re.search(r'^##\s+(v[^\s]+)\s*·\s*(.+)$', md, re.M)
if not m:
    raise SystemExit('version header not found in CHANGELOG.en.md')
version, date = m.group(1), m.group(2).strip()
rest = md[m.end():]

sections = []
cur = None
for raw in rest.splitlines():
    line = raw.rstrip()
    if line.startswith('## '):
        break  # 页面与 CHANGELOG 仅展示当前最新版本
    if line.startswith('### '):
        cur = (line[4:].strip(), [])
        sections.append(cur)
    elif line.startswith('- ') and cur is not None:
        cur[1].append(line[2:].strip())

def inline(text):
    text = html.escape(text)
    text = re.sub(r'`([^`]+)`', r'<code>\1</code>', text)
    text = re.sub(r'\*\*([^*]+)\*\*', r'<strong>\1</strong>', text)
    return text

def section_html(title, bullets):
    items = '\n'.join(f'          <li>{inline(b)}</li>' for b in bullets)
    return f'''      <section class="log-section">
        <div class="section-head"><span class="dot"></span><h2>{html.escape(title)}</h2><span class="count">{len(bullets)} items</span></div>
        <ul class="log-list">
{items}
        </ul>
      </section>'''

sections_html = '\n'.join(section_html(t, b) for t, b in sections)
highlights = [
    ('New features', 'Android + WinCE', 'Recent 5 trips (history.dat), optional 10-minute parked auto-archive, Android automatic night dim, WinCE manual COM/baud fallback, HDOP weak-signal hints and Android feedback.txt export.'),
    ('Fixes & consistency', 'Android + WinCE', '45+ English UI translations added; NMEA/Location fusion and fix-timeout fix; overspeed 1 s debounce + ±2 km/h hysteresis with 30/50/70 presets; foreground-service guard and unified stats.csv.'),
    ('Checks & release', 'v2.3.4 · Build 35', '`versionCode 35 / versionName 2.3.4`; APK, WinCE runtime package, Android source archive, site and GitHub Release refreshed together.'),
    ('Upgrade notes', 'Overwrite install', 'Android keeps the same package and signing key; WinCE overwrites the old folder; history.dat is created automatically; the WinCE package still excludes source.'),
]
hl_html = '\n'.join(
    f'        <div class="hl-card"><div class="hl-k">{html.escape(k)}</div><div class="hl-t">{html.escape(t)}</div><p>{inline(d)}</p></div>'
    for k, t, d in highlights
)

page = f'''<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Changelog · GPSSpeed {html.escape(version)}</title>
  <meta name="description" content="GPSSpeed {html.escape(version)} changelog: recent 5 trips, parked auto-archive, automatic night dim, WinCE manual serial fallback, HDOP weak-signal hints, 45+ English translations, NMEA fusion fix and unified stats.csv.">
  <meta name="theme-color" content="#050b15">
  <link rel="canonical" href="https://hsdcy.github.io/GPSSpeed/changelog.en.html">
  <link rel="alternate" hreflang="zh-CN" href="https://hsdcy.github.io/GPSSpeed/changelog.html">
  <link rel="alternate" hreflang="en" href="https://hsdcy.github.io/GPSSpeed/changelog.en.html">
  <link rel="icon" type="image/svg+xml" href="assets/favicon.svg">
  <link rel="apple-touch-icon" href="assets/icon-512.png">
  {style}
</head>
<body>
  <div class="wrap">
    <nav class="nav">
      <div class="brand"><a href="index.en.html" style="display:inline-flex;align-items:center;gap:10px;color:#fff"><img class="brand-icon" src="assets/favicon.svg" alt="" style="border:0;border-radius:7px;box-shadow:none;display:block">GPSSpeed</a></div>
      <div class="nav-links">
        <a href="index.en.html">Home</a>
        <a href="index.en.html#features">Features</a>
        <a href="index.en.html#downloads">Download</a>
        <a href="https://github.com/hsdcy/GPSSpeed">GitHub</a>
        <a href="https://github.com/hsdcy/GPSSpeed/releases/latest">Latest release</a>
        <a href="https://github.com/hsdcy/GPSSpeed/blob/main/CHANGELOG.en.md">CHANGELOG.en.md</a>
        <span class="lang-switch"><a href="changelog.html">中文</a><a href="changelog.en.html" class="active">EN</a></span>
      </div>
    </nav>

    <header class="hero">
      <div class="eyebrow">CHANGELOG · RELEASE NOTES</div>
      <h1>GPSSpeed {html.escape(version)} Changelog</h1>
      <div class="meta">
        <span class="pill ver">Version {html.escape(version)}</span>
        <span class="pill">Released {html.escape(date)}</span>
        <span class="pill">Android 6.0–17 · WinCE 6.0</span>
        <span class="pill">Offline · No data collection</span>
      </div>
      <p>An offline GPS digital speedometer for Android phones, Android head units and WinCE 6.0 car stereos. This page follows each release and groups the key changes plus upgrade notes by module (affected platforms and caveats); this page and CHANGELOG.md keep only the current release; older release records are no longer shown.</p>
      <div class="hero-actions">
        <a class="btn primary" href="https://github.com/hsdcy/GPSSpeed/releases/latest">Download {html.escape(version)}</a>
        <a class="btn" href="https://github.com/hsdcy/GPSSpeed">View GitHub repository</a>
      </div>
    </header>

    <section class="highlights" aria-label="Release highlights">
{hl_html}
    </section>

    <main class="log-wrap">
{sections_html}
    </main>

    <section class="footer-card">
      <p>Generated from <code>CHANGELOG.en.md</code> in the repository; every release also updates the changelog page and GitHub Release.</p>
      <div class="foot-links">
        <a href="index.en.html">Home</a>
        <a href="https://github.com/hsdcy/GPSSpeed/releases/latest">Releases</a>
        <a href="https://github.com/hsdcy/GPSSpeed">GitHub repository</a>
        <a href="https://github.com/hsdcy/GPSSpeed/blob/main/CHANGELOG.en.md">Markdown source</a>
        <a href="https://github.com/hsdcy/GPSSpeed/issues/new/choose">Report a bug</a>
        <a href="https://github.com/hsdcy/GPSSpeed/discussions">Discussions</a>
        <a href="changelog.html">中文</a>
      </div>
    </section>

    <footer class="page-foot">
      <span>GPSSpeed · Changelog</span>
      <span>Version {html.escape(version)} · {html.escape(date)}</span>
    </footer>
  </div>
</body>
</html>
'''
out = ROOT / 'docs' / 'changelog.en.html'
out.write_text(page, encoding='utf-8')
print('wrote', out, 'sections=', len(sections), 'version=', version)
