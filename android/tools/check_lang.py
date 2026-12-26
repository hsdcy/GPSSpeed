# -*- coding: utf-8 -*-
"""F9：英文翻译覆盖 + 关键英文文案宽度回归断言。
1) 对 EntryView/GpsService/MainActivity 中所有用户可见中文文本模拟 Lang.tr()，英文模式下不得残留中文；
2) 用 font.dat 实测新增英文文案宽度，避免固定按钮/弹窗/开关文字溢出。
"""
import os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_preview as rp

SRC = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'java', 'io', 'github', 'hsdcy', 'gpsspeed'))
lang = open(os.path.join(SRC, 'Lang.java'), encoding='utf-8').read()

def arr_pairs(block):
    out = []
    for m in re.finditer(r'\{"((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)"\}', block):
        a = m.group(1).replace('\\"', '"').replace('\\\\', '\\')
        b = m.group(2).replace('\\"', '"').replace('\\\\', '\\')
        out.append((a, b))
    return out

def block_after(marker):
    i = lang.index(marker)
    j = lang.index('};', i)
    return lang[i:j]

phrases = arr_pairs(block_after('String[][] PHRASES = {'))
exact = {}
for m in re.finditer(r'String\[\]\[\]\s+ex\d*\s*=\s*\{', lang):
    exact.update(dict(arr_pairs(lang[m.start():lang.index('};', m.start())])))

def tr(s):
    if s in exact:
        return exact[s]
    out = s
    for k, v in phrases:
        out = out.replace(k, v)
    out = out.replace('年', '-').replace('月', '-')
    out = re.sub(r'卡(\d+)：', r'SIM \1: ', out)
    out = re.sub(r'Card(\d+)：', r'SIM \1: ', out)
    out = out.replace('Airplane: 开', 'Airplane: on').replace('Airplane: 关', 'Airplane: off')
    return out

def java_strings(path):
    s = open(path, encoding='utf-8').read()
    out, i, n = [], 0, len(s)
    while i < n:
        c = s[i]
        if c == '/' and i + 1 < n and s[i+1] == '/':
            j = s.find('\n', i); i = n if j < 0 else j + 1; continue
        if c == '/' and i + 1 < n and s[i+1] == '*':
            j = s.find('*/', i + 2); i = n if j < 0 else j + 2; continue
        if c == '"':
            j = i + 1; buf = []
            while j < n:
                if s[j] == '\\' and j + 1 < n:
                    buf.append(s[j]); buf.append(s[j+1]); j += 2; continue
                if s[j] == '"': break
                buf.append(s[j]); j += 1
            raw = ''.join(buf)
            lit = raw.replace('\\n', '\n').replace('\\"', '"').replace('\\\\', '\\')
            out.append(lit)
            i = j + 1; continue
        i += 1
    return out

# 仅中文分支/语言选项本身允许保留中文（英文分支使用独立英文模板）
ALLOW_CJK = (
    '【GPS测速 Bug 反馈】', '平台：', '版本：', '设备与屏幕：', '界面语言：中文',
    '复现步骤：', '期望结果：', '附加信息：', '语言：中文', '中文',
    'GPS 丢失 %d 次', '第 ', '最强 ', ' 次 · 点按切换',
    '自动夜间：', '自动夜间亮度：', '开启（19:00–07:00）',
)
errors = []
checked = 0
for fn in ('EntryView.java', 'GpsService.java', 'MainActivity.java'):
    for lit in java_strings(os.path.join(SRC, fn)):
        if not re.search(r'[\u4e00-\u9fff]', lit):
            continue
        if any(a in lit for a in ALLOW_CJK):
            # 动态拼接的“第 N 次 / 最强 N 颗”走 GpsState.t()，非 Lang.tr 路径
            continue
        checked += 1
        out = tr(lit)
        if re.search(r'[\u4e00-\u9fff]', out):
            errors.append(f'{fn}: {lit!r} -> {out!r}')
if errors:
    raise AssertionError('英文模式仍残留中文:\n' + '\n'.join(errors))

# ---- 英文关键文案宽度断言（按实际 font.dat 度量） ----
af = rp.AAFont(os.path.join(rp.ASSETS, 'font.dat'))
def tw(fid, s): return af.width8(fid, s) / 256.0
def ok(cond, msg):
    if not cond: raise AssertionError(msg)

# 弹窗标题 + 自动夜间按钮（450 宽竖屏下弹窗宽 410，左右各 24/12 边距）
ok(24 + tw(0, 'Display & Theme') + 8 < 410 - 154, 'Display modal header overflow')
ok(tw(4, 'Auto night: Off') < 154 - 12 - 8, 'auto night toggle label overflow')
ok(tw(4, 'Shown speed = GPS × (1 + scale) + offset') < 410 - 48, 'calibration formula overflow')
for s in ('Speed Calibration', 'Tap to adjust', 'Scale', 'Fixed offset', 'Reset to 0', 'Done',
          'Auto night: Off', 'Auto night: On', 'Capsule glass preview', 'Minimal Matte', 'Neon Glow', 'Standard Glass'):
    ok(tw(4 if len(s) > 12 else 0, s) < 330, 'english label too wide: ' + s)
for s in ('Auto-archive after 10 min parked', 'Clear all stats on reboot'):
    ok(tw(4, s) < 320, 'stats toggle label too wide: ' + s)
for s in ('Alarm: Off·Vibe', 'Alarm: Preview', 'Beep', 'Voice', 'Preview'):
    ok(tw(4, s) < 170, 'advanced pill label too wide: ' + s)
ok(tw(4, 'Highlight = main band · live') < 300, 'satellite legend too wide')
ok(tw(4, 'Storage root is empty or restricted — open App Folder to view app files') < 600, 'file empty hint too wide')
print('LANG & EN WIDTH CHECKS PASSED:', checked, 'strings')
