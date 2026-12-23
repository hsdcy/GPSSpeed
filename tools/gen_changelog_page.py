#!/usr/bin/env python3
"""Generate docs/changelog.html from CHANGELOG.md.

Usage: python3 tools/gen_changelog_page.py
No third-party dependencies; all styles are inline for GitHub Pages.
"""
from pathlib import Path
import html
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parent.parent
md = (ROOT / 'CHANGELOG.md').read_text(encoding='utf-8')

m = re.search(r'^##\s+(v[^\s]+)\s*·\s*(.+)$', md, re.M)
if not m:
    raise SystemExit('version header not found in CHANGELOG.md')
version, date = m.group(1), m.group(2).strip()
rest = md[m.end():]

sections = []
cur = None
for raw in rest.splitlines():
    line = raw.rstrip()
    if line.startswith('## '):
        break  # 页面只展示当前最新版本，历史记录保留在 CHANGELOG 与 Release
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
        <div class="section-head"><span class="dot"></span><h2>{html.escape(title)}</h2><span class="count">{len(bullets)} 项</span></div>
        <ul class="log-list">
{items}
        </ul>
      </section>'''

sections_html = '\n'.join(section_html(t, b) for t, b in sections)
# highlight cards: first two sentences of key changes (static concise summary)
highlights = [
    ('全端按钮统一胶囊玻璃', '主界面 + 设置全部页面 / 子页', '顶栏设置 / 退出 / 换肤、返回 / 刷新 / 搜索、操作按钮、文件芯片与开关全部改为圆角 = 高度一半的胶囊形态玻璃底框：外圈柔光 + 半透明主题填充 + 双层描边 + 顶部高光。'),
    ('WinCE 设置程序整数定点', '页面重绘约 1 秒', '胶囊玻璃底框改用纯整数定点距离场与整数开方，规避 ARMv4T 无 FPU 的软浮点开销，页面切换延迟从 2.5–3.5s 降到约 1s。'),
    ('预览 / 文档 / 校验同步', '离线渲染与站点一致', '渲染脚本、README、站点与使用说明的按钮描述统一为胶囊玻璃；一致性校验改为断言圆角 = 高度一半且不存在切角徽章。'),
    ('版本 v2.3.0', 'Android + WinCE', '`versionCode 31 / versionName 2.3.0`，WinCE 关于页 v2.3.0；发布 APK、WinCE 完整包与 Android 源码包。'),
]
hl_html = '\n'.join(
    f'        <div class="hl-card"><div class="hl-k">{html.escape(k)}</div><div class="hl-t">{html.escape(t)}</div><p>{inline(d)}</p></div>'
    for k, t, d in highlights
)

page = f'''<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>更新日志 · GPS测速 {html.escape(version)}</title>
  <meta name="description" content="GPS测速 {html.escape(version)} 更新日志：全端按钮统一胶囊玻璃（主界面与设置全部页面 / 子页）、WinCE 设置程序整数定点重绘优化、文档与校验同步。">
  <meta name="theme-color" content="#050b15">
  <link rel="canonical" href="https://hsdcy.github.io/GPSSpeed/changelog.html">
  <link rel="alternate" hreflang="zh-CN" href="https://hsdcy.github.io/GPSSpeed/changelog.html">
  <link rel="alternate" hreflang="en" href="https://hsdcy.github.io/GPSSpeed/changelog.en.html">
  <link rel="icon" type="image/svg+xml" href="assets/favicon.svg">
  <link rel="apple-touch-icon" href="assets/icon-512.png">
  <style>
    :root {{
      --bg:#050b15; --panel:#0a1627; --panel2:#0d1e35; --line:rgba(72,180,230,.22);
      --text:#e8f3ff; --sub:#93aac6; --muted:#6f86a3; --accent:#22c8f0; --green:#3ee0a0;
    }}
    * {{ box-sizing:border-box; }}
    html {{ scroll-behavior:smooth; }}
    body {{
      margin:0; color:var(--text); font-family:"PingFang SC","Microsoft YaHei","Noto Sans CJK SC","Segoe UI",sans-serif;
      background:
        radial-gradient(1100px 520px at 78% -8%, rgba(34,200,240,.14), transparent 60%),
        radial-gradient(900px 500px at 8% 108%, rgba(62,224,160,.08), transparent 60%),
        var(--bg);
      line-height:1.7;
    }}
    a {{ color:var(--accent); text-decoration:none; }}
    a:hover {{ text-decoration:underline; }}
    .wrap {{ max-width:1000px; margin:0 auto; padding:28px 20px 64px; }}
    .nav {{ display:flex; align-items:center; justify-content:space-between; gap:16px; padding:4px 0 24px; flex-wrap:wrap; }}
    .brand {{ display:flex; align-items:center; gap:10px; font-weight:700; letter-spacing:.06em; color:#fff; }}
    .brand-icon {{ width:26px; height:26px; border:1px solid rgba(34,200,240,.55); border-radius:50%; display:grid; place-items:center; color:var(--accent); font-size:13px; box-shadow:0 0 18px rgba(34,200,240,.25) inset; }}
    .nav-links {{ display:flex; align-items:center; gap:18px; font-size:14px; color:var(--sub); flex-wrap:wrap; }}
    .nav-links a {{ color:var(--sub); }}
    .nav-links a:hover {{ color:var(--accent); text-decoration:none; }}
    .lang-switch {{ display:inline-flex; align-items:center; gap:4px; padding:3px 8px; border:1px solid var(--line); border-radius:999px; font-size:12px; color:var(--sub); }}
    .lang-switch a {{ color:var(--sub); padding:1px 5px; border-radius:999px; }}
    .lang-switch a.active {{ color:#041321; background:var(--accent); font-weight:700; }}
    .hero {{
      position:relative; border:1px solid var(--line); border-radius:18px; padding:34px 32px 28px;
      background:linear-gradient(135deg, rgba(15,36,62,.92), rgba(6,17,32,.94));
      box-shadow:0 24px 80px rgba(0,0,0,.35), inset 0 1px 0 rgba(255,255,255,.04);
      overflow:hidden;
    }}
    .hero::before {{ content:""; position:absolute; inset:0 0 auto 0; height:2px; background:linear-gradient(90deg, transparent, var(--accent), transparent); opacity:.75; }}
    .hero::after {{ content:""; position:absolute; right:-90px; top:-110px; width:300px; height:300px; border-radius:50%; border:1px solid rgba(34,200,240,.12); box-shadow:0 0 0 28px rgba(34,200,240,.035), 0 0 0 56px rgba(34,200,240,.02); pointer-events:none; }}
    .eyebrow {{ color:var(--accent); font-size:12px; letter-spacing:.22em; font-weight:700; }}
    h1 {{ margin:10px 0 12px; font-size:clamp(28px,4.6vw,44px); line-height:1.25; letter-spacing:.01em; }}
    .meta {{ display:flex; gap:10px; flex-wrap:wrap; margin:16px 0 18px; }}
    .pill {{ display:inline-flex; align-items:center; gap:6px; padding:5px 12px; border-radius:999px; border:1px solid var(--line); background:rgba(34,200,240,.07); color:#cfefff; font-size:13px; }}
    .pill.ver {{ color:var(--accent); border-color:rgba(34,200,240,.45); font-weight:700; }}
    .hero p {{ color:var(--sub); margin:0; max-width:760px; font-size:15px; }}
    .hero-actions {{ display:flex; gap:12px; flex-wrap:wrap; margin-top:24px; position:relative; z-index:1; }}
    .btn {{ display:inline-flex; align-items:center; gap:8px; padding:9px 16px; border-radius:10px; font-size:14px; font-weight:600; border:1px solid var(--line); color:#dff7ff; background:rgba(34,200,240,.08); }}
    .btn.primary {{ background:linear-gradient(135deg,#16b9de,#1e8fd3); border-color:transparent; color:#041321; box-shadow:0 8px 24px rgba(34,200,240,.22); }}
    .btn:hover {{ text-decoration:none; filter:brightness(1.08); }}
    .highlights {{ display:grid; grid-template-columns:repeat(4,1fr); gap:12px; margin:20px 0 8px; }}
    .hl-card {{ border:1px solid var(--line); border-radius:14px; padding:16px 16px 14px; background:linear-gradient(180deg, rgba(13,32,56,.8), rgba(8,20,38,.72)); }}
    .hl-k {{ color:var(--accent); font-weight:700; font-size:15px; }}
    .hl-t {{ color:#fff; font-size:14px; margin-top:2px; }}
    .hl-card p {{ margin:8px 0 0; color:var(--sub); font-size:12.5px; line-height:1.65; }}
    .log-wrap {{ margin-top:26px; display:grid; gap:14px; }}
    .log-section {{ border:1px solid var(--line); border-radius:16px; padding:22px 24px 18px; background:linear-gradient(180deg, rgba(10,26,46,.82), rgba(6,17,32,.78)); }}
    .section-head {{ display:flex; align-items:center; gap:10px; margin-bottom:10px; }}
    .dot {{ width:8px; height:8px; border-radius:50%; background:var(--accent); box-shadow:0 0 12px var(--accent); }}
    h2 {{ font-size:17px; margin:0; color:#eaf7ff; letter-spacing:.03em; }}
    .count {{ margin-left:auto; font-size:12px; color:var(--muted); border:1px solid var(--line); border-radius:999px; padding:2px 9px; }}
    .log-list {{ margin:0; padding:0; list-style:none; }}
    .log-list li {{ position:relative; padding:7px 0 7px 18px; color:var(--sub); font-size:14px; border-top:1px dashed rgba(111,134,163,.16); }}
    .log-list li:first-child {{ border-top:0; }}
    .log-list li::before {{ content:""; position:absolute; left:0; top:16px; width:5px; height:5px; border-radius:1px; background:rgba(34,200,240,.75); transform:rotate(45deg); }}
    code {{ font-family:"SFMono-Regular",Consolas,"Liberation Mono",monospace; font-size:.9em; color:#9fe8ff; background:rgba(34,200,240,.08); border:1px solid rgba(34,200,240,.16); border-radius:5px; padding:1px 5px; }}
    strong {{ color:#e8f3ff; }}
    .footer-card {{ margin-top:26px; border:1px solid var(--line); border-radius:16px; padding:22px 24px; background:linear-gradient(135deg, rgba(11,29,52,.85), rgba(6,17,32,.8)); display:flex; justify-content:space-between; gap:18px; align-items:center; flex-wrap:wrap; }}
    .footer-card p {{ margin:0; color:var(--sub); font-size:13px; }}
    .foot-links {{ display:flex; gap:14px; flex-wrap:wrap; font-size:14px; }}
    footer.page-foot {{ margin-top:22px; color:var(--muted); font-size:12px; display:flex; justify-content:space-between; border-top:1px solid rgba(72,180,230,.12); padding-top:16px; flex-wrap:wrap; gap:8px; }}
    @media (max-width:760px) {{
      .hero {{ padding:24px 20px 22px; }}
      .highlights {{ grid-template-columns:repeat(2,1fr); }}
      .log-section {{ padding:18px 16px 14px; }}
    }}
    @media (max-width:460px) {{ .highlights {{ grid-template-columns:1fr; }} }}
  </style>
</head>
<body>
  <div class="wrap">
    <nav class="nav">
      <div class="brand"><a href="index.html" style="display:inline-flex;align-items:center;gap:10px;color:#fff"><img class="brand-icon" src="assets/favicon.svg" alt="" style="border:0;border-radius:7px;box-shadow:none;display:block">GPS测速</a></div>
      <div class="nav-links">
        <a href="index.html">项目主页</a>
        <a href="index.html#features">功能</a>
        <a href="index.html#downloads">下载</a>
        <a href="https://github.com/hsdcy/GPSSpeed">GitHub 仓库</a>
        <a href="https://github.com/hsdcy/GPSSpeed/releases/latest">下载最新版本</a>
        <a href="https://github.com/hsdcy/GPSSpeed/blob/main/CHANGELOG.md">CHANGELOG.md</a>
        <span class="lang-switch"><a href="changelog.html" class="active">中文</a><a href="changelog.en.html">EN</a></span>
      </div>
    </nav>

    <header class="hero">
      <div class="eyebrow">CHANGELOG · 更新日志</div>
      <h1>GPS测速 {html.escape(version)} 更新日志</h1>
      <div class="meta">
        <span class="pill ver">版本 {html.escape(version)}</span>
        <span class="pill">发布日期 {html.escape(date)}</span>
        <span class="pill">Android 6.0–17 · WinCE 6.0</span>
        <span class="pill">离线运行 · 不收集数据</span>
      </div>
      <p>面向 Android 手机、安卓车机与 WinCE 6.0 车机的离线 GPS 数字测速仪表盘。本页面随版本同步更新，记录主界面视觉、定位数据、行车统计与发布说明的全部改动。</p>
      <div class="hero-actions">
        <a class="btn primary" href="https://github.com/hsdcy/GPSSpeed/releases/latest">下载 {html.escape(version)} 最新版本</a>
        <a class="btn" href="https://github.com/hsdcy/GPSSpeed">查看 GitHub 仓库</a>
      </div>
    </header>

    <section class="highlights" aria-label="版本亮点">
{hl_html}
    </section>

    <main class="log-wrap">
{sections_html}
    </main>

    <section class="footer-card">
      <p>本页由仓库 <code>CHANGELOG.md</code> 同步生成；每次版本改动同时更新更新日志页面与 GitHub Release。</p>
      <div class="foot-links">
        <a href="index.html">项目主页</a>
        <a href="https://github.com/hsdcy/GPSSpeed/releases/latest">Release 发布页</a>
        <a href="https://github.com/hsdcy/GPSSpeed">GitHub 仓库</a>
        <a href="https://github.com/hsdcy/GPSSpeed/blob/main/CHANGELOG.md">Markdown 原文</a>
        <a href="https://github.com/hsdcy/GPSSpeed/issues/new/choose">问题反馈</a>
        <a href="https://github.com/hsdcy/GPSSpeed/discussions">讨论区</a>
        <a href="changelog.en.html">English</a>
      </div>
    </section>

    <footer class="page-foot">
      <span>GPS测速 · 更新日志</span>
      <span>版本 {html.escape(version)} · {html.escape(date)}</span>
    </footer>
  </div>
</body>
</html>
'''
out = ROOT / 'docs' / 'changelog.html'
out.write_text(page, encoding='utf-8')
print('wrote', out, 'sections=', len(sections), 'version=', version)
if (ROOT / 'tools' / 'gen_changelog_page_en.py').exists():
    subprocess.run([sys.executable, str(ROOT / 'tools' / 'gen_changelog_page_en.py')], check=True)
