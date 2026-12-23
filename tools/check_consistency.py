#!/usr/bin/env python3
"""Cross-check version, download metadata, theme names and stale wording across the repo.

Run locally or in CI: python3 tools/check_consistency.py
Exit code 0 = all checks passed; 1 = at least one mismatch.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
errors = []
warnings = []


def read(rel):
    return (ROOT / rel).read_text(encoding='utf-8')


def need(cond, msg):
    if not cond:
        errors.append(msg)


def warn(cond, msg):
    if not cond:
        warnings.append(msg)


rel = json.loads(read('release.json'))
ver = rel['version']
code = rel['version_code']
tag = rel.get('release_tag', 'v' + ver)
assets = rel['assets']

# 1) build.gradle
gradle = read('android/app/build.gradle')
need(re.search(r'versionCode\s+%d\b' % code, gradle), 'build.gradle versionCode != %d' % code)
need(re.search(r'versionName\s+"%s"' % re.escape(ver), gradle), 'build.gradle versionName != %s' % ver)
need('v' + ver in gradle or 'versionName "%s"' % ver in gradle, 'build.gradle version bump check')

# 2) WinCE sources
entry_c = read('wince/设置入口_main.c')
need('APP_VERSION L"v%s"' % ver in entry_c, 'WinCE APP_VERSION != v%s' % ver)
need('char verA[32] = "v%s"' % ver in entry_c, 'WinCE verA != v%s' % ver)

# 3) preview script
rp = read('android/tools/render_preview.py')
need('v%s · 无联网上传' % ver in rp, 'render_preview About version != v%s' % ver)
need('%s · Build %d' % (ver, code) in rp, 'render_preview Build != %s/%d' % (ver, code))

# 4) docs index
for fn, lang in (('docs/index.html', 'zh'), ('docs/index.en.html', 'en')):
    s = read(fn)
    need('data-version>%s v%s<' % ('版本' if lang == 'zh' else 'Version', ver) in s, fn + ' hero version mismatch')
    need(s.count('v' + ver) >= 10, fn + ' should reference v%s across download links/copy' % ver)
    need('v2.2.2' not in s and '2.2.2' not in s, fn + ' still contains 2.2.2')
    for kind, meta in assets.items():
        f = meta['file']
        size_txt = ('约 ' if lang == 'zh' else '~') + ('%.1f' % (meta['size'] / 1048576)) + ' MiB'
        need('data-file="%s">%s<' % (kind, f) in s, '%s data-file/%s mismatch' % (fn, kind))
        need('data-size="%s">%s<' % (kind, size_txt) in s, '%s data-size/%s expected %s' % (fn, kind, size_txt))
        need('/releases/download/%s/%s' % (tag, f) in s, '%s download href/%s mismatch' % (fn, kind))
    need('releases/download/v2.2.2' not in s, fn + ' still links old release')

# 5) README / docs
readme = read('README.md')
need('**版本**：v%s' % ver in readme, 'README version mismatch')
need(('（%s）' % tag) in readme or ('(%s)' % tag) in readme, 'README release tag mismatch')
for meta in assets.values():
    need(meta['file'] in readme, 'README missing asset ' + meta['file'])
need('约 2 秒' not in readme and '约 10 秒' not in readme, 'README still has old 2s/10s flush wording')
readme_en = read('README_EN.md')
need('**Version**: v%s' % ver in readme_en, 'README_EN version mismatch')
need(('(%s)' % tag) in readme_en, 'README_EN release tag mismatch')
for meta in assets.values():
    need(meta['file'] in readme_en, 'README_EN missing asset ' + meta['file'])

ar = read('android/README_安卓版说明.md')
am = assets['android']
need(am['file'] in ar, 'android README asset name mismatch')
need('`%s`（versionName %s / versionCode %d）' % (ver, ver, code) in ar, 'android README version mismatch')
need(am['sha256'] in ar, 'android README sha256 mismatch')
need('{:,} 字节（约 {:.1f} MiB）'.format(am['size'], am['size'] / 1048576) in ar, 'android README size mismatch')
need('versionCode %d / versionName %s' % (code, ver) in ar, 'android README badging line mismatch')

wm = read('wince/使用说明.md')
need('v%s 标识' % ver in wm, 'wince manual version mismatch')
need('GPS测速_WinCE车机_v%s' % ver in wm, 'wince manual folder name mismatch')
need('每 10 秒自动保存' not in wm and '在轨卫星' not in wm, 'wince manual stale lines')
need('stats.dat / stats.bak / stats.tmp' not in wm, 'wince manual still lists stats.tmp')
for stale in ('v2.1', 'versionCode 21', 'versionName 2.1'):
    need(stale not in ar, 'android README stale token ' + stale)

# 6) issue template / changelog
issue = read('.github/ISSUE_TEMPLATE/bug_report.yml')
need('v%s · Build %d' % (ver, code) in issue, 'bug_report placeholder version mismatch')
need(read('CHANGELOG.md').lstrip().split('\n## ', 1)[1].startswith('v%s ' % ver), 'CHANGELOG.md top version mismatch')
need(read('CHANGELOG.en.md').lstrip().split('\n## ', 1)[1].startswith('v%s ' % ver), 'CHANGELOG.en.md top version mismatch')
need('GPS测速 v%s 更新日志' % ver in read('docs/changelog.html'), 'docs/changelog.html version mismatch')
need('GPSSpeed v%s' % ver in read('docs/changelog.en.html'), 'docs/changelog.en.html version mismatch')

# 7) themes
themes = rel.get('themes', {})
need(len(themes) == 10 and len(set(themes.values())) == 10, 'release.json themes should map 10 unique names')
lang = read('android/app/src/main/java/io/github/hsdcy/gpsspeed/Lang.java')
for zh, en in themes.items():
    need('{"%s", "%s"}' % (zh, en) in lang, 'Lang.java theme mismatch: %s -> %s' % (zh, en))

# 8) site wording and old API dependency
site_js = read('docs/assets/site.js')
need('api.github.com' not in site_js, 'site.js should not depend on unauthenticated GitHub API')
need("v%s" % ver in site_js, 'site.js fallback version mismatch')
for fn in ('docs/index.html', 'docs/index.en.html'):
    s = read(fn)
    need('实时读取' not in s and 'read live from' not in s, fn + ' stale live-API wording')

# 9) local asset files (optional outside the release workspace)
for kind, meta in assets.items():
    p = ROOT.parent / meta['file']
    if p.exists():
        import hashlib
        data = p.read_bytes()
        need(len(data) == meta['size'], 'asset size mismatch: ' + meta['file'])
        need(hashlib.sha256(data).hexdigest() == meta['sha256'], 'asset sha256 mismatch: ' + meta['file'])
    else:
        warnings.append('asset not present locally (skipped hash check): ' + meta['file'])

# 10) stats.json release tag (may lag until the next stats refresh)
sp = ROOT / 'docs' / 'data' / 'stats.json'
if sp.exists():
    try:
        st = json.loads(sp.read_text(encoding='utf-8'))
        warn(st.get('latest_release') == tag, 'docs/data/stats.json latest_release is %s (refresh after GitHub release)' % st.get('latest_release'))
        la = st.get('latest_assets') or []
        warn(len(la) == 3, 'docs/data/stats.json latest_assets not yet refreshed (run tools/update_site_stats.py after release)')
    except Exception as exc:
        errors.append('stats.json invalid: %s' % exc)

# 11) 主界面几何 / 主题色一致性（防漂移）：
#     - Python 两套 800×480 legacy 画布表（gen_responsive_skins.MODES / render_preview.LEGACY）
#     - Java MainView.setupLayout() 兜底分支
#     - WinCE wince/ui.c 的罗盘 / 数码管常量与主题色表
try:
    sys.path.insert(0, str(ROOT / 'android' / 'tools'))
    import gen_responsive_skins as grs  # noqa: E402
    import render_preview as rp  # noqa: E402

    Lpy = grs.MODES['legacy']
    Lrp = rp.LEGACY
    alias = {'timeHh': 'timeHhCx', 'timeMm': 'timeMmCx'}
    need(len(Lpy) == len(Lrp), 'legacy layout dict size differs: gen_responsive_skins vs render_preview')
    for k, v in Lpy.items():
        k2 = alias.get(k, k)
        need(k2 in Lrp, 'render_preview LEGACY missing key %s' % k2)
        if k2 in Lrp:
            need(Lrp[k2] == v, 'legacy layout drift %s: gen_responsive_skins=%r render_preview=%r' % (k, v, Lrp[k2]))

    mv = read('android/app/src/main/java/io/github/hsdcy/gpsspeed/MainView.java')
    mm = re.search(r'\} else \{\s*\n(\s*topBarCy = .*?)\n\s*\}\s*\n\s*if \(!Design\.isPortraitMode', mv, re.S)
    need(mm is not None, 'MainView legacy layout block not found')
    if mm:
        blk = mm.group(1)
        pairs = [('topBarCy', 'topBarCy'), ('leftMargin', 'leftMargin'), ('rightMargin', 'rightMargin'),
                 ('satLabCy', 'satLabCy'), ('satStatusCy', 'satStatusCy'), ('satStatusBase', 'satStatusBase'),
                 ('satLineY', 'satLineY'), ('satLineX0', 'satLineX0'), ('satLineX1', 'satLineX1'),
                 ('earthX', 'earthX'), ('earthY', 'earthY'), ('earthSize', 'earthSize'),
                 ('altLabCy', 'altLabCy'), ('altLineY', 'altLineY'), ('altValCy', 'altValCy'),
                 ('speedCardX1', 'speedCardX1'), ('speedCardX2', 'speedCardX2'), ('speedCenterX', 'speedCenterX'),
                 ('speedTitleY', 'speedTitleY'), ('speedUnitY', 'speedUnitY'),
                 ('digX0', 'digX0'), ('digY', 'digY'), ('digW', 'digW'), ('digH', 'digH'),
                 ('digT', 'digT'), ('digPitch', 'digPitch'),
                 ('statLabelX', 'statLabelX'), ('statUnitX', 'statUnitX'), ('statCx', 'statCx'),
                 ('timeColonCy', 'timeColonCy'), ('clockCx', 'clockCx'), ('clockCy', 'clockCy'),
                 ('clockLineX1', 'clockLineX1'), ('clockLineY', 'clockLineY'),
                 ('compCx', 'compCx'), ('compCy', 'compCy'), ('compR', 'compR'),
                 ('skinLineY', 'skinLineY'), ('skinNameCy', 'skinNameCy'),
                 ('coordCx', 'coordCx'), ('coordCy', 'coordCy'), ('btnCy', 'btnCy'),
                 ('btnW', 'btnW'), ('btnH', 'btnH'), ('gearCx', 'gearCx'), ('powerCx', 'powerCx')]
        for jf, lk in pairs:
            need(re.search(r'\b%s = %d\b' % (jf, Lpy[lk]), blk) is not None,
                 'MainView legacy %s != %d (drift vs gen_responsive_skins)' % (jf, Lpy[lk]))
        need(re.search(r'statRows\[0\] = %d; statRows\[1\] = %d; statRows\[2\] = %d; statRows\[3\] = %d;'
                       % tuple(Lpy['statRows']), blk) is not None, 'MainView legacy statRows mismatch')

    uic = read('wince/ui.c')
    for macro, lk in [('COMPASS_CX', 'compCx'), ('COMPASS_CY', 'compCy'), ('COMPASS_R', 'compR'),
                      ('DIG_X0', 'digX0'), ('DIG_Y', 'digY'), ('DIG_W', 'digW'), ('DIG_H', 'digH'),
                      ('DIG_T', 'digT'), ('DIG_PITCH', 'digPitch')]:
        need(re.search(r'#define %s %d\b' % (macro, Lpy[lk]), uic) is not None,
             'wince ui.c %s != %d (drift vs legacy layout)' % (macro, Lpy[lk]))

    # 主题色表：Java MainView / 皮肤生成 / 预览渲染 / WinCE ui.c 四处一致
    macc = re.search(r'SKIN_ACCENT = \{([^}]*)\}', mv)
    need(macc is not None, 'MainView SKIN_ACCENT not found')
    if macc:
        jacc = [int(x.strip().replace('0xFF', ''), 16) for x in macc.group(1).split(',') if x.strip()]
        need(jacc == [(r << 16) | (g << 8) | b for r, g, b in rp.SKIN_ACCENT], 'MainView SKIN_ACCENT != render_preview')
    mlab = re.search(r'SKIN_LABEL_COL = \{([^}]*)\}', mv)
    need(mlab is not None, 'MainView SKIN_LABEL_COL not found')
    if mlab:
        jlab = [int(x.strip().replace('0xFF', ''), 16) for x in mlab.group(1).split(',') if x.strip()]
        need(jlab == [(r << 16) | (g << 8) | b for r, g, b in rp.SKIN_LABEL], 'MainView SKIN_LABEL_COL != render_preview')
    need(grs.SKIN_ACCENT == ['%02X%02X%02X' % c for c in rp.SKIN_ACCENT], 'gen_responsive_skins SKIN_ACCENT != render_preview')
    need(grs.SKIN_LABEL == ['%02X%02X%02X' % c for c in rp.SKIN_LABEL], 'gen_responsive_skins SKIN_LABEL != render_preview')

    def wince_rgb(name):
        m = re.search(r'COLORREF %s\[NSKINS\] = \{(.*?)\};' % name, uic, re.S)
        return [tuple(int(v) for v in t) for t in re.findall(r'RGB\((\d+),\s*(\d+),\s*(\d+)\)', m.group(1))] if m else []

    need(wince_rgb('SKIN_ACCENT') == rp.SKIN_ACCENT, 'wince ui.c SKIN_ACCENT != render_preview')
    need(wince_rgb('SKIN_LABEL_COL') == rp.SKIN_LABEL, 'wince ui.c SKIN_LABEL_COL != render_preview')
    need(wince_rgb('SKIN_YEL_COL') == rp.SKIN_YEL, 'wince ui.c SKIN_YEL_COL != render_preview')
except Exception as exc:  # noqa: BLE001
    errors.append('layout/color consistency check crashed: %s' % exc)

if warnings:
    print('WARNINGS:')
    for w in warnings:
        print('  -', w)
if errors:
    print('FAILED (%d):' % len(errors))
    for e in errors:
        print('  -', e)
    sys.exit(1)
print('CONSISTENCY CHECKS PASSED: v%s (Build %d)' % (ver, code))
