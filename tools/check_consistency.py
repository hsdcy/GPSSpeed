#!/usr/bin/env python3
"""Cross-check version, download metadata, theme names and stale wording across the repo.

Run locally or in CI: python3 tools/check_consistency.py
Exit code 0 = all checks passed; 1 = at least one mismatch.
"""
import json
import re
import struct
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
need(len(themes) == 8 and len(set(themes.values())) == 8 and '极光青' not in themes and '玫瑰粉' not in themes, 'release.json themes should map 8 active unique names')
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

# 12) 字库覆盖：Java/WinCE 中出现的每个中文字符必须在 AAFN 字库里，否则界面会缺字空白
def aafn_charset(path):
    data = path.read_bytes()
    ver_, nf = struct.unpack_from('<HH', data, 4)
    p = 8
    out = set()
    for _ in range(nf):
        px, asc, desc, ng = struct.unpack_from('<HhhH', data, p)
        p += 8
        for _ in range(ng):
            cp = struct.unpack_from('<H', data, p)[0]
            out.add(cp)
            adv, left, top = struct.unpack_from('<iii', data, p + 2)
            w, h = data[p + 14], data[p + 15]
            p += 16 + w * h
    return out


try:
    import struct  # noqa: F401  (顶部导入失败时兜底)

    def cjk_of(text):
        return {ord(c) for c in text if ord(c) > 126}

    def literals(text, prefix='', _unused=None):
        """扫描字符串字面量（跳过 // 与 /* */ 注释），返回其中出现的 CJK 码点"""
        out = set()
        i, n = 0, len(text)
        while i < n:
            c = text[i]
            if c == '/' and i + 1 < n and text[i + 1] == '/':
                j = text.find('\n', i)
                i = n if j < 0 else j + 1
                continue
            if c == '/' and i + 1 < n and text[i + 1] == '*':
                j = text.find('*/', i + 2)
                i = n if j < 0 else j + 2
                continue
            if c == '"' or c == "'":
                q = c
                j = i + 1
                buf = []
                while j < n:
                    if text[j] == '\\' and j + 1 < n:
                        buf.append(text[j:j + 2])
                        j += 2
                        continue
                    if text[j] == q:
                        break
                    buf.append(text[j])
                    j += 1
                if q == '"':
                    out |= cjk_of(''.join(buf))
                i = j + 1
                continue
            i += 1
        return out

    main_cs = aafn_charset(ROOT / 'android/app/src/main/assets/font.dat')
    entry_cs = aafn_charset(ROOT / 'android/app/src/main/assets/entry_font.dat')

    main_view = read('android/app/src/main/java/io/github/hsdcy/gpsspeed/MainView.java')
    entry_view = read('android/app/src/main/java/io/github/hsdcy/gpsspeed/EntryView.java')

    miss_main = literals(main_view, '"') - main_cs
    need(not miss_main, 'font.dat 缺字（MainView 使用）：%s —— 请重跑 android/tools/gen_fonts.py'
         % ''.join(chr(c) for c in sorted(miss_main)))
    # 只校验 Android AAFont 文案：WinCE 用 GDI 系统字体渲染，不受 AAFN 字库约束
    miss_entry = literals(entry_view) - entry_cs
    need(not miss_entry, 'entry_font.dat 缺字（设置页使用）：%s —— 请重跑 android/tools/gen_fonts.py'
         % ''.join(chr(c) for c in sorted(miss_entry)))
except Exception as exc:  # noqa: BLE001
    errors.append('font coverage check crashed: %s' % exc)

# 13) 按钮形状统一：主界面顶栏设置/退出与换肤胶囊、设置页全部按钮（Android drawGlassCapsule / WinCE DrawGlassPill）
#     必须统一为「胶囊形态玻璃效果」：圆角 = 高度的一半 + 玻璃底框（外圈柔光/半透明填充/双描边/顶部高光）；
#     任一端退回切角或普通圆角都会让校验失败
try:
    mv = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/MainView.java').read_text(encoding='utf-8')
    ev = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/EntryView.java').read_text(encoding='utf-8')
    wui = (ROOT / 'wince/ui.c').read_text(encoding='utf-8')
    wset = (ROOT / 'wince/设置入口_main.c').read_text(encoding='utf-8')
    prv = (ROOT / 'android/tools/render_preview.py').read_text(encoding='utf-8')
    if 'drawGlassFrame(l, t, r, b, rad, accent);' not in mv:
        errors.append('MainView.drawSkinButton 未走共用底框 drawGlassFrame（按钮形状不再统一）')
    if mv.count('drawGlassFrame(') < 3:
        errors.append('MainView.drawTopBadge 未复用 drawGlassFrame（顶栏入口与皮肤按钮形状不一致）')
    if 'drawGlassFrame(l, t, r, b, h * 0.5f, accent);' not in mv:
        errors.append('MainView.drawTopBadge 未使用胶囊圆角（圆角 = 高度的一半）')
    if 'rad = (b - t) / 2f;' not in mv:
        errors.append('MainView.drawSkinButton 未使用胶囊圆角（圆角 = 高度的一半）')
    if 'drawChamferBadge' in ev or 'drawChamferBadge' in wset:
        errors.append('设置页仍保留切角徽章 drawChamferBadge（应统一为胶囊玻璃）')
    if 'private void drawGlassCapsule(' not in ev or 'float rad = (b - t) / 2f;' not in ev:
        errors.append('EntryView 缺少统一胶囊玻璃底框 drawGlassCapsule / 未使用 圆角=高度一半')
    if ev.count('drawGlassCapsule(') < 5:
        errors.append('EntryView drawBtn/drawChip/drawGlassIcon/开关 未全部走 drawGlassCapsule')
    if 'static void DrawGlassPill(' not in wset or 'static void DrawIconPill(' not in wset:
        errors.append('WinCE 设置程序缺少胶囊玻璃底框 DrawGlassPill / 顶栏图标按钮 DrawIconPill')
    if wset.count('DrawGlassPill(') < 6:
        errors.append('WinCE 设置程序 DrawBtn/图标按钮/芯片 未全部走 DrawGlassPill')
    badge = wui[wui.index('static void DrawTopBadge'):]
    badge = badge[:badge.index('static BOOL LoadSkin')]
    if 'AA_StrokeRoundRect' not in badge or 'h * 0.5' not in badge:
        errors.append('WinCE DrawTopBadge 未使用胶囊圆角（圆角 = 高度的一半）')
    if 'AA_StrokeRoundRect(scx, scy, 72, 15, 15,' not in wui:
        errors.append('WinCE 换肤胶囊未使用胶囊圆角（15）')
    pbadge = prv[prv.index('def draw_top_badge'):]
    pbadge = pbadge[:pbadge.index('def draw_sat_icon')]
    if 'aa_round_rect' not in pbadge or 'rad = bh / 2.0' not in pbadge:
        errors.append('Python 预览 draw_top_badge 未使用胶囊圆角（预览与实机不一致）')
    if 'def glass_pill(' not in prv or 'def glass_circle' not in prv:
        errors.append('Python 预览缺少胶囊玻璃底框 glass_pill / glass_circle')
except Exception as exc:  # noqa: BLE001
    errors.append('button shape unity check crashed: %s' % exc)

# 14) 双端视觉规范：主界面图标 / 设置首页图标 / 预览脚本三处同几何，配色一致；更新日志保持精简
try:
    ui = (ROOT / 'wince/ui.c').read_text(encoding='utf-8')
    wset2 = (ROOT / 'wince/设置入口_main.c').read_text(encoding='utf-8')
    ev2 = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/EntryView.java').read_text(encoding='utf-8')
    prv2 = (ROOT / 'android/tools/render_preview.py').read_text(encoding='utf-8')
    style_doc = (ROOT / 'docs/UI_STYLE.md').read_text(encoding='utf-8')
    # 主界面：卫星图标（双太阳翼）/ 齿轮（中空+梯形齿）/ 罗盘指针 / 经纬度分隔线
    if 'sgn * 9.9' not in ui or 'DrawRowSatIcon' not in ui:
        errors.append('WinCE DrawRowSatIcon 未同步 Android 卫星主体 + 双太阳翼图标')
    if 'RR[4] = { 4.8, 7.8, 7.8, 4.8 }' not in ui:
        errors.append('WinCE DrawGearIcon 未同步 Android 中空齿轮 + 梯形齿')
    if '6.5 * k' not in ui or '62.0 * k' not in ui or '82.0 : 70.0' not in ui:
        errors.append('WinCE 罗盘航向指针/八方位半径未同步 Android 缺口箭头几何')
    if 'AA_DrawLineAlpha(400, 445, 400, 454, 1, accent, 95)' not in ui or 'HFONT cf = s_fSkin' not in ui or 'BlendColor(s_cTopBar' not in ui:
        errors.append('WinCE 底部经纬度缺少轻量常规字重 + 86% 顶栏色分隔线规范')
    # 设置首页：8 图标顺序 / 颜色 / 几何，无图标外框容器
    if 'ICON[8] = { IconStats, IconSignal, IconTune, IconFolder, IconChip, IconInfo, IconDesktop, IconPower }' not in wset2:
        errors.append('WinCE 设置首页图标顺序未对齐 Android（GNSS=信号柱 / 文件夹 / 芯片 / 关于）')
    if 'ICOL[8] = { C_GREEN, C_ACCENT, C_ACCENT, C_YEL, C_ACCENT, C_ACCENT, C_ACCENT, C_SUB }' not in wset2:
        errors.append('WinCE 设置首页图标配色未对齐 Android（GNSS 与高级设置应为 C_ACCENT）')
    if 'RoundRect(dc, cx - 25, cy - 11, cx + 25, cy + 18, 10, 10)' not in wset2 or 'DrawChevronRight' not in wset2:
        errors.append('WinCE IconFolder 未对齐 Android 2px 线框文件夹 / 描边箭头规范')
    if 'int x = cx - 22 + k * 12;' not in wset2:
        errors.append('WinCE IconSignal 未对齐 Android 四格信号柱几何')
    if 'RoundBox(dc, icx - boxR' in wset2:
        errors.append('WinCE 设置首页仍保留图标外框容器（Android 无外框）')
    # Android Java 与离线预览同几何
    if 'drawRoundRect(new RectF(cx - 25, cy - 11, cx + 25, cy + 18), 5, 5, p)' not in ev2 or 'drawChevronRight(rr - 20, icy, C_FRAME)' not in ev2:
        errors.append('Android EntryView.iconFolder / 描边箭头未按线框文件夹规范实现')
    if 'cv.aa_round_rect(cx - 25, cy - 11, cx + 25, cy + 18, 5' not in prv2 or 'draw_chevron_right(cv, r - 20, icy, C_FRAME)' not in prv2:
        errors.append('离线预览 draw_icon 文件夹图标 / 描边箭头未与 Android Java 同步')
    if 'x = cx - 22 + k * 12' not in prv2:
        errors.append('离线预览 draw_icon GNSS 信号柱未与 Android Java 同步')
    if '时间 → 皮肤 → 卫星信号 → 海拔高度 → 经纬度' not in style_doc:
        errors.append('docs/UI_STYLE.md 缺少主界面模块优先级规范')
    # 预览图一致性：统一示例日期（竖屏不得另写死日期）、Magic9 截图尺寸与 README 标注一致
    if "DEMO_DATE = '2026年12月24日 星期四'" not in prv2 or "DEMO_LUNAR = '农历冬月十六 冬至 · 摩羯座'" not in prv2:
        errors.append('离线预览示例日期未统一为 2026-12-24 星期四 / 农历冬月十六 冬至')
    if "cv.draw_centered('font.dat', 0, DEMO_DATE" not in prv2 or "cv.draw_centered('font.dat', 4, DEMO_LUNAR" not in prv2:
        errors.append('竖屏主界面预览仍写死日期（应使用 DEMO_DATE / DEMO_LUNAR）')
    if 'def render_main_magic9(' not in prv2:
        errors.append('缺少 render_main_magic9（Magic9 实机分辨率 1236×2664 / 2664×1236 渲染）')
    try:
        from PIL import Image as _Img
        for _fn, _sz in (('docs/screenshots/android-main-honor-magic9-portrait.png', (1236, 2664)),
                         ('docs/screenshots/android-main-honor-magic9-landscape.png', (2664, 1236))):
            _im = _Img.open(ROOT / _fn)
            if _im.size != _sz:
                errors.append('%s 尺寸 %s 与 README 标注 %s 不一致' % (_fn, _im.size, _sz))
    except Exception as _e:  # noqa: BLE001
        errors.append('preview image size check failed: %s' % _e)
    # 更新日志：按模块分组，允许更详细；最新版本 ≥ 8 条且 ≥ 3 个小节，历史版本 2–12 条，中英文同步长度上限
    for fn, lim in (('CHANGELOG.md', 260), ('CHANGELOG.en.md', 520)):
        text = (ROOT / fn).read_text(encoding='utf-8')
        versions = re.split(r'\n(?=## v)', text)[1:]
        for vi, sec in enumerate(versions):
            head = sec.split('\n', 1)[0].strip()
            bullets = [ln[2:].strip() for ln in sec.splitlines() if ln.startswith('- ')]
            subs = [ln for ln in sec.splitlines() if ln.startswith('### ')]
            if not bullets or len(bullets) > 12:
                errors.append('%s %s 条目数 %d（应保持 2–12 条）' % (fn, head, len(bullets)))
            if vi == 0 and (len(bullets) < 8 or len(subs) < 3):
                errors.append('%s %s 最新版本应为分模块详细日志（≥ 3 个小节、≥ 8 条）' % (fn, head))
            for b in bullets:
                if len(b) > lim:
                    errors.append('%s %s 单条过长（%d > %d 字）' % (fn, head, len(b), lim))
except Exception as exc:  # noqa: BLE001
    errors.append('visual style unity check crashed: %s' % exc)

# 15) 定位响应与时间逻辑：WinCE / Android 双端同步修复，防止回退
try:
    gw = (ROOT / 'wince/gps.c').read_text(encoding='utf-8')
    uw = (ROOT / 'wince/ui.c').read_text(encoding='utf-8')
    sw = (ROOT / 'wince/设置入口_main.c').read_text(encoding='utf-8')
    gs = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/GpsState.java').read_text(encoding='utf-8')
    gsvc = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/GpsService.java').read_text(encoding='utf-8')
    if 'THREAD_PRIORITY_HIGHEST' not in gw or 'dt >= 0.45' not in gw:
        errors.append('WinCE gps.c 缺少响应优化（最高线程优先级 / 1Hz 直通滤波）')
    if 'nmea_epoch_with_known_date' not in gw or 'ReadTotalTimeoutConstant = 25' not in gw:
        errors.append('WinCE gps.c 缺少 GGA 时间兜底或低延迟串口超时')
    if 'for (i = 1; i < nr; i++)' not in uw:
        errors.append('WinCE ui.c 脏区合并重绘被移除')
    if 'DTR_CONTROL_ENABLE' not in sw or 'window = (bytes == 0) ? 1200 : 2600' not in sw:
        errors.append('WinCE 端口检测未启用 DTR/RTS 或采样窗口被改回')
    if 'clearFixTransient' not in gs or 'dt >= 0.45' not in gs or 'Math.floor(e)' not in gs:
        errors.append('Android GpsState 未同步瞬态保留 EMA / 1Hz 直通滤波 / 整秒对齐')
    if 'if (ht && ue > 0)' not in gs or 'GGA 时间兜底' not in gs:
        errors.append('Android GpsState 时间显示仍依赖 fix 或缺少 GGA 时间兜底')
    if 'STATS_WRITER' not in gs or 'HandlerThread' not in gsvc or 'gpsspeed-gnss' not in gsvc:
        errors.append('Android 未将 NMEA 回调/统计写入移出主线程')
except Exception as exc:  # noqa: BLE001
    errors.append('gps responsiveness sync check crashed: %s' % exc)

# 16) 双端超速报警音频：蜂鸣脉冲 / 语音播报两档 + 关闭，共用告警通道与同一套素材
try:
    import wave as _wave
    _assets = [
        ROOT / 'android/app/src/main/res/raw/alarm_beep.wav',
        ROOT / 'android/app/src/main/res/raw/alarm_voice.wav',
        ROOT / 'android/app/src/main/res/raw/alarm_voice_en.wav',
        ROOT / 'wince/alarm_beep.wav',
        ROOT / 'wince/alarm_voice.wav',
    ]
    for _p in _assets:
        if not _p.exists():
            errors.append('缺少报警音频素材: %s' % _p.relative_to(ROOT))
            continue
        _w = _wave.open(str(_p), 'rb')
        _ok = (_w.getframerate() == 16000 and _w.getnchannels() == 1 and _w.getsampwidth() == 2 and _w.getnframes() > 1000)
        _w.close()
        if not _ok:
            errors.append('报警音频格式不符（需 16kHz/单声道/16bit）: %s' % _p.relative_to(ROOT))
    _gpsspeed_h = (ROOT / 'wince/gpsspeed.h').read_text(encoding='utf-8')
    _wince_main = (ROOT / 'wince/main.c').read_text(encoding='utf-8')
    _wince_ui = (ROOT / 'wince/ui.c').read_text(encoding='utf-8')
    _wince_entry = (ROOT / 'wince/设置入口_main.c').read_text(encoding='utf-8')
    _android_main = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/MainView.java').read_text(encoding='utf-8')
    _android_entry = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/EntryView.java').read_text(encoding='utf-8')
    if 'alarm_sound' not in _gpsspeed_h or 'GetIniInt(buf, "alarm_sound"' not in _wince_main:
        errors.append('WinCE 缺少 alarm_sound 配置读取')
    if 'PlaySoundW' not in _wince_ui or 'alarm_beep.wav' not in _wince_ui or 'alarm_voice.wav' not in _wince_ui:
        errors.append('WinCE ui.c 未接入双档报警音（alarm_beep.wav / alarm_voice.wav）')
    if 'alarm_sound' not in _wince_entry or '报警音：' not in _wince_entry:
        errors.append('WinCE 高级设置缺少报警音切换入口')
    if 'alarmSound' not in (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/GpsState.java').read_text(encoding='utf-8'):
        errors.append('Android GpsState 缺少 alarmSound 配置')
    if 'USAGE_ALARM' not in _android_main or 'R.raw.alarm_beep' not in _android_main or 'R.raw.alarm_voice' not in _android_main:
        errors.append('Android MainView 未接入闹钟通道双档报警音')
    if '报警音：' not in _android_entry or 'advAlarmPill' not in _android_entry:
        errors.append('Android 高级设置缺少报警音切换入口')
except Exception as exc:  # noqa: BLE001
    errors.append('alarm audio sync check crashed: %s' % exc)

# 17) 双参数速度校准（比例千分比 + 固定偏移）：双端公式、设置入口与预览同步
try:
    _gs = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/GpsState.java').read_text(encoding='utf-8')
    _ev = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/EntryView.java').read_text(encoding='utf-8')
    _prv = (ROOT / 'android/tools/render_preview.py').read_text(encoding='utf-8')
    _psp = (ROOT / 'android/tools/render_settings_portrait.py').read_text(encoding='utf-8')
    _gph = (ROOT / 'wince/gpsspeed.h').read_text(encoding='utf-8')
    _gm = (ROOT / 'wince/main.c').read_text(encoding='utf-8')
    _gg = (ROOT / 'wince/gps.c').read_text(encoding='utf-8')
    _wc = (ROOT / 'wince/设置入口_main.c').read_text(encoding='utf-8')
    if 'speedScalePermille' not in _gs or 'speed_scale_permille' not in _gs or 'setSpeedScalePermille' not in _gs:
        errors.append('Android GpsState 缺少比例校准字段/配置/设置器')
    if _gs.count('speedScalePermille / 1000.0') != 2 or '+ (double) speedCompensation' not in _gs:
        errors.append('Android GpsState 速度校准公式未同时覆盖常规与 VTG 直通两处')
    if 'composeCalibModal' not in _ev or '比例补偿' not in _ev or '固定偏移' not in _ev:
        errors.append('Android EntryView 缺少双参数速度校准弹窗')
    if 'calib' not in _prv or 'calib' not in _psp or '速度校准' not in _prv:
        errors.append('Android 离线预览未同步速度校准弹窗')
    if 'speed_scale_permille' not in _gph or 'speed_scale_permille' not in _gm:
        errors.append('WinCE 缺少 speed_scale_permille 配置字段/读取')
    if _gg.count('speed_scale_permille / 1000.0') != 2:
        errors.append('WinCE gps.c 速度校准公式未同时覆盖常规与 VTG 直通两处')
    if 'ComposeCalibModal' not in _wc or 's_advScale' not in _wc or 'speed_scale_permille' not in _wc or '比例补偿' not in _wc:
        errors.append('WinCE CarEntry 缺少双参数速度校准弹窗/持久化')
except Exception as exc:  # noqa: BLE001
    errors.append('speed calibration sync check crashed: %s' % exc)

# 18) 高级设置内置建议（校准弹窗固定建议）+ 双端报警音试听；不再有首次进入功能提醒弹窗
try:
    _gstate2 = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/GpsState.java').read_text(encoding='utf-8')
    _entry2 = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/EntryView.java').read_text(encoding='utf-8')
    _preview2 = (ROOT / 'android/tools/render_preview.py').read_text(encoding='utf-8')
    _portrait2 = (ROOT / 'android/tools/render_settings_portrait.py').read_text(encoding='utf-8')
    _car2 = (ROOT / 'wince/设置入口_main.c').read_text(encoding='utf-8')
    _readme2 = (ROOT / 'android/README_安卓版说明.md').read_text(encoding='utf-8')
    _manual2 = (ROOT / 'wince/使用说明.md').read_text(encoding='utf-8')
    for tag, txt in (('Android GpsState', _gstate2), ('Android EntryView', _entry2),
                     ('Android preview', _preview2 + _portrait2), ('Android README', _readme2),
                     ('WinCE CarEntry', _car2), ('WinCE 使用说明', _manual2)):
        for bad in ('adv_tips_seen', 'advTipsSeen', 'advTipsOpen', 'adv_tips_seen',
                    'ComposeAdvTipsModal', 'draw_adv_tips_modal', '新功能提示', '仅显示一次'):
            if bad in txt:
                errors.append('%s 仍残留首次功能提醒弹窗字样: %s' % (tag, bad))
    if _entry2.count('建议先保持默认 100.0% / 0；有稳定偏差再微调') != 1:
        errors.append('Android 速度校准弹窗缺少固定建议文字')
    if _car2.count('建议先保持默认 100.0% / 0；有稳定偏差再微调') != 1:
        errors.append('WinCE 速度校准弹窗缺少固定建议文字')
    for _req in ('advAuditionPill', 'playAlarmAudition', 'R.raw.alarm_beep',
                 'R.raw.alarm_voice', 'R.raw.alarm_voice_en', 'USAGE_ALARM', '"试听"'):
        if _req not in _entry2:
            errors.append('Android EntryView 缺少报警音试听实现: %s' % _req)
    if "au_l" not in _preview2 or "'试听'" not in _preview2 or "'试听'" not in _portrait2:
        errors.append('Android 离线预览未同步报警音试听胶囊')
    for _req in ('PlayAdvAudition', 'PlaySoundW', 'alarm_beep.wav', 'alarm_voice.wav', 'L"试听"', '526, 10, 612, 46'):
        if _req not in _car2:
            errors.append('WinCE CarEntry 缺少报警音试听实现: %s' % _req)
    if '试听' not in _readme2 or '试听' not in _manual2:
        errors.append('双端说明文档未写入报警音试听说明')
except Exception as exc:  # noqa: BLE001
    errors.append('adv audition sync check crashed: %s' % exc)

# 19) 三档主题效果（标准玻璃 / 霓虹辉光 / 极简哑光）：双端配置、胶囊绘制、弹窗与文档同步
try:
    _gs3 = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/GpsState.java').read_text(encoding='utf-8')
    _mv3 = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/MainView.java').read_text(encoding='utf-8')
    _ev3 = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/EntryView.java').read_text(encoding='utf-8')
    _pr3 = (ROOT / 'android/tools/render_preview.py').read_text(encoding='utf-8')
    _ps3 = (ROOT / 'android/tools/render_settings_portrait.py').read_text(encoding='utf-8')
    _cfg3 = (ROOT / 'android/tools/check_layout.py').read_text(encoding='utf-8')
    _h3 = (ROOT / 'wince/gpsspeed.h').read_text(encoding='utf-8')
    _m3 = (ROOT / 'wince/main.c').read_text(encoding='utf-8')
    _u3 = (ROOT / 'wince/ui.c').read_text(encoding='utf-8')
    _c3 = (ROOT / 'wince/设置入口_main.c').read_text(encoding='utf-8')
    _rd3 = (ROOT / 'android/README_安卓版说明.md').read_text(encoding='utf-8')
    _wn3 = (ROOT / 'wince/使用说明.md').read_text(encoding='utf-8')
    for _need in ('themeEffect', '"theme_effect"', 'setThemeEffect'):
        if _need not in _gs3:
            errors.append('Android GpsState 缺少主题效果字段/持久化: %s' % _need)
    if 'isLightSkin' not in _mv3 or 'GpsState.themeEffect' not in _mv3 or _mv3.count('eff == 1') < 1 or 'sig = sig * 31 + GpsState.themeEffect' not in _mv3:
        errors.append('Android MainView 未接入三档主题效果或未纳入状态指纹')
    for _need in ('composeDispModal', 'handleDispTap', 'dispOpen', 'themeEffectLabel', '标准玻璃', '霓虹辉光', '极简哑光', '胶囊玻璃预览', '显示与主题'):
        if _need not in _ev3:
            errors.append('Android EntryView 缺少显示与主题弹窗/三档效果实现: %s' % _need)
    if _ev3.count('eff == 1') < 1 or 'eff == 2' not in _ev3 or 'clampAlpha' not in _ev3:
        errors.append('Android EntryView 胶囊玻璃未接入三档绘制分支')
    for _need in ('MAIN_EFFECT', 'SETTING_EFFECT', 'draw_main_glass_effect', 'draw_disp_modal', 'theme_effect_label'):
        if _need not in _pr3:
            errors.append('Android 主界面/设置离线预览未同步主题效果: %s' % _need)
    if 'def page_adv' not in _ps3 or 'theme=0' not in _ps3 or 'disp=False' not in _ps3:
        errors.append('Android 竖屏预览未同步主题效果/显示主题弹窗')
    if 'display/theme modal' not in _cfg3 or 'adv theme summary' not in _cfg3:
        errors.append('Android 响应式布局断言未覆盖显示与主题弹窗')
    if 'theme_effect' not in _h3 or 'theme_effect' not in _m3 or 'DrawMainGlassEffect' not in _u3:
        errors.append('WinCE 主程序未接入 theme_effect 配置/三档胶囊绘制')
    for _need in ('theme_effect', 'ComposeThemeModal', 's_themeEffect', 'ThemeEffectLoad', '标准玻璃', '霓虹辉光', '极简哑光', '胶囊玻璃预览'):
        if _need not in _c3:
            errors.append('WinCE 设置入口缺少主题效果弹窗/持久化: %s' % _need)
    if 'theme_effect' not in _rd3 or 'theme_effect' not in _wn3 or '霓虹辉光' not in _wn3:
        errors.append('双端说明文档未写入 theme_effect / 三档主题效果说明')
except Exception as exc:  # noqa: BLE001
    errors.append('theme effect sync check crashed: %s' % exc)

# 20) 主题/界面深度审计整改：8 套皮肤、安全区、地球适色、罗盘/经纬度、线框文件夹与开机图精修
try:
    _gr = (ROOT / 'android/tools/gen_responsive_skins.py').read_text(encoding='utf-8')
    _rp = (ROOT / 'android/tools/render_preview.py').read_text(encoding='utf-8')
    _mv = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/MainView.java').read_text(encoding='utf-8')
    _ev = (ROOT / 'android/app/src/main/java/io/github/hsdcy/gpsspeed/EntryView.java').read_text(encoding='utf-8')
    _ui = (ROOT / 'wince/ui.c').read_text(encoding='utf-8')
    _ce = (ROOT / 'wince/设置入口_main.c').read_text(encoding='utf-8')
    _wg = (ROOT / 'wince/gen_wince_skins.py').read_text(encoding='utf-8')
    _rb = (ROOT / 'wince/refine_boot_images.py').read_text(encoding='utf-8')
    _style = (ROOT / 'docs/UI_STYLE.md').read_text(encoding='utf-8')
    _rd = (ROOT / 'README.md').read_text(encoding='utf-8')
    _site = (ROOT / 'docs/index.html').read_text(encoding='utf-8')
    for _need in ('SKIN_ACTIVE = [0, 2, 3, 4, 5, 6, 8, 9]', 'def attenuate_safe_zones', 'attenuate_safe_zones(ov, L, S)', 'topBar2Cy=58'):
        if _need not in _gr:
            errors.append('皮肤生成器缺少审计整改项: %s' % _need)
    for _need in ('ACTIVE_SKINS = [0, 2, 3, 4, 5, 6, 8, 9]', 'ACTIVE_SKINS_1 = [1, 3, 4, 5, 6, 7, 9, 10]',
                  'EARTH_TINT =', 'EARTH_CENTER_LAT = 25.0', 'EARTH_GLOBE_RATIO = 414.0 / 1024.0', 'def earth_apply', 'def earth_for_skin', 'def draw_main_earth(cv, sk, L, fix=True', '82.0 if i % 2 == 0 else 70.0', 'cfid = 3', 'def draw_compass(cv, L, course, fix, sk', 'deg_str = \'---°\'', 'R + 3.0 * k'):
        if _need not in _rp:
            errors.append('离线预览缺少审计整改项: %s' % _need)
    for _need in ('ACTIVE_SKINS = {1, 3, 4, 5, 6, 7, 9, 10}', 'normalizeSkinId', 'ensureEarthTint',
                  'earthProject', 'EARTH_GLOBE_RATIO', 'earthTintedBmp != null ? earthTintedBmp : earthBmp', 'SystemClock.uptimeMillis() / 700L', '0x26000000', 'withAlpha(accent, fix ? 92 : 48)', 'topBar2Cy = 58', '? 82.0 : 70.0', 'cy - 62 * k', 'int coordFont = F_SKIN',
                  'withAlpha(SKIN_TOPBAR_COL[sk], 220)', 'updateCompassFilter', '14.25', 'compassDirIdx', 'degStr = "---°"', 'cy - 63.4f * k', 'withAlpha(cAccent, fix ? 14 : 6)', 'blendColor(cAccent, 0xFF000000, 0.38f)'):
        if _need not in _mv:
            errors.append('Android MainView 缺少审计整改项: %s' % _need)
    for _need in ('iconFolder', 'cx - 25, cy - 11, cx + 25, cy + 18', 'drawChevronRight'):
        if _need not in _ev:
            errors.append('Android EntryView 缺少线框文件夹/描边箭头: %s' % _need)
    for _need in ('SKIN_ACTIVE[NSKIN_ACTIVE] = { 1, 3, 4, 5, 6, 7, 9, 10 }', 'App_NormalizeSkin', 'SkinNext',
                  '(((i & 1) == 0) ? 82.0 : 70.0)', '62.0 * k', 'HFONT cf = s_fSkin', 'BlendColor(s_cTopBar',
                  '668 * 256', 'DrawCentered(dc, s_fTop, DIR16[s_compDir', 'EarthProjectPoint', 'DrawEarthStateLayer(&g, accent)', '#define EARTH_R 88', 'UpdateCompassFilter', '14.25', 's_compDir', '0x00B0', '63.4 * k', 'BlendColor(s_cEn, s_cStar, 97)', 's_skin >= 9'):
        if _need not in _ui:
            errors.append('WinCE ui.c 缺少审计整改项: %s' % _need)
    for _need in ('RoundRect(dc, cx - 25, cy - 11, cx + 25, cy + 18, 10, 10)', 'DrawChevronRight',
                  '8 套主题皮肤 · 8 张配套开机画面'):
        if _need not in _ce:
            errors.append('WinCE 设置入口缺少线框文件夹/描边箭头/8 套文案: %s' % _need)
    if 'G.SKIN_ACTIVE' not in _wg or 'RP.earth_for_skin' not in _wg or 'RP.EARTH_GLOBE_RATIO' not in _wg or 'if sk in RP.EARTH_TINT' in _wg:
        errors.append('WinCE 皮肤生成器未同步 8 套启用与统一地球质感/全皮肤边缘光')
    if 'ACTIVE = [1, 3, 4, 5, 6, 7, 9, 10]' not in _rb or 'TITLE_TOP = 322' not in _rb or 'SUB_TOP = 384' not in _rb or 'VER_TOP = 431' not in _rb or 'smooth_fill' not in _rb:
        errors.append('开机图精修脚本缺少 8 套/新版三级版式/浅色平滑填充设置')
    if '内容安全区' not in _style or '| 文件管理 | 2.4px 黄色线框文件夹' not in _style or '82k' not in _style:
        errors.append('docs/UI_STYLE.md 未同步审计整改视觉规范')
    for _tag, _txt in (('README.md', _rd), ('docs/index.html', _site)):
        if '10 套主题' in _txt or '170 张' in _txt:
            errors.append('%s 仍残留旧 10 套主题 / 170 张背景文案' % _tag)
    if '8 套主题与 136 张响应式背景' not in _rd or '8 套主题 · 双端统一' not in _site:
        errors.append('README / 站点未同步 8 套主题与 136 张预览说明')
    # 资源实际数量：8 套 × 17 组响应式底图，已移除旧 2/8
    _skins = sorted((ROOT / 'android/app/src/main/assets').glob('skin_*_*.webp'))
    if len(_skins) != 136:
        errors.append('Android 响应式皮肤资源应为 136 张（8 套 × 17 组），实际 %d' % len(_skins))
    for _tag in ('phone_3200', 'car', 'p209', 'legacy'):
        for _bad in (2, 8):
            if (ROOT / ('android/app/src/main/assets/skin_%s_%d.webp' % (_tag, _bad))).exists():
                errors.append('已精简的皮肤资源仍残留: skin_%s_%d.webp' % (_tag, _bad))
except Exception as exc:  # noqa: BLE001
    errors.append('audit theme polish sync check crashed: %s' % exc)

# 22) v2.3.3 一致性问题防回归：中英文页面/文档/预览/关于页/隐私权限/更新日志结构
try:
    _ev = read('android/app/src/main/java/io/github/hsdcy/gpsspeed/EntryView.java')
    _lang = read('android/app/src/main/java/io/github/hsdcy/gpsspeed/Lang.java')
    _rp = read('android/tools/render_preview.py')
    _rsp = read('android/tools/render_settings_portrait.py')
    _ce = read('wince/设置入口_main.c')
    _rd = read('README.md')
    _rde = read('README_EN.md')
    _zh = read('docs/index.html')
    _en = read('docs/index.en.html')
    _ar = read('android/README_安卓版说明.md')
    _wm = read('wince/使用说明.md')
    _ch = read('CHANGELOG.md')
    _che = read('CHANGELOG.en.md')
    _cpage = read('docs/changelog.html')
    _cpagee = read('docs/changelog.en.html')

    stale_tokens = ('10 套主题', '170 张', '10 themes', '170 responsive', '170 backgrounds', '10 skins',
                    '（16 组响应式 + 8 张 legacy', '清零累计（默认关）', '超速 · 单位 · 语言 · 导出',
                    'GPSSPEED_KS_READ_PASS', '只记录每个版本的主要改变',
                    '11 张设置', '11 Settings', '固定深色界面', 'Fixed dark UI', '源码与截图', 'source and screenshots',
                    '断电/重启清零全部统计', 'stats_export.csv', '4 秒收不到定位数据', '`stats_export.csv`')
    for _tag, _txt in (('README.md', _rd), ('README_EN.md', _rde), ('docs/index.html', _zh), ('docs/index.en.html', _en),
                       ('android/README_安卓版说明.md', _ar), ('wince/使用说明.md', _wm),
                       ('CHANGELOG.md', _ch), ('CHANGELOG.en.md', _che), ('docs/changelog.html', _cpage),
                       ('docs/changelog.en.html', _cpagee), ('render_preview.py', _rp), ('render_settings_portrait.py', _rsp)):
        for _tok in stale_tokens:
            if _tok in _txt:
                errors.append('%s 仍残留过期文案: %s' % (_tag, _tok))

    # 8 套主题 / 136 背景 / 新特性在双语页面和 README 中同步
    for _tag, _txt, _need in (
        ('README.md', _rd, ('8 套主题', '136 张', '地球定位标记', '罗盘', '平台与规格')),
        ('README_EN.md', _rde, ('8 themes', '136 responsive', 'Earth location marker', 'compass heading angle', 'Platform and specifications')),
        ('docs/index.html', _zh, ('8 套主题 · 136 张背景', '地球定位标记 · 罗盘角度', 'id="platform"', 'class="matrix"', '最近 5 次行程', '重启清零全部统计', 'HDOP', 'READ_PHONE_STATE')),
        ('docs/index.en.html', _en, ('8 themes · 136 backgrounds', 'Earth marker · compass angle', 'id="platform"', 'class="matrix"', 'last 5 trips', 'Clear all stats on reboot', 'HDOP', 'READ_PHONE_STATE')),
        ('android/README_安卓版说明.md', _ar, ('8 套 × 17 组：16 组响应式 + 1 组 legacy 5:3', '136 张主题背景', '不读取 IMEI/IMSI/短信/通讯录')),
        ('wince/使用说明.md', _wm, ('8 套主题', '航向角度', '地球定位标记', '不读取设备身份与通讯信息')),
    ):
        for _n in _need:
            if _n not in _txt:
                errors.append('%s 缺少同步内容: %s' % (_tag, _n))

    # 主页首屏压缩与平台差异表
    if _zh.count('class="hero-scope"') != 1 or _en.count('class="hero-scope"') != 1:
        errors.append('主页缺少 hero-scope 适用范围说明')
    if _zh.count('<table class="matrix">') != 1 or _en.count('<table class="matrix">') != 1:
        errors.append('主页缺少双端平台能力差异表')

    # Android 关于页：横竖屏同一套完整事实（竖屏折行）、隐私含 IMSI 与电话权限用途、统计开关文案、高级设置副标题
    for _n in (
        'aboutVal[3] = "Android 6.0 – 17（minSdk 23 / targetSdk 36）"',
        'aboutVal[4] = "8 套主题 · 手机 16:9–21:9 横竖屏（含 720p/1.5K/2K）· 车机 16:9 / 8:3 / 5:3"',
        'aboutVal[5] = "GPS 测速 · 统计 · 硬件/WiFi/SIM · GNSS与卫星 · 文件管理"',
        'aboutVal[6] = "不联网、不上传；不读 IMEI/IMSI/短信/通讯录；电话权限仅读 SIM 状态/信号"',
        'detRow(i, aboutLab.length, aboutLab[i], aboutVal[i] == null ? "--" : aboutVal[i], col, F_BODY, true)',
        '"停车 10 分钟自动归档"',
        '"重启清零全部统计"',
        '"超速 · 滤波 · 校准 · 显示 · 语言"',
        '"仅授权读取 SIM 状态/信号"',
        'sysWrapLines(sysSmall, text, maxW)',
        'LIMIT_PRESETS = {0, 30, 40, 50, 60, 70, 80, 100, 120}',
        '关闭·仅振动', '自动夜间：', '" · 弱信号"', 'feedback.txt', 'stats.csv',
    ):
        if _n not in _ev:
            errors.append('EntryView 缺少一致性修复: %s' % _n[:60])
    if 'if (por()) {' in _ev:
        _about = _ev[_ev.find('loadAbout'):_ev.find('void composeAbout') if 'void composeAbout' in _ev else len(_ev)]
        # 允许 loadAbout 内其他竖屏逻辑，但关于值不再按方向删减
        if 'aboutVal[6] = "全部本机完成' in _ev:
            errors.append('EntryView 关于页仍存在竖屏删减隐私事实的旧分支')
    for _n in (
        '{"停车 10 分钟自动归档", "Auto-archive after 10 min parked"}',
        '{"重启清零全部统计", "Clear all stats on reboot"}',
        '{"自动夜间：开", "Auto night: On"}',
        '{"自动夜间：关", "Auto night: Off"}',
        '{" · 弱信号", " · weak signal"}',
        '{"关闭·仅振动", "Off·Vibe"}',
        '{"不联网、不上传；不读 IMEI/IMSI/短信/通讯录；电话权限仅读 SIM 状态/信号", "Offline, no upload; no IMEI/IMSI/SMS/contacts; phone permission only reads SIM status/signal"}',
        '{"超速 · 滤波 · 校准 · 显示 · 语言", "Alert · Filter · Calib · Display · Language"}',
        '{"仅授权读取 SIM 状态/信号", "Permission only for SIM status/signal"}',
    ):
        if _n not in _lang:
            errors.append('Lang.java 缺少新文案翻译: %s' % _n[:48])

    # WinCE 关于/设置描述与版本
    for _n in (
        'L"超速 · 滤波 · 校准 · 主题"',
        'L"全部功能本机离线运行，不联网、不上传，不读取设备身份与通讯信息"',
        'APP_VERSION L"v%s"' % ver,
        '8 套主题皮肤 · 8 张配套开机画面',
    ):
        if _n not in _ce:
            errors.append('WinCE 设置入口缺少同步文案/版本: %s' % _n)

    # 预览脚本：关于页 8 套主题 + IMSI + 电话权限、统计开关、高级设置描述、竖屏折行
    for _tag, _txt in (('render_preview.py', _rp), ('render_settings_portrait.py', _rsp)):
        for _n in (
            '8 套主题 · 手机 16:9–21:9 横竖屏（含 720p/1.5K/2K）· 车机 16:9 / 8:3 / 5:3',
            '不联网、不上传；不读 IMEI/IMSI/短信/通讯录；电话权限仅读 SIM 状态/信号',
            '停车 10 分钟自动归档',
            '重启清零全部统计',
            '超速 · 滤波 · 校准 · 显示 · 语言',
            'v%s · Build %d' % (ver, code),
        ):
            if _n not in _txt:
                errors.append('%s 缺少同步预览内容: %s' % (_tag, _n[:48]))
        if '自动夜间' not in _txt and 'draw_disp_modal' not in _txt:
            errors.append('%s 缺少自动夜间弹窗预览' % _tag)
    if 'wrap=True' not in _rsp or 'def wrap_text_lines' not in _rp:
        errors.append('竖屏关于页预览缺少两行折行实现')
    if 'sys_text_auto(cv, values[i], vx, cy, dv - vx - 34, (21, 17)' not in _rp:
        errors.append('横屏关于页预览缺少长文本自动降档字号（对应 detRow 折行逻辑）')

    # 仅保留最近一次更新日志（仓库 CHANGELOG 与页面都不得再出现旧版本发布记录）
    for _fn in ('CHANGELOG.md', 'CHANGELOG.en.md', 'docs/changelog.html', 'docs/changelog.en.html'):
        _ct = read(_fn)
        if len(re.findall(r'^## v', _ct, re.M)) > 1:
            errors.append('%s 仍包含多个版本发布记录（应只保留当前最新版本）' % _fn)
        for _old in ('## v2.3.3', '## v2.3.2', '## v2.3.1', 'Build 34', 'Build 33', 'v2.2.8', 'v2.2.0'):
            if _old in _ct:
                errors.append('%s 残留旧版本发布记录: %s' % (_fn, _old))
    for _fn in ('README.md', 'README_EN.md', 'docs/index.html', 'docs/index.en.html'):
        _pt = read(_fn)
        for _oldv in ('v2.2', 'v2.1', 'v2.0'):
            if _oldv in _pt:
                errors.append('%s 残留旧版本号引用: %s' % (_fn, _oldv))

    # 更新日志页面：更详细结构与亮点同步
    for _tag, _txt in (('docs/changelog.html', _cpage), ('docs/changelog.en.html', _cpagee)):
        if _txt.count('class="log-section"') < 3 or ('功能新增' not in _txt and 'New features' not in _txt):
            errors.append('%s 未包含分模块详细日志' % _tag)
        if ('升级提示' if _tag.endswith('changelog.html') else 'Upgrade notes') not in _txt:
            errors.append('%s 缺少升级提示小节' % _tag)
    if _zh.count('v' + ver) < 10 or _en.count('v' + ver) < 10:
        errors.append('主页版本链接数量不足（应统一为 v%s）' % ver)

    # 英文 README 结构完整（与中文 README 对齐）
    for _n in ('## Features', '## Platform and specifications', '## Download and installation',
               '## WinCE deployment notes', '## Repository layout', '## Building', '## Changelog', '## Feedback', '## Privacy and license'):
        if _n not in _rde:
            errors.append('README_EN.md 缺少章节: %s' % _n)
    # v2.3.3 发布后页面重编 & 关联性防回归
    for _tag, _txt in (('docs/index.html', _zh), ('docs/index.en.html', _en),
                       ('docs/changelog.html', _cpage), ('docs/changelog.en.html', _cpagee)):
        for _bad in ('2.3.2', 'v2.3.2', 'Build 33', 'versionCode 33', '11 张设置', '11 Settings'):
            if _bad in _txt:
                errors.append('%s 残留旧版本/旧计数: %s' % (_tag, _bad))
    _wmeta = '<span data-size="wince">~{:.1f} MiB</span><span>800×480 and up · proportional scaling</span>'.format(assets['wince']['size'] / 1048576)
    if _wmeta not in _en:
        errors.append('docs/index.en.html WinCE 下载卡 meta 文案错误（应为 800×480 and up · proportional scaling）')
    if '不支持（固定标准亮度；提供 8 套深浅主题与 3 档主题效果）' not in _zh or 'Not supported (standard brightness only; all 8 dark/light themes and 3 theme effects available)' not in _en:
        errors.append('平台差异表“夜间柔和 / HUD 镜像”行 WinCE 说明未修正')
    for _tag, _txt in (('README.md', _rd), ('README_EN.md', _rde)):
        for _bad in ('固定深色界面', 'Fixed dark UI', 'WinCE 保留可选手动校准', '11 张设置', '11 Settings',
                     '`stats_clear_on_boot=1`.'):
            if _bad in _txt:
                errors.append('%s 残留过时/冲突表述: %s' % (_tag, _bad))
    if '8 张主题开机画面' not in _zh or '8 themed boot screens' not in _en:
        errors.append('平台差异表缺少开机画面对比行')
    if '源码与截图' in _zh or 'source and screenshots' in _en:
        errors.append('主页 WinCE 下载描述仍包含源码（安装包已不再附带源码）')
    if '├─ 源码' in _wm or '不再附带源码' not in _wm:
        errors.append('wince/使用说明.md 文件清单仍包含源码目录或未说明源码仅见仓库')
    _wz = ROOT.parent / ('GPSSpeed-v%s-wince.zip' % ver)
    if _wz.exists():
        import zipfile
        with zipfile.ZipFile(_wz) as _zf:
            _names = _zf.namelist()
        if any('/源码/' in _n or _n.endswith('/源码') for _n in _names):
            errors.append('WinCE 发布包仍包含 源码/ 目录')
        for _req in ('alarm_beep.wav', 'alarm_voice.wav', 'GPSSpeed.exe', 'CarEntry.exe', '使用说明.md'):
            if not any(_n.endswith('/' + _req) for _n in _names):
                errors.append('WinCE 发布包缺少运行文件: ' + _req)
    _style = read('docs/UI_STYLE.md')
    if '只保留 2–3 条' in _style or '保留 2–3 条主要改变' in _style:
        errors.append('docs/UI_STYLE.md 仍写旧的更新日志 2–3 条规则')
    if ('v%s' % ver) not in _style or '禁止硬边矩形雾带' not in _style or '12 张设置页背景' not in _style:
        errors.append('docs/UI_STYLE.md 未同步 v2.3.3 背景规范/设置背景计数')
    # 双语主页与日志页：本地锚点、图片与资源存在性
    _doc = ROOT / 'docs'
    for _fn in ('index.html', 'index.en.html', 'changelog.html', 'changelog.en.html'):
        _s = (_doc / _fn).read_text(encoding='utf-8')
        _ids = set(re.findall(r'id="([^"]+)"', _s))
        for _h in re.findall(r'href="(#[^"]*)"', _s):
            if len(_h) > 1 and _h[1:] not in _ids:
                errors.append('%s 锚点不存在: %s' % (_fn, _h))
        for _u in re.findall(r'(?:src|href)="([^"#:]+)"', _s):
            if _u.startswith(('http', 'mailto:', 'javascript:', 'data:')): continue
            if not (_doc / _u.split('?')[0]).exists():
                errors.append('%s 本地资源不存在: %s' % (_fn, _u))
except Exception as exc:  # noqa: BLE001
    errors.append('v2.3.4 consistency guard crashed: %s' % exc)

# 23) v2.3.4 功能与修复防回归（P0+P1：最近行程/自动归档/自动夜间/手动串口/HDOP/英文补齐/统计与配置修复）
try:
    _gs4 = read('android/app/src/main/java/io/github/hsdcy/gpsspeed/GpsState.java')
    _svc4 = read('android/app/src/main/java/io/github/hsdcy/gpsspeed/GpsService.java')
    _ev4 = read('android/app/src/main/java/io/github/hsdcy/gpsspeed/EntryView.java')
    _lang4 = read('android/app/src/main/java/io/github/hsdcy/gpsspeed/Lang.java')
    _gsr4 = read('wince/gps.c')
    _hdr4 = read('wince/gpsspeed.h')
    _cm4 = read('wince/main.c')
    _ui4 = read('wince/ui.c')
    _ce4 = read('wince/设置入口_main.c')
    _rp4 = read('android/tools/render_preview.py')
    _rsp4 = read('android/tools/render_settings_portrait.py')
    _rd4 = read('README.md')
    _rde4 = read('README_EN.md')
    _zh4 = read('docs/index.html')
    _en4 = read('docs/index.en.html')
    _ar4 = read('android/README_安卓版说明.md')
    _wm4 = read('wince/使用说明.md')
    for _need in ('history.dat', 'HIST_MAX = 5', 'BOOT_COUNT', 'autoNightDim', 'isAutoNightNow',
                  'effectiveNightDim', 'auto_archive', 'lastSpeedNmeaMono', 'autoArchive'):
        need(_need in _gs4, 'Android GpsState 缺少 v2.3.4 实现: ' + _need)
    for _need in ('hasLocationPermission()', 'START_NOT_STICKY', 'stopSelf()'):
        need(_need in _svc4, 'Android GpsService 缺少前台服务保护: ' + _need)
    for _need in ('停车 10 分钟自动归档', '重启清零全部统计', '自动夜间：', '关闭·仅振动', '弱信号',
                  'stats.csv', 'feedback.txt'):
        need(_need in _ev4, 'Android EntryView 缺少 v2.3.4 文案/逻辑: ' + _need)
    need('Auto-archive after 10 min parked' in _lang4 and 'Clear all stats on reboot' in _lang4
         and 'Auto night: On' in _lang4 and 'weak signal' in _lang4,
         'Lang.java 缺少 v2.3.4 英文翻译')
    for _need in ('HistSave', 'HistPush', 'auto_archive', 'over_speed', 'hdop', 's_parked_tick'):
        need(_need in _gsr4, 'WinCE gps.c 缺少 v2.3.4 实现: ' + _need)
    for _need in ('auto_archive', 'over_speed', 'hdop', 'HistTrip'):
        need(_need in _hdr4 or _need in _gsr4, 'WinCE 数据结构缺少 v2.3.4 字段: ' + _need)
    need('auto_archive' in _cm4, 'WinCE main.c 未读取 auto_archive')
    need('over_speed' in _ui4, 'WinCE ui.c 未按 over_speed 显示超速红字/报警')
    for _need in ('GpsManualOpen', 'ComposeGpsManual', 'auto_archive', 'history.dat',
                  's_statHistIdx', '弱信号', 'LIMITS[9] = {0, 30, 40, 50, 60, 70, 80, 100, 120}'):
        need(_need in _ce4, 'WinCE 设置入口缺少 v2.3.4 实现: ' + _need)
    need('auto=False' in _rp4 and '自动夜间' in _rp4, 'render_preview.py 缺少自动夜间弹窗参数')
    need('停车 10 分钟自动归档' in _rp4 + _rsp4 and '重启清零全部统计' in _rp4 + _rsp4,
         '离线预览缺少统计页两个开关')
    # 文档关联性（审计 A1–A5）
    need('Android 6 张卡片 / WinCE 4 张卡片' in _rd4, 'README 高级设置卡片数未修正（A1）')
    need('Android 6 cards / WinCE 4 cards' in _rde4, 'README_EN 高级设置卡片数未修正（A1）')
    for _tag, _txt in (('README.md', _rd4), ('README_EN.md', _rde4), ('docs/index.html', _zh4),
                       ('docs/index.en.html', _en4), ('android/README_安卓版说明.md', _ar4),
                       ('wince/使用说明.md', _wm4)):
        need('stats_export.csv' not in _txt, _tag + ' 仍残留旧文件名 stats_export.csv（A2）')
        need('stats.csv' in _txt, _tag + ' 未说明统一后的 stats.csv（A2）')
    need('3 秒收不到定位数据' in _wm4 and '4 秒收不到定位数据' not in _wm4, 'WinCE 使用说明定位超时未修正为 3 秒（A3）')
    for _tag, _txt, _words in (
        ('README.md', _rd4, ('最近 5 次行程', '停车 10 分钟自动归档', '自动夜间', '手动', 'HDOP', 'feedback.txt', '不含源码')),
        ('README_EN.md', _rde4, ('last 5 trips', 'Auto-archive after 10 min parked', 'Auto night', 'Manual dialog', 'HDOP', 'feedback.txt', 'source excluded')),
        ('docs/index.html', _zh4, ('最近 5 次行程', '停车 10 分钟自动归档', '自动夜间', '手动', 'HDOP', '不含源码')),
        ('docs/index.en.html', _en4, ('last 5 trips', 'Auto-archive after 10 min parked', 'Auto night', 'Manual dialog', 'HDOP', 'source excluded')),
        ('android/README_安卓版说明.md', _ar4, ('最近 5 次', '自动夜间', 'HDOP', 'feedback.txt', 'stats.csv')),
        ('wince/使用说明.md', _wm4, ('最近行程', 'history.dat', 'auto_archive', '手动串口', '弱信号', '3 秒收不到定位数据')),
    ):
        for _w in _words:
            need(_w in _txt, '%s 缺少 v2.3.4 功能/修正说明: %s' % (_tag, _w))
    # 英文覆盖校验脚本存在且可独立运行
    import subprocess
    _r = subprocess.run([sys.executable, str(ROOT / 'android/tools/check_lang.py')],
                        capture_output=True, text=True, timeout=120)
    need(_r.returncode == 0, 'check_lang.py 未通过: ' + (_r.stdout + _r.stderr).strip()[-300:])
except Exception as exc:  # noqa: BLE001
    errors.append('v2.3.4 feature guard crashed: %s' % exc)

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
