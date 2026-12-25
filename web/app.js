/* WiFi Scanner by Paker — interfejs (desktop Electron + strona) */
(function () {
  const W = window.PakerWifi;
  const desktop = !!window.paker;
  const $ = (s) => document.querySelector(s);
  const state = { nets: [], sel: null, sort: { k: 'dbm', d: -1 }, hist: Object.create(null), timer: null, finder: false, audio: null, busy: false };

  const NAME = ({"pl": "Skaner Wi-Fi", "en": "WiFi Scanner", "de": "WLAN-Scanner", "fr": "Scanner Wi-Fi", "es": "Escáner Wi-Fi", "it": "Scanner Wi-Fi", "pt": "Scanner de Wi-Fi", "nl": "Wifi-scanner", "cs": "Skener Wi-Fi", "sk": "Skener Wi-Fi", "uk": "Сканер Wi-Fi", "ru": "Сканер Wi-Fi", "tr": "Wi-Fi Tarayıcı", "zh": "Wi-Fi 扫描器"})[window.PakerI18n ? window.PakerI18n.lang : 'pl'] || 'WiFi Scanner'; // nazwa w języku programu
  if (desktop) document.title = NAME + ' by Paker';
  /* ---------- układ ---------- */
  $('#app').innerHTML = `
  <header>
    <img class="logo" src="icon.png" alt="">
    <div><h1 data-notr>${NAME} by Paker</h1><small>znajdzie każdą sieć</small></div>
    <div class="sp"></div><span id="status" style="color:var(--mut)"></span><select id="lang" aria-label="Language" data-notr style="width:auto;margin-left:8px"></select>
  </header>
  <div class="bar">
    ${desktop ? `<button class="btn pri" id="scan">Skanuj</button>
    <select id="auto"><option value="0">Auto: wyłączone</option><option value="3000">Auto: co 3 s</option><option value="5000">Auto: co 5 s</option><option value="15000" selected>Auto: co 15 s</option></select><button class="btn" id="pause" title="Zatrzymaj automatyczne skanowanie (wykres przestaje się zmieniać)">Pauza</button>`
    : `<button class="btn pri" id="import">Wczytaj wynik skanowania</button><input type="file" id="file" accept=".json,.txt" hidden>`}
    <input type="search" id="q" placeholder="Szukaj sieci…">
    <select id="band"><option value="">Wszystkie pasma</option><option>2.4 GHz</option><option>5 GHz</option><option>6 GHz</option></select>
    <button class="btn" id="finder">Szukaj routera</button>
    <div class="sp"></div>
    <button class="btn" id="howTo" type="button">Jak to działa</button><button class="btn" id="csv">CSV</button><button class="btn" id="json">JSON</button>
  </div>
  <div id="err" class="err" hidden></div>
  <nav class="views"><button class="vtab on" data-v="sieci">Sieci</button><button class="vtab" data-v="kanaly">Kanały</button></nav>
  <main data-view="sieci">
    <section class="card" id="netCard"><h2>Sieci w pobliżu <span id="count"></span></h2>
      <div class="scroll"><table><thead><tr>
        <th data-k="ssid">Nazwa</th><th data-k="dbm">Sygnał</th><th data-k="channel">Kanał</th><th data-k="band">Pasmo</th><th data-k="standard">Standard</th><th data-k="securityLevel">Zabezpieczenia</th><th data-k="vendor">Producent</th><th data-k="bssid">BSSID</th>
      </tr></thead><tbody id="rows"></tbody></table><div id="empty" class="empty"></div></div></section>
    <div class="side">
      ${desktop ? '' : `<section class="card" id="importCard"><h2>Wklej wynik skanowania</h2><div class="pad">
        <textarea id="paste" placeholder="Wklej tutaj wynik polecenia:&#10;netsh wlan show networks mode=bssid   (Windows)&#10;nmcli -t -f SSID,BSSID,CHAN,FREQ,SIGNAL,SECURITY dev wifi list   (Linux)&#10;albo plik JSON wyeksportowany z aplikacji."></textarea>
        <div style="margin-top:8px"><button class="btn pri" id="parse">Analizuj</button></div>
        <div class="note" style="padding:8px 0 0">Przeglądarka nie ma dostępu do skanowania Wi-Fi, więc strona analizuje dane z aplikacji lub z wklejonego polecenia. Nic nie jest wysyłane na serwer.</div></div></section>
        <section class="card"><h2>Twoje połączenie</h2><div class="pad kv" id="conn"></div></section>`}
      <section class="card" id="connCard" hidden><h2>Połączono z</h2><div class="pad" id="connNow"></div></section>
      <section class="card" id="recCard"><h2>Rekomendacja kanału</h2><div class="pad" id="rec"></div></section>
      <section class="card" id="chanCard"><h2>Zatłoczenie kanałów <span id="ctabs" class="tabs"></span></h2><div class="pad" style="position:relative"><canvas id="chan" height="230"></canvas><div id="tip" class="tip" hidden></div><div id="legend" class="legend"></div><div class="note" style="padding:6px 0 0">Każda sieć ma swój kolor (ten sam co kropka na liście). Kliknij krzywą lub pozycję legendy, aby ją zaznaczyć. Szerokie kanały (40/80 MHz) są rysowane szerzej.</div></div></section>
      <section class="card" id="loadCard"><h2>Obciążenie kanałów <span id="ltabs" class="tabs"></span></h2><div class="pad" id="loads"></div></section>
      <section class="card" id="detail"><h2>Wybrana sieć</h2><div class="pad" id="det"><div class="empty">Kliknij sieć na liście.</div></div></section>
    </div>
  </main>`;

  /* ---------- pomocnicze ---------- */
  const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
  const bars = (dbm) => {
    const n = dbm >= -55 ? 4 : dbm >= -67 ? 3 : dbm >= -78 ? 2 : dbm >= -90 ? 1 : 0;
    const cls = n >= 3 ? '' : n === 2 ? 'mid' : 'low';
    return `<span class="bars ${cls}">${[0, 1, 2, 3].map((i) => `<i class="${i < n ? 'on' : ''}" style="height:${5 + i * 3}px"></i>`).join('')}</span>`;
  };
  const cv = (n) => getComputedStyle(document.documentElement).getPropertyValue(n).trim() || '#8b97b3';
  const PAL=['#3b9eff','#34c98b','#f5b53d','#f0586b','#b583ff','#4fd1d9','#ff8f5a','#9ad94a','#ff6fb5','#c9b27a'];
  const netColor=(n)=>{ let h=0; for (const c of n.bssid) h=(h*31+c.charCodeAt(0))>>>0; return PAL[h%PAL.length]; };
  const colorOf = (dbm) => (dbm >= -67 ? '#34c98b' : dbm >= -78 ? '#f5b53d' : '#f0586b');
  const showErr = (m) => { const e = $('#err'); e.hidden = !m; e.textContent = m || ''; };
  function download(name, text, type) {
    const a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob([text], { type }));
    a.download = name; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 1000);
  }

  /* ---------- dane ---------- */
  function setNets(nets, conn) {
    nets = [...new Map(nets.slice(0, 4096).map(n => [n.bssid, n])).values()];
    W.markConnected(nets, conn); W.annotate(nets);
    state.nets = nets; state.conn = conn || null;
    const t = Date.now();
    for (const n of nets) {
      const h = (state.hist[n.bssid] = state.hist[n.bssid] || []);
      h.push({ t, dbm: n.dbm }); if (h.length > 120) h.shift();
    }
    for (const k of Object.keys(state.hist)) if (t - state.hist[k].at(-1).t > 15 * 60 * 1000) delete state.hist[k];
    const keys = Object.keys(state.hist); if (keys.length > 4096) for (const k of keys.slice(0, keys.length - 4096)) delete state.hist[k];
    if (state.sel && !nets.find((n) => n.bssid === state.sel)) state.sel = null;
    render();
  }
  function visible() {
    const q = $('#q').value.trim().toLowerCase(), b = $('#band').value;
    const { k, d } = state.sort;
    return state.nets
      .filter((n) => (!b || n.band === b) && (!q || (n.ssid + n.bssid + (n.vendor || '') + (n.ssidGuess || '')).toLowerCase().includes(q)))
      .sort((x, y) => (x[k] > y[k] ? 1 : x[k] < y[k] ? -1 : 0) * d);
  }

  /* ---------- rysowanie ---------- */
  function render() {
    const list = visible();
    $('#count').textContent = state.nets.length ? `(${list.length}/${state.nets.length})` : '';
    $('#rows').innerHTML = list.map((n) => `<tr class="row ${n.bssid === state.sel ? 'sel' : ''}" data-b="${n.bssid}">
      <td><i class="dot" style="background:${netColor(n)}"></i>${esc(n.ssid)}${n.ssidGuess ? ` <span class="mt" title="Ten sam router co sieć „${esc(n.ssidGuess)}” (prawie ten sam BSSID) — to domysł">≈ ${esc(n.ssidGuess)}</span>` : ''}${n.connected ? ' <span class="tag on">połączono</span>' : ''}</td><td>${bars(n.dbm)}${n.dbm} dBm</td><td>${n.channel}${n.width ? ` <span class="mt">(${n.width} MHz)</span>` : ''}</td><td>${n.band}</td>
      <td>${esc(n.standard || '—')}</td><td><span class="tag s${n.securityLevel}">${esc(n.security)}</span></td><td>${esc(n.vendor || '—')}</td><td style="color:var(--mut)">${n.bssid}</td></tr>`).join('');
    $('#empty').textContent = state.nets.length ? (list.length ? '' : 'Brak sieci spełniających filtr.') :
      desktop ? 'Brak wyników. Kliknij „Skanuj”.' : 'Wczytaj wynik skanowania z aplikacji lub wklej wynik polecenia.';
    const hasStd = state.nets.some((n) => n.standard);
    document.querySelectorAll('th[data-k="standard"]').forEach((t) => { t.style.display = hasStd ? '' : 'none'; });
    document.querySelectorAll('#rows tr').forEach((r) => { if (!hasStd) r.children[4].style.display = 'none'; });
    renderConn(); renderRec(); drawChannels(); renderLoads(); renderDetail();
  }

  function renderConn() {
    const cur = state.nets.filter((n) => n.connected).sort((a, b) => b.dbm - a.dbm)[0];
    const el = $('#connNow'); if (!el) return;
    $('#connCard').hidden = !desktop && !cur;
    if (!cur) {
      el.innerHTML = state.conn && state.conn.ssid
        ? `<div class="kv"><span>Sieć</span><span>${esc(state.conn.ssid)}</span>${state.conn.channel ? `<span>Kanał</span><span>${state.conn.channel}</span>` : ''}${state.conn.rate ? `<span>Prędkość łącza</span><span>${state.conn.rate} Mb/s</span>` : ''}</div>`
        : '<div class="empty" style="padding:6px 0">Brak połączenia z Wi-Fi (albo połączenie kablowe).</div>';
      return;
    }
    const same = state.nets.filter((n) => n.ssid === cur.ssid && n !== cur).map((n) => n.band).filter((b, i, a) => a.indexOf(b) === i && b !== cur.band);
    el.innerHTML = `<div class="kv"><span>Sieć</span><span><b>${esc(cur.ssid)}</b></span>
      <span>Pasmo i kanał</span><span>${cur.band}, kanał ${cur.channel}${cur.width ? ` (${cur.width} MHz)` : ''}</span>
      <span>Sygnał</span><span>${bars(cur.dbm)}${cur.dbm} dBm</span>
      ${cur.standard ? `<span>Standard</span><span>${esc(cur.standard)}</span>` : ''}
      ${cur.rate ? `<span>Prędkość łącza</span><span>${cur.rate} Mb/s</span>` : ''}
      ${cur.vendor ? `<span>Router</span><span>${esc(cur.vendor)}</span>` : ''}</div>
      <div class="note" style="padding:8px 0 0">Twoje urządzenie jest w paśmie ${cur.band}${same.length ? ` — ta sama sieć nadaje też w ${same.join(', ')}` : ''}. Wykres i rekomendacja pokazują wszystkie pasma osobno.</div>`;
  }
  function renderLoads() {
    const el = $('#loads'); if (!el) return;
    const bands = ['2.4 GHz', '5 GHz', '6 GHz'].filter((b) => state.nets.some((n) => n.band === b));
    const band = chartBand();
    $('#ltabs').innerHTML = bands.map((b) => `<button class="tab ${b === band ? 'on' : ''}" data-b="${b}">${b}</button>`).join('');
    if (!bands.length) { el.innerHTML = '<div class="empty" style="padding:10px">Brak danych.</div>'; return; }
    const best = W.bestChannel(state.nets, band);
    const names = { free: 'wolny', busy: 'zajęty', overloaded: 'przeciążony' };
    const rows = W.channelLoads(state.nets, band).filter((x) => band === '2.4 GHz' || x.networks || x.channel === best);
    el.innerHTML = rows.map((x) => `<div class="ld ${x.channel === best ? 'best' : ''}"><b>${x.channel}</b><div class="bar2"><i class="${x.status}" style="width:${Math.max(3, x.load)}%"></i></div><span class="${x.status}">${x.load}% · ${names[x.status]}</span><span class="mt">${x.networks} sieci</span></div>`).join('')
      + `<div class="note" style="padding:6px 0 0">${best ? `★ Najlepszy kanał: <b>${best}</b>. ` : ''}Obciążenie to szacunek z mocy i liczby nakładających się sieci (z uwzględnieniem szerokości kanału, jeśli jest znana).</div>`;
  }

  function renderRec() {
    const el = $('#rec'); const parts = [];
    for (const band of ['2.4 GHz', '5 GHz', '6 GHz']) {
      if (!state.nets.some((n) => n.band === band)) continue;
      const best = W.bestChannel(state.nets, band);
      const cnt = state.nets.filter((n) => n.band === band).length;
      if (best) parts.push(`<div class="rec"><b>${best}</b><div>Najlepszy kanał w paśmie ${band}<br><span style="color:var(--mut)">${cnt} sieci w paśmie${band === '2.4 GHz' ? ' · brane pod uwagę kanały 1, 6, 11' : band === '5 GHz' ? ' · tylko 36–48' : ''}</span></div></div>`);
    }
    if (parts.length) parts.push(`<div class="note">20 MHz · Sprawdź dozwolone kanały w routerze</div>`);
    const weak = state.nets.filter((n) => n.securityLevel === 0);
    if (weak.length) parts.push(`<div class="note" style="padding:6px 0 0;color:var(--warn)">Uwaga: ${weak.length} sieci bez ochrony lub z WEP — nie łącz się z nimi bez VPN.</div>`);
    el.innerHTML = parts.join('<div style="height:10px"></div>') || '<div class="empty" style="padding:10px">Brak danych.</div>';
  }

  function sizeCanvas(c, h) {
    const r = devicePixelRatio || 1, w = c.clientWidth;
    c.width = w * r; c.height = h * r; const g = c.getContext('2d'); g.scale(r, r); return { g, w, h };
  }
  /* ---------- wykres zatłoczenia kanałów ---------- */
  let hit = []; // obszary krzywych do klikania/podpowiedzi
  function chartBand() {
    const bands = ['2.4 GHz', '5 GHz', '6 GHz'].filter((b) => state.nets.some((n) => n.band === b));
    if (state.cband && bands.includes(state.cband)) return state.cband;
    const f = $('#band').value; if (f && bands.includes(f)) return f;
    const sel = state.nets.find((n) => n.bssid === state.sel); if (sel) return sel.band;
    return bands[0] || '2.4 GHz';
  }
  function drawChannels() {
    const band = chartBand();
    const bands = ['2.4 GHz', '5 GHz', '6 GHz'].filter((b) => state.nets.some((n) => n.band === b));
    $('#ctabs').innerHTML = bands.map((b) => `<button class="tab ${b === band ? 'on' : ''}" data-b="${b}">${b}</button>`).join('');
    const c = $('#chan'); const { g, w, h } = sizeCanvas(c, 230);
    g.clearRect(0, 0, w, h); hit = [];
    const list = state.nets.filter((n) => n.band === band).sort((x, y) => y.dbm - x.dbm);
    const lg = $('#legend');
    if (!list.length) { g.fillStyle = cv('--mut'); g.font = '12px sans-serif'; g.fillText(window.T ? window.T('Brak sieci w paśmie {0}', band) : 'Brak sieci w paśmie ' + band, 10, 20); lg.innerHTML = ''; return; }
    const chans = list.map((n) => n.channel);
    const is24 = band === '2.4 GHz';
    const mid = (n) => W.centerChannel(n), wide = (n) => Math.max(20, n.width || 20) / 10;
    const min = is24 ? -1 : Math.min(...list.map((n) => Math.min(mid(n) - wide(n), n.channel - 10))) - 2, max = is24 ? 15 : Math.max(...list.map((n) => Math.max(mid(n) + wide(n), n.channel + 10))) + 2;
    const L = 34, R = 10, T = 14, B = 26, base = h - B;
    const X = (ch) => L + ((ch - min) / (max - min)) * (w - L - R);
    const Y = (dbm) => T + (1 - (Math.max(-100, Math.min(-30, dbm)) + 100) / 70) * (base - T);
    // siatka i oś dBm
    g.font = '10px sans-serif'; g.textAlign = 'right'; g.lineWidth = 1;
    [-30, -50, -70, -90].forEach((v) => { const y = Y(v); g.strokeStyle = cv('--line'); g.beginPath(); g.moveTo(L, y); g.lineTo(w - R, y); g.stroke(); g.fillStyle = cv('--mut'); g.fillText(v, L - 5, y + 3); });
    // słabsze rysujemy pierwsze, żeby silne były na wierzchu
    [...list].reverse().forEach((n) => {
      const m = mid(n), col = netColor(n), xm = X(m), x0 = X(m - wide(n)), x1 = X(m + wide(n)), y = Y(n.dbm), isSel = n.bssid === state.sel;
      g.beginPath(); g.moveTo(x0, base); g.quadraticCurveTo(x0 + (xm - x0) * 0.2, y, xm, y); g.quadraticCurveTo(x1 - (x1 - xm) * 0.2, y, x1, base);
      g.fillStyle = col + (isSel ? '77' : '28'); g.fill(); g.strokeStyle = col; g.lineWidth = isSel ? 3 : 1.6; g.stroke();
      hit.push({ n, xm, x0, x1, y });
    });
    // oś kanałów
    g.textAlign = 'center'; g.fillStyle = cv('--mut'); g.font = '11px sans-serif';
    const ticks = is24 ? range1(1, 13) : [...new Set(chans)].sort((a, b) => a - b);
    ticks.forEach((t) => g.fillText(t, X(t), h - 9));
    g.fillText(window.T ? window.T('kanał') : 'kanał', w - 18, h - 9);
    // podpisy nazw przy szczytach (bez nakładania się)
    g.font = '600 11px sans-serif'; g.textAlign = 'center';
    const used = []; let shown = 0;
    for (const n of list) {
      if (shown >= 9 && n.bssid !== state.sel) continue;
      let t = n.ssid.length > 14 ? n.ssid.slice(0, 13) + '…' : n.ssid;
      const tw = g.measureText(t).width + 6, cx = Math.min(Math.max(X(mid(n)), tw / 2), w - tw / 2);
      let ty = Y(n.dbm) - 6, ok = false;
      for (let k = 0; k < 6 && !ok; k++) {
        const r = { x: cx - tw / 2, y: ty - 12, w: tw, h: 14 };
        if (r.y < 2) break;
        if (!used.some((u) => r.x < u.x + u.w && u.x < r.x + r.w && r.y < u.y + u.h && u.y < r.y + r.h)) { used.push(r); ok = true; } else ty -= 14;
      }
      if (!ok && n.bssid !== state.sel) continue;
      g.fillStyle = cv('--bg') + 'dd'; g.fillRect(cx - tw / 2, ty - 11, tw, 14);
      g.fillStyle = netColor(n); g.fillText(t, cx, ty); shown++;
    }
    // legenda
    lg.innerHTML = list.map((n) => `<div class="lg ${n.bssid === state.sel ? 'sel' : ''}" data-b="${n.bssid}"><i class="dot" style="background:${netColor(n)}"></i><span class="nm">${esc(n.ssid)}</span><span class="mt">kanał ${n.channel} · ${n.dbm} dBm</span></div>`).join('');
  }
  function range1(a, b) { const r = []; for (let i = a; i <= b; i++) r.push(i); return r; }
  function pick(e) {
    const r = $('#chan').getBoundingClientRect(), x = e.clientX - r.left, y = e.clientY - r.top;
    const base = r.height - 26; let best = null;
    for (const k of hit) {
      if (x < k.x0 || x > k.x1) continue;
      const t = (x - k.xm) / ((k.x1 - k.x0) / 2), top = base - (base - k.y) * Math.max(0, 1 - t * t);
      if (y >= top - 3 && y <= base + 2 && (!best || k.n.dbm > best.n.dbm)) best = k;
    }
    return best;
  }

  function renderDetail() {
    const n = state.nets.find((x) => x.bssid === state.sel);
    const el = $('#det');
    if (!n) { el.innerHTML = '<div class="empty">Kliknij sieć na liście.</div>'; return; }
    if (state.finder) {
      el.innerHTML = `<div class="meter"><div class="big" style="color:${colorOf(n.dbm)}">${n.dbm} <small style="font-size:18px">dBm</small></div>
        <div class="hint">${esc(n.ssid)} · ${n.percent}%${n.distance ? ` · ok. ${n.distance} m (szac.)` : ''} — idź tam, gdzie liczba jest bliżej zera (−30 = bardzo blisko)</div></div><canvas id="hist" height="110"></canvas>`;
      beep(n.dbm);
    } else {
      el.innerHTML = `<div class="kv"><span>Nazwa</span><span>${esc(n.ssid)}</span><span>BSSID</span><span>${n.bssid}</span>
        <span>Sygnał</span><span>${n.dbm} dBm (${n.percent}%)</span><span>Kanał</span><span>${n.channel} (${n.freq || '?'} MHz, ${n.band})</span>
        <span>Zabezpieczenia</span><span>${esc(n.security)}</span>${n.standard || n.radio ? `<span>Standard</span><span>${esc(n.standard || n.radio)}</span>` : ''}
        ${n.width ? `<span>Szerokość kanału</span><span>${n.width} MHz</span>` : ''}${n.vendor ? `<span>Producent</span><span>${esc(n.vendor)}</span>` : ''}
        ${n.distance ? `<span>Odległość (szac.)</span><span>ok. ${n.distance} m</span>` : ''}${n.ssidGuess ? `<span>Ukryta sieć</span><span>prawdopodobnie router sieci „${esc(n.ssidGuess)}”</span>` : ''}</div>
        <div style="margin-top:10px;color:var(--mut)">Sygnał w czasie</div><canvas id="hist" height="110"></canvas>`;
    }
    drawHist(state.hist[n.bssid] || []);
  }
  function drawHist(h) {
    const c = $('#hist'); if (!c) return; const { g, w, hh = 110 } = Object.assign(sizeCanvas(c, 110), {});
    const H = 110; g.clearRect(0, 0, w, H);
    g.strokeStyle = cv('--line'); g.fillStyle = cv('--mut'); g.font = '10px sans-serif';
    [-30, -50, -70, -90].forEach((v) => { const y = 6 + (1 - (v + 100) / 70) * (H - 12); g.beginPath(); g.moveTo(28, y); g.lineTo(w, y); g.stroke(); g.fillText(v, 0, y + 3); });
    if (h.length < 2) return;
    g.beginPath(); h.forEach((p, i) => { const x = 28 + (i / (h.length - 1)) * (w - 30), y = 6 + (1 - (p.dbm + 100) / 70) * (H - 12); i ? g.lineTo(x, y) : g.moveTo(x, y); });
    g.strokeStyle = '#3b9eff'; g.lineWidth = 2; g.stroke();
  }

  /* ---------- tryb „szukaj routera” (dźwięk rośnie z sygnałem) ---------- */
  function beep(dbm) {
    if (!state.finder) return;
    try {
      state.audio = state.audio || new (window.AudioContext || window.webkitAudioContext)();
      const a = state.audio, o = a.createOscillator(), gn = a.createGain();
      o.frequency.value = 300 + Math.max(0, Math.min(70, dbm + 100)) * 14;
      gn.gain.value = 0.05; o.connect(gn); gn.connect(a.destination); o.start(); o.stop(a.currentTime + 0.12);
    } catch (e) { /* brak dźwięku */ }
  }

  /* ---------- zdarzenia ---------- */
  $('#rows').addEventListener('click', (e) => { const r = e.target.closest('tr'); if (r) { state.sel = r.dataset.b; render(); } });
  document.querySelectorAll('th').forEach((th) => th.addEventListener('click', () => {
    const k = th.dataset.k; state.sort = { k, d: state.sort.k === k ? -state.sort.d : (k === 'dbm' ? -1 : 1) }; render();
  }));
  $('#chan').addEventListener('mousemove', (e) => {
    const k = pick(e), tip = $('#tip'); $('#chan').style.cursor = k ? 'pointer' : 'default';
    if (!k) { tip.hidden = true; return; }
    tip.hidden = false; tip.innerHTML = `<b>${esc(k.n.ssid)}</b><br>kanał ${k.n.channel}${k.n.width ? ' (' + k.n.width + ' MHz)' : ''} · ${k.n.dbm} dBm<br>${esc(k.n.security)}${k.n.vendor ? '<br>' + esc(k.n.vendor) : ''}${k.n.standard ? ' · ' + esc(k.n.standard) : ''}`;
    const r = $('#chan').getBoundingClientRect(), pr = $('#chan').parentElement.getBoundingClientRect();
    tip.style.left = Math.min(e.clientX - pr.left + 12, pr.width - 150) + 'px'; tip.style.top = (e.clientY - pr.top + 12) + 'px';
  });
  $('#chan').addEventListener('mouseleave', () => { $('#tip').hidden = true; });
  $('#chan').addEventListener('click', (e) => { const k = pick(e); if (k) { state.sel = k.n.bssid; render(); } });
  $('#legend').addEventListener('click', (e) => { const r = e.target.closest('.lg'); if (r) { state.sel = r.dataset.b; render(); } });
  $('#ctabs').addEventListener('click', (e) => { const b = e.target.closest('.tab'); if (b) { state.cband = b.dataset.b; drawChannels(); renderLoads(); } });
  $('#ltabs').addEventListener('click', (e) => { const b = e.target.closest('.tab'); if (b) { state.cband = b.dataset.b; drawChannels(); renderLoads(); } });
  document.querySelector('.views').addEventListener('click', (e) => {
    const b = e.target.closest('.vtab'); if (!b) return;
    state.view = b.dataset.v;
    document.querySelectorAll('.vtab').forEach((t) => t.classList.toggle('on', t === b));
    document.querySelector('main').dataset.view = state.view;
    render();
  });
  $('#q').addEventListener('input', render); $('#band').addEventListener('change', render);
  $('#finder').addEventListener('click', () => {
    state.finder = !state.finder; $('#finder').classList.toggle('pri', state.finder);
    if (state.finder && !state.sel && state.nets.length) state.sel = visible()[0]?.bssid || state.nets[0].bssid;
    if (desktop && state.finder && +$('#auto').value === 0) { $('#auto').value = '3000'; schedule(); }
    render();
  });
  $('#csv').addEventListener('click', () => download('wifi-scan.csv', '﻿' + W.toCSV(visible()), 'text/csv'));
  $('#json').addEventListener('click', () => download('wifi-scan.json', JSON.stringify({ app: 'WiFi Scanner by Paker', time: new Date().toISOString(), networks: visible() }, null, 2), 'application/json'));
  new MutationObserver(() => { drawChannels(); const n = state.nets.find((x) => x.bssid === state.sel); if (n) drawHist(state.hist[n.bssid] || []); }).observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });
  window.addEventListener('resize', () => { drawChannels(); const n = state.nets.find((x) => x.bssid === state.sel); if (n) drawHist(state.hist[n.bssid] || []); });

  /* ---------- desktop: skanowanie ---------- */
  async function scan() {
    if (state.busy) return; state.busy = true; $('#status').textContent = 'Skanowanie…'; showErr('');
    try {
      const r = await window.paker.scan();
      if (r.error) showErr(r.error); else { if (!r.cached) setNets(r.networks, r.connection); $('#status').textContent = 'Ostatni skan: ' + new Date(r.measuredAt || Date.now()).toLocaleTimeString(window.PakerI18n && window.PakerI18n.lang !== 'pl' ? window.PakerI18n.lang : 'pl-PL'); }
    } catch (e) { showErr(String(e)); }
    state.busy = false; if (!$('#status').textContent.startsWith('Ostatni')) $('#status').textContent = '';
  }
  function schedule() { clearInterval(state.timer); const ms = +$('#auto').value; if (ms && !state.paused) state.timer = setInterval(scan, ms); }
  if (desktop) {
    $('#scan').addEventListener('click', scan); $('#auto').addEventListener('change', schedule);
    $('#pause').addEventListener('click', () => {
      state.paused = !state.paused; $('#pause').textContent = state.paused ? 'Wznów' : 'Pauza'; $('#pause').classList.toggle('pri', state.paused); schedule();
      $('#status').textContent = state.paused ? 'Pauza — skanowanie zatrzymane' : ''; if (!state.paused) scan();
    });
    scan(); schedule();
  } else {
    /* ---------- strona: import + informacje o połączeniu ---------- */
    const load = (text) => {
      const nets = W.parseAny(text);
      if (!nets.length) { showErr('Nie rozpoznano żadnej sieci. Sprawdź, czy wkleiłeś pełny wynik polecenia lub plik JSON z aplikacji.'); return; }
      showErr(''); setNets(nets); $('#status').textContent = `Wczytano ${nets.length} sieci`;

    };
    $('#import').addEventListener('click', () => $('#file').click());
    $('#file').addEventListener('change', async (e) => { const f = e.target.files[0]; if (f && f.size <= 4 * 1024 * 1024) load(await f.text()); else if (f) showErr("Plik przekracza 4 MiB / File exceeds 4 MiB"); e.target.value = ''; });
    $('#parse').addEventListener('click', () => load($('#paste').value));
    const c = navigator.connection || {};
    const rows = [['Połączenie', navigator.onLine ? 'online' : 'offline'], ['Typ', c.type || c.effectiveType || 'brak danych w tej przeglądarce'],
      ['Szac. prędkość', c.downlink ? c.downlink + ' Mb/s' : 'brak danych'], ['Opóźnienie (RTT)', c.rtt != null ? c.rtt + ' ms' : 'brak danych']];
    $('#conn').innerHTML = rows.map(([a, b]) => `<span>${a}</span><span>${esc(b)}</span>`).join('');
    render();
  }
  if (desktop) render();
})();

/* instrukcja „Jak to działa” (wspólna dla programów: pakersoft.com/pomoc) */
(function () {
  var b = document.getElementById('howTo'); if (!b) return;
  var T = window.T || function (s) { return s; }, root = document.documentElement;
  b.addEventListener('click', function () {
    var title = T('Jak to działa'), off = !navigator.onLine, d = document.createElement('div'), g = document.querySelector('#finder').classList.contains('pri') ? 2 : document.querySelector('main').dataset.view === 'kanaly' ? 1 : 0;
    d.className = 'guide'; d.setAttribute('role', 'dialog'); d.setAttribute('aria-modal', 'true'); d.setAttribute('aria-label', title); d.setAttribute('data-notr', '');
    d.innerHTML = '<div class="gbox"><div class="ghead"><b></b><button type="button" class="gx">×</button></div></div>';
    d.querySelector('b').textContent = title; var x = d.querySelector('.gx'); x.title = x.ariaLabel = T('Zamknij');
    var f = document.createElement(off ? 'p' : 'iframe'); f.title = title;
    if (off) f.textContent = T('Do obejrzenia instrukcji potrzebny jest internet.');
    else f.src = 'https://pakersoft.com/pomoc/?app=wifi-scanner&embed=1&g=' + g + '&lang=' + ((window.PakerI18n && PakerI18n.lang) || 'pl') + '&theme=' + (root.dataset.theme || 'light');
    d.firstChild.appendChild(f);
    function close() { d.remove(); document.removeEventListener('keydown', key); b.focus(); }
    function key(e) { if (e.key === 'Escape') close(); }
    document.addEventListener('keydown', key); d.addEventListener('click', function (e) { if (e.target === d || e.target === x) close(); });
    document.body.appendChild(d); x.focus();
  });
})();
