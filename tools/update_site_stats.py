#!/usr/bin/env python3
"""Fetch GitHub repo traffic + release download counts + page counter and write site stats.

Run by .github/workflows/update-stats.yml (GH_TOKEN is provided by Actions) or locally:
  GH_TOKEN=$(gh auth token) python3 tools/update_site_stats.py
"""
import json
import os
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / 'docs' / 'data'
STATS_PATH = DATA / 'stats.json'
REPO = 'hsdcy/GPSSpeed'
ABACUS = 'https://abacus.jasoncameron.dev'
ABACUS_NS = 'hsdcy-gpsspeed'
ABACUS_KEY = 'site-visits'
COUNTRY_CODES = [
    ('cn', '中国', 'China'), ('hk', '中国香港', 'Hong Kong'), ('tw', '中国台湾', 'Taiwan'),
    ('mo', '中国澳门', 'Macao'), ('us', '美国', 'United States'), ('jp', '日本', 'Japan'),
    ('kr', '韩国', 'South Korea'), ('sg', '新加坡', 'Singapore'), ('my', '马来西亚', 'Malaysia'),
    ('th', '泰国', 'Thailand'), ('vn', '越南', 'Vietnam'), ('id', '印度尼西亚', 'Indonesia'),
    ('ph', '菲律宾', 'Philippines'), ('in', '印度', 'India'), ('au', '澳大利亚', 'Australia'),
    ('ca', '加拿大', 'Canada'), ('gb', '英国', 'United Kingdom'), ('de', '德国', 'Germany'),
    ('fr', '法国', 'France'), ('ru', '俄罗斯', 'Russia'), ('other', '其他', 'Other'),
]
TOKEN = os.environ.get('GH_TOKEN') or os.environ.get('GITHUB_TOKEN') or ''


def request_json(url, headers=None, timeout=20):
    req = urllib.request.Request(url, headers=headers or {'User-Agent': 'gpsspeed-site-stats'})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode('utf-8'))


def gh_api(path):
    if not TOKEN:
        raise RuntimeError('GH_TOKEN is missing')
    return request_json(
        'https://api.github.com' + path,
        {
            'Authorization': 'Bearer ' + TOKEN,
            'Accept': 'application/vnd.github+json',
            'User-Agent': 'gpsspeed-site-stats',
        },
    )


def try_json(url):
    try:
        return request_json(url, timeout=10)
    except Exception as exc:  # noqa: BLE001 - network fallback is best-effort
        print('optional fetch failed:', url, exc)
        return None


def main():
    DATA.mkdir(parents=True, exist_ok=True)
    old = {}
    if STATS_PATH.exists():
        try:
            old = json.loads(STATS_PATH.read_text(encoding='utf-8'))
        except Exception:  # noqa: BLE001
            old = {}

    stats = dict(old)
    traffic_ok = False
    try:
        views = gh_api(f'/repos/{REPO}/traffic/views')
        clones = gh_api(f'/repos/{REPO}/traffic/clones')
        stats['repo_views_14d'] = int(views.get('count', 0))
        stats['repo_unique_visitors_14d'] = int(views.get('uniques', 0))
        stats['repo_clones_14d'] = int(clones.get('count', 0))
        stats['repo_unique_cloners_14d'] = int(clones.get('uniques', 0))
        stats['views_daily'] = [
            {'date': str(x.get('timestamp', ''))[:10], 'count': int(x.get('count', 0)), 'uniques': int(x.get('uniques', 0))}
            for x in views.get('views', [])
        ]
        traffic_ok = True
    except Exception as exc:  # noqa: BLE001
        print('GitHub traffic API failed (keeping previous values):', exc)
        stats.setdefault('repo_views_14d', 0)
        stats.setdefault('repo_unique_visitors_14d', 0)
        stats.setdefault('repo_clones_14d', 0)
        stats.setdefault('repo_unique_cloners_14d', 0)
        stats.setdefault('views_daily', [])

    releases = gh_api(f'/repos/{REPO}/releases?per_page=100')
    downloads = {'total': 0, 'android_apk': 0, 'wince_zip': 0, 'source_zip': 0}
    latest_tag = old.get('latest_release', '')
    latest_downloads = {'total': 0, 'android_apk': 0, 'wince_zip': 0, 'source_zip': 0}
    latest_assets = []
    kind_map = {'android_apk': 'android', 'wince_zip': 'wince', 'source_zip': 'source'}
    latest_seen = False
    for rel in releases:
        if rel.get('draft'):
            continue
        is_latest = (not latest_seen) and (not rel.get('prerelease'))
        if is_latest:
            latest_seen = True
            latest_tag = rel.get('tag_name') or latest_tag
        for a in rel.get('assets') or []:
            n = str(a.get('name', '')).lower()
            c = int(a.get('download_count', 0))
            downloads['total'] += c
            kind = None
            if n.endswith('-source.zip') or n.endswith('.source.zip'):
                kind = 'source_zip'
            elif n.endswith('.apk') and 'android' in n:
                kind = 'android_apk'
            elif n.endswith('.zip') and 'wince' in n:
                kind = 'wince_zip'
            if kind:
                downloads[kind] += c
            if is_latest:
                latest_downloads['total'] += c
                if kind:
                    latest_downloads[kind] += c
                    latest_assets.append({
                        'kind': kind_map[kind],
                        'name': a.get('name', ''),
                        'size': int(a.get('size', 0) or 0),
                        'downloads': c,
                        'url': a.get('browser_download_url', ''),
                    })
    stats['downloads'] = downloads
    stats['latest_downloads'] = latest_downloads
    stats['latest_assets'] = latest_assets
    stats['latest_release'] = latest_tag

    counter = try_json(f'{ABACUS}/get/{ABACUS_NS}/{ABACUS_KEY}')
    if isinstance(counter, dict) and isinstance(counter.get('value'), (int, float)):
        stats['page_views'] = int(counter['value'])
    else:
        stats.setdefault('page_views', 0)

    country_visits = []
    for code, zh, en in COUNTRY_CODES:
        item = try_json(f'{ABACUS}/get/{ABACUS_NS}/country-{code}')
        if isinstance(item, dict) and isinstance(item.get('value'), (int, float)) and int(item['value']) > 0:
            country_visits.append({'code': code, 'name_zh': zh, 'name_en': en, 'count': int(item['value'])})
    country_visits.sort(key=lambda x: (-x['count'], x['code']))
    stats['country_visits'] = country_visits

    now = datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace('+00:00', 'Z')
    stats['updated_at'] = now
    stats['traffic_available'] = traffic_ok

    ordered = {
        'updated_at': stats['updated_at'],
        'latest_release': stats.get('latest_release', ''),
        'downloads': stats['downloads'],
        'latest_downloads': stats.get('latest_downloads', stats['downloads']),
        'latest_assets': stats.get('latest_assets', []),
        'page_views': stats.get('page_views', 0),
        'country_visits': stats.get('country_visits', []),
        'repo_views_14d': stats.get('repo_views_14d', 0),
        'repo_unique_visitors_14d': stats.get('repo_unique_visitors_14d', 0),
        'repo_clones_14d': stats.get('repo_clones_14d', 0),
        'repo_unique_cloners_14d': stats.get('repo_unique_cloners_14d', 0),
        'views_daily': stats.get('views_daily', []),
        'traffic_available': traffic_ok,
    }
    STATS_PATH.write_text(json.dumps(ordered, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    (DATA / 'badge-downloads.json').write_text(json.dumps({
        'schemaVersion': 1, 'label': '下载次数', 'message': f"{downloads['total']:,}", 'color': '0ea5e9'
    }, ensure_ascii=False) + '\n', encoding='utf-8')
    (DATA / 'badge-visitors.json').write_text(json.dumps({
        'schemaVersion': 1, 'label': '主页访问', 'message': f"{ordered['page_views']:,}", 'color': '22c55e'
    }, ensure_ascii=False) + '\n', encoding='utf-8')
    print(json.dumps(ordered, ensure_ascii=False, indent=2))


if __name__ == '__main__':
    main()
