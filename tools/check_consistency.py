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
    if '6.5 * k' not in ui or '76.0 * k' not in ui:
        errors.append('WinCE 罗盘航向指针未同步 Android 缺口箭头几何')
    if 'AA_DrawLineAlpha(400, 442, 400, 456, 1, accent, 95)' not in ui:
        errors.append('WinCE 底部经纬度缺少 Android 同款低亮细竖线分隔')
    # 设置首页：8 图标顺序 / 颜色 / 几何，无图标外框容器
    if 'ICON[8] = { IconStats, IconSignal, IconTune, IconFolder, IconChip, IconInfo, IconDesktop, IconPower }' not in wset2:
        errors.append('WinCE 设置首页图标顺序未对齐 Android（GNSS=信号柱 / 文件夹 / 芯片 / 关于）')
    if 'ICOL[8] = { C_GREEN, C_ACCENT, C_ACCENT, C_YEL, C_ACCENT, C_ACCENT, C_ACCENT, C_SUB }' not in wset2:
        errors.append('WinCE 设置首页图标配色未对齐 Android（GNSS 与高级设置应为 C_ACCENT）')
    if 'RoundBox(dc, cx - 26, cy - 14, cx + 26, cy + 18, 5, c, c, 1)' not in wset2:
        errors.append('WinCE IconFolder 未对齐 Android 实心圆角文件夹几何')
    if 'int x = cx - 22 + k * 12;' not in wset2:
        errors.append('WinCE IconSignal 未对齐 Android 四格信号柱几何')
    if 'RoundBox(dc, icx - boxR' in wset2:
        errors.append('WinCE 设置首页仍保留图标外框容器（Android 无外框）')
    # Android Java 与离线预览同几何
    if 'drawRoundRect(new RectF(cx - 26, cy - 14, cx + 26, cy + 18), 5, 5, fill)' not in ev2:
        errors.append('Android EntryView.iconFolder 几何被改动（需同步 WinCE 与预览）')
    if 'cv.round_box(cx - 26, cy - 14, cx + 26, cy + 18, 5, c, c, 1)' not in prv2:
        errors.append('离线预览 draw_icon 文件夹图标未与 Android Java 同步')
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
    # 更新日志精简：每版 ≤ 3 条，中文单条 ≤ 120 字，英文单条 ≤ 220 字符
    for fn, lim in (('CHANGELOG.md', 120), ('CHANGELOG.en.md', 220)):
        text = (ROOT / fn).read_text(encoding='utf-8')
        for sec in re.split(r'\n(?=## v)', text)[1:]:
            head = sec.split('\n', 1)[0].strip()
            bullets = [ln[2:].strip() for ln in sec.splitlines() if ln.startswith('- ')]
            if not bullets or len(bullets) > 3:
                errors.append('%s %s 条目数 %d（应保留 2–3 条主要改变）' % (fn, head, len(bullets)))
            for b in bullets:
                if len(b) > lim:
                    errors.append('%s %s 单条过长（%d > %d 字），请精简' % (fn, head, len(b), lim))
except Exception as exc:  # noqa: BLE001
    errors.append('visual style unity check crashed: %s' % exc)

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
