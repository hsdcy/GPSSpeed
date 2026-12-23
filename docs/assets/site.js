(function () {
  const $ = (sel) => document.querySelector(sel);
  const EN = (document.documentElement.lang || '').toLowerCase().indexOf('en') === 0;
  const fmt = (n) => (typeof n === 'number' && isFinite(n)) ? n.toLocaleString(EN ? 'en-US' : 'zh-CN') : '—';
  const setText = (sel, value) => { const el = $(sel); if (el) { el.textContent = value; el.classList.remove('loading'); } };
  const releaseApi = 'https://api.github.com/repos/hsdcy/GPSSpeed/releases/latest';
  const counterBase = 'https://abacus.jasoncameron.dev';
  const counterNs = 'hsdcy-gpsspeed';
  const counterKey = 'site-visits';
  const COUNTRY_CODES = ['cn','hk','tw','mo','us','jp','kr','sg','my','th','vn','id','ph','in','au','ca','gb','de','fr','ru','other'];
  const isPreview = new URLSearchParams(location.search).has('preview');
  let liveDownloadsApplied = false;
  let latestRelease = '';
  let statsTotalDownloads = null;

  function kindOf(name) {
    const n = String(name || '').toLowerCase();
    if (n.endsWith('-source.zip')) return 'source';
    if (n.endsWith('.apk') && n.includes('android')) return 'android';
    if (n.endsWith('.zip') && n.includes('wince')) return 'wince';
    return null;
  }

  function flagOf(code) {
    if (!code || code === 'other') return 'OTH';
    return String(code).toUpperCase().slice(0, 3);
  }

  function applyDownloads(assets) {
    liveDownloadsApplied = true;
    let total = 0;
    const counts = { android: 0, wince: 0, source: 0 };
    assets.forEach((a) => {
      const c = Number(a.download_count || 0);
      total += c;
      const k = kindOf(a.name);
      if (k) {
        counts[k] += c;
        const link = $('[data-download="' + k + '"]');
        if (link && a.browser_download_url) link.href = a.browser_download_url;
        const fileEl = $('[data-file="' + k + '"]');
        if (fileEl) fileEl.textContent = a.name;
        const sizeEl = $('[data-size="' + k + '"]');
        if (sizeEl && a.size) sizeEl.textContent = (EN ? '~' : '约 ') + (a.size / 1048576).toFixed(1) + ' MiB';
      }
    });
    setText('[data-stat="downloads-total"]', fmt(statsTotalDownloads === null ? total : statsTotalDownloads));
    setText('[data-stat="downloads-android"]', fmt(counts.android));
    setText('[data-stat="downloads-wince"]', fmt(counts.wince));
    const dlWord = EN ? 'Downloads' : '下载 ';
    const dlSuffix = EN ? '' : ' 次';
    setText('[data-dl="android"]', EN ? dlWord + ' ' + fmt(counts.android) : dlWord + fmt(counts.android) + dlSuffix);
    setText('[data-dl="wince"]', EN ? dlWord + ' ' + fmt(counts.wince) : dlWord + fmt(counts.wince) + dlSuffix);
    setText('[data-dl="source"]', EN ? dlWord + ' ' + fmt(counts.source) : dlWord + fmt(counts.source) + dlSuffix);
  }

  function renderCountries(list) {
    const wrap = $('#country-list');
    if (!wrap) return;
    wrap.innerHTML = '';
    if (!Array.isArray(list) || !list.length) {
      const s = document.createElement('span'); s.className = 'country-empty';
      s.textContent = EN ? 'Country/region stats will appear after visits' : '访客访问后自动统计国家 / 地区';
      wrap.appendChild(s);
      return;
    }
    list.forEach((c) => {
      const chip = document.createElement('span'); chip.className = 'country-chip';
      const flag = document.createElement('span'); flag.className = 'flag'; flag.textContent = flagOf(c.code);
      const name = document.createElement('span'); name.className = 'cname'; name.textContent = EN ? (c.name_en || c.name_zh || c.code) : (c.name_zh || c.name_en || c.code);
      const cnt = document.createElement('b'); cnt.textContent = fmt(Number(c.count || 0));
      chip.appendChild(flag); chip.appendChild(name); chip.appendChild(cnt); wrap.appendChild(chip);
    });
  }

  function applyFromStats(stats) {
    if (!stats) return;
    if (!liveDownloadsApplied) {
      const d = stats.latest_downloads || stats.downloads || {};
      setText('[data-stat="downloads-android"]', fmt(d.android_apk || 0));
      setText('[data-stat="downloads-wince"]', fmt(d.wince_zip || 0));
      const dlWord = EN ? 'Downloads' : '下载 ';
      const dlSuffix = EN ? '' : ' 次';
      setText('[data-dl="android"]', EN ? dlWord + ' ' + fmt(d.android_apk || 0) : dlWord + fmt(d.android_apk || 0) + dlSuffix);
      setText('[data-dl="wince"]', EN ? dlWord + ' ' + fmt(d.wince_zip || 0) : dlWord + fmt(d.wince_zip || 0) + dlSuffix);
      setText('[data-dl="source"]', EN ? dlWord + ' ' + fmt(d.source_zip || 0) : dlWord + fmt(d.source_zip || 0) + dlSuffix);
    }
    const allDl = stats.downloads || {};
    if (typeof allDl.total === 'number') {
      statsTotalDownloads = allDl.total;
      setText('[data-stat="downloads-total"]', fmt(allDl.total));
    }
    setText('[data-stat="repo-views"]', fmt(stats.repo_views_14d || 0));
    setText('[data-stat="repo-uniques"]', fmt(stats.repo_unique_visitors_14d || 0));
    setText('[data-stat="repo-clones"]', fmt(stats.repo_clones_14d || 0));
    if (stats.latest_release) {
      latestRelease = stats.latest_release;
      const v = $('[data-version]'); if (v) v.textContent = (EN ? 'Version ' : '版本 ') + stats.latest_release;
    }
    if (stats.updated_at) {
      const t = new Date(stats.updated_at);
      const el = $('[data-updated]');
      if (el && !isNaN(t)) el.textContent = (EN ? 'Updated ' : '数据更新于 ') + t.toLocaleString(EN ? 'en-US' : 'zh-CN', { hour12: false });
    }
    renderCountries(stats.country_visits || []);
    renderChart(stats.views_daily || []);
  }

  function renderChart(days) {
    const chart = $('#views-chart'); const labels = $('#views-labels');
    if (!chart || !labels) return;
    chart.innerHTML = ''; labels.innerHTML = '';
    const arr = days.slice(-14);
    if (!arr.length) {
      chart.innerHTML = '<span style="color:#6f86a3;font-size:12px">' + (EN ? 'No trend data yet' : '暂无趋势数据') + '</span>';
      return;
    }
    const max = Math.max(1, ...arr.map((x) => Number(x.count || 0)));
    arr.forEach((x, i) => {
      const wrap = document.createElement('div'); wrap.className = 'bar-wrap';
      const bar = document.createElement('div'); bar.className = 'bar' + (Number(x.count || 0) === 0 ? ' bar-zero' : '');
      bar.style.height = Math.max(3, Math.round((Number(x.count || 0) / max) * 64)) + 'px';
      wrap.title = EN
        ? (x.date || '') + ': ' + (x.count || 0) + ' views · ' + (x.uniques || 0) + ' unique visitors'
        : (x.date || '') + '：访问 ' + (x.count || 0) + ' 次 · 独立访客 ' + (x.uniques || 0);
      wrap.appendChild(bar); chart.appendChild(wrap);
      const lb = document.createElement('span'); lb.textContent = i % 2 === 0 ? String(x.date || '').slice(5) : '';
      lb.title = x.date || ''; labels.appendChild(lb);
    });
  }

  async function loadStats() {
    try {
      const r = await fetch('data/stats.json', { cache: 'no-store' });
      if (r.ok) applyFromStats(await r.json());
    } catch (e) { /* static stats are best-effort */ }
  }

  async function loadRelease() {
    try {
      const r = await fetch(releaseApi, { headers: { Accept: 'application/vnd.github+json' }, cache: 'no-store' });
      if (!r.ok) throw new Error('release api ' + r.status);
      const rel = await r.json();
      if (rel && Array.isArray(rel.assets)) {
        applyDownloads(rel.assets);
        if (rel.tag_name) { latestRelease = rel.tag_name; setText('[data-version]', (EN ? 'Version ' : '版本 ') + rel.tag_name); }
      }
    } catch (e) { /* fallback to stats.json values */ }
  }

  async function hitCountryCounter() {
    try {
      const geoRes = await fetch('https://ipwho.is/', { cache: 'no-store' });
      if (!geoRes.ok) return;
      const geo = await geoRes.json();
      let cc = geo && geo.country_code ? String(geo.country_code).toLowerCase() : '';
      if (!cc) return;
      const key = COUNTRY_CODES.includes(cc) ? cc : 'other';
      await fetch(counterBase + '/hit/' + counterNs + '/country-' + key, { cache: 'no-store' });
    } catch (e) { /* country stats are best-effort; never block page */ }
  }

  async function loadPageViews() {
    let counted = false;
    try { counted = !!sessionStorage.getItem('gpsspeed-visit-counted'); } catch (e) {}
    try {
      if (!isPreview) {
        let url = counterBase + '/get/' + counterNs + '/' + counterKey;
        if (!counted) {
          url = counterBase + '/hit/' + counterNs + '/' + counterKey;
          try { sessionStorage.setItem('gpsspeed-visit-counted', '1'); } catch (e) {}
          hitCountryCounter();
        }
        const r = await fetch(url, { cache: 'no-store' });
        if (!r.ok) throw new Error('counter api ' + r.status);
        const j = await r.json();
        if (j && typeof j.value === 'number') {
          setText('[data-stat="page-views"]', fmt(j.value));
          return;
        }
      } else {
        const r = await fetch(counterBase + '/get/' + counterNs + '/' + counterKey, { cache: 'no-store' });
        if (r.ok) {
          const j = await r.json();
          if (j && typeof j.value === 'number') { setText('[data-stat="page-views"]', fmt(j.value)); return; }
        }
      }
    } catch (e) { /* fallback below */ }
    try {
      const r = await fetch('data/stats.json', { cache: 'no-store' });
      if (r.ok) { const s = await r.json(); setText('[data-stat="page-views"]', fmt(s.page_views || 0)); }
    } catch (e) {}
  }

  function setLang(lang) {
    try { localStorage.setItem('gps_lang', lang); } catch (e) {}
  }
  const langLinks = document.querySelectorAll('[data-lang-link]');
  langLinks.forEach((a) => a.addEventListener('click', () => setLang(a.getAttribute('data-lang-link'))));

  // 问题反馈：复制诊断模板（纯本地复制，不发起任何上报）
  function feedbackTemplate() {
    const ver = latestRelease || 'v2.2.2';
    if (EN) {
      return [
        '[GPSSpeed Bug Report]',
        'Platform: Android phone / Android head unit / WinCE 6.0 (pick one)',
        'Version: ' + ver + ' (Settings → About → Current version)',
        'Device & screen: model or head unit + resolution + OS version',
        'Theme / language: ',
        'Steps to reproduce:',
        '1. ',
        '2. ',
        '3. ',
        'Expected result: ',
        'Actual result: ',
        'Extra info: (log excerpt, stats.csv or feedback.txt)'
      ].join('\n');
    }
    return [
      '【GPS测速 Bug 反馈】',
      '平台：Android 手机 / Android 车机 / WinCE 6.0 车机（三选一）',
      '版本：' + ver + '（设置 → 关于详情 → 当前版本）',
      '设备与屏幕：机型或车机方案 + 分辨率 + 系统版本',
      '界面主题 / 语言：',
      '复现步骤：',
      '1. ',
      '2. ',
      '3. ',
      '期望结果：',
      '实际结果：',
      '附加信息：（日志片段、stats.csv 或 feedback.txt）'
    ].join('\n');
  }

  function copyText(text) {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      return navigator.clipboard.writeText(text).then(() => true).catch(() => fallbackCopy(text));
    }
    return Promise.resolve(fallbackCopy(text));
  }
  function fallbackCopy(text) {
    try {
      const ta = document.createElement('textarea');
      ta.value = text; ta.setAttribute('readonly', ''); ta.style.position = 'fixed'; ta.style.left = '-9999px';
      document.body.appendChild(ta); ta.select();
      const ok = document.execCommand('copy');
      document.body.removeChild(ta);
      return ok;
    } catch (e) { return false; }
  }
  document.querySelectorAll('[data-copy-feedback]').forEach((btn) => {
    btn.addEventListener('click', () => {
      copyText(feedbackTemplate()).then((ok) => {
        const idle = btn.getAttribute('data-idle-label') || btn.textContent;
        btn.textContent = ok ? (EN ? 'Copied ✓ Paste it into the issue' : '已复制 ✓ 粘贴到 Issue 里') : (EN ? 'Copy failed — please select manually' : '复制失败，请手动复制');
        clearTimeout(btn._fbTimer);
        btn._fbTimer = setTimeout(() => { btn.textContent = idle; }, 2400);
      });
    });
  });

  loadStats();
  loadRelease();
  loadPageViews();
})();
