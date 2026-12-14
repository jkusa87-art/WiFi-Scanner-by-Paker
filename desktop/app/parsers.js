/* WiFi Scanner by Paker — wspólne parsery i analiza (desktop + strona).
 * Każda sieć jest sprowadzana do postaci:
 * { ssid, bssid, dbm, percent, channel, freq, band, security, radio }
 */
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.PakerWifi = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  const pctToDbm = (p) => Math.round(p / 2 - 100);
  const dbmToPct = (d) => Math.max(0, Math.min(100, Math.round(2 * (d + 100))));

  function freqToChannel(f) {
    if (f === 2484) return 14;
    if (f >= 2412 && f <= 2472) return (f - 2407) / 5;
    if (f >= 5000 && f < 5950) return (f - 5000) / 5;
    if (f >= 5955 && f <= 7115) return (f - 5950) / 5;
    return 0;
  }
  function channelToFreq(ch, band) {
    if (band === '6 GHz') return 5950 + ch * 5;
    if (ch === 14) return 2484;
    if (ch >= 1 && ch <= 13 && band !== '5 GHz') return 2407 + ch * 5;
    return 5000 + ch * 5;
  }
  function bandOf(freq) {
    if (freq >= 5925) return '6 GHz';
    if (freq >= 4900) return '5 GHz';
    return '2.4 GHz';
  }

  /* ---------- ocena zabezpieczeń ---------- */
  function rateSecurity(raw) {
    const s = (raw || '').toUpperCase();
    if (!s || s === '--' || /OPEN|OTWART|NONE|BRAK/.test(s) && !/WPA/.test(s))
      return { label: 'Otwarta', level: 0 };
    if (/WEP/.test(s)) return { label: 'WEP', level: 0 };
    if (/WPA3|SAE/.test(s)) return { label: /WPA2/.test(s) ? 'WPA2/WPA3' : 'WPA3', level: 3 };
    if (/WPA2|RSN/.test(s)) return { label: 'WPA2', level: /TKIP/.test(s) && !/CCMP|AES/.test(s) ? 1 : 2 };
    if (/WPA/.test(s)) return { label: 'WPA', level: 1 };
    return { label: raw, level: 1 };
  }

  function finish(n) {
    if (!n.freq && n.channel) n.freq = channelToFreq(n.channel, n.band);
    if (!n.channel && n.freq) n.channel = freqToChannel(n.freq);
    if (!n.band) n.band = bandOf(n.freq || 0);
    if (n.dbm == null && n.percent != null) n.dbm = pctToDbm(n.percent);
    if (n.percent == null && n.dbm != null) n.percent = dbmToPct(n.dbm);
    const sec = rateSecurity(n.securityRaw);
    n.security = sec.label;
    n.securityLevel = sec.level;
    n.ssid = n.ssid || '(ukryta)';
    n.hidden = n.ssid === '(ukryta)';
    n.standard = n.standard || standardOf(n.radio, n.band);
    n.distance = estimateDistance(n.dbm, n.freq);
    return n;
  }

  /* ---------- standard Wi-Fi z oznaczenia 802.11x ---------- */
  function standardOf(radio, band) {
    const r = (radio || '').toLowerCase();
    if (!r) return '';
    if (/be/.test(r.replace(/802\.11/g, ''))) return 'Wi-Fi 7';
    if (/ax|wi-?fi ?6/.test(r)) return band === '6 GHz' ? 'Wi-Fi 6E' : 'Wi-Fi 6';
    if (/ac|wi-?fi ?5/.test(r)) return 'Wi-Fi 5';
    if (/\bn\b|802\.11n|wi-?fi ?4/.test(r)) return 'Wi-Fi 4';
    if (/[abg]/.test(r)) return '802.11' + r.replace(/802\.11/g, '').replace(/[^abg/]/g, '');
    return '';
  }
  /* przybliżona odległość (swobodna propagacja) — tylko szacunek, ściany tłumią sygnał */
  function estimateDistance(dbm, freq) {
    if (dbm == null || !freq) return null;
    const d = Math.pow(10, (27.55 - 20 * Math.log10(freq) + Math.abs(dbm)) / 20);
    return d < 1 ? 1 : Math.round(d);
  }

  /* ---------- producent z adresu BSSID (tabela IEEE, plik oui.js / oui.txt) ---------- */
  let OUI = null;
  function setOui(text) {
    OUI = new Map();
    for (const line of String(text || '').split('\n')) {
      const i = line.indexOf(';');
      if (i === 6) OUI.set(line.slice(0, 6), line.slice(7).trim());
    }
  }
  function ouiReady() { return !!OUI && OUI.size > 0; }
  function vendorOf(bssid) {
    if (!OUI) return '';
    const hex = (bssid || '').replace(/[^0-9a-f]/gi, '').toUpperCase();
    if (hex.length < 6) return '';
    let v = OUI.get(hex.slice(0, 6));
    if (!v) { // adres administrowany lokalnie (wirtualna sieć routera): wyzeruj bit lokalny
      const first = parseInt(hex.slice(0, 2), 16);
      if (first & 2) v = OUI.get(((first & ~2).toString(16).padStart(2, '0') + hex.slice(2, 6)).toUpperCase());
    }
    return v || '';
  }
  const apKey = (bssid) => (bssid || '').toLowerCase().split(':').slice(1).join(':');

  /* dopisuje producenta, grupę (ten sam router) i domysł nazwy ukrytej sieci */
  function annotate(nets) {
    const bySsid = new Map();
    for (const n of nets) if (!n.hidden) { const k = apKey(n.bssid); if (!bySsid.has(k)) bySsid.set(k, n); }
    for (const n of nets) {
      n.ap = apKey(n.bssid);
      const sib = bySsid.get(n.ap);
      n.vendor = vendorOf(n.bssid) || (sib && sib !== n ? vendorOf(sib.bssid) : '');
      n.ssidGuess = n.hidden && sib ? sib.ssid : '';
      if (!n.standard && sib && sib !== n && sib.standard && sib.band === n.band) n.standard = sib.standard;
    }
    return nets;
  }

  /* ---------- Windows: netsh wlan show networks mode=bssid (PL + EN) ---------- */
  function parseNetsh(text) {
    const out = [];
    let ssid = '', auth = '', enc = '', cur = null;
    const push = () => { if (cur) { cur.securityRaw = (auth + ' ' + enc).trim(); out.push(finish(cur)); cur = null; } };
    for (const line of text.split(/\r?\n/)) {
      let m;
      if ((m = line.match(/^\s*SSID\s+\d+\s*:\s*(.*)$/i))) { push(); ssid = m[1].trim(); auth = enc = ''; continue; }
      if ((m = line.match(/^\s*(?:Authentication|Uwierzytelnianie)\s*:\s*(.*)$/i))) { auth = m[1].trim(); continue; }
      if ((m = line.match(/^\s*(?:Encryption|Szyfrowanie)\s*:\s*(.*)$/i))) { enc = m[1].trim(); continue; }
      if ((m = line.match(/^\s*BSSID\s+\d+\s*:\s*([0-9a-f:]{17})/i))) { push(); cur = { ssid, bssid: m[1].toLowerCase() }; continue; }
      if (!cur) continue;
      if ((m = line.match(/^\s*[^:]+:\s*(\d{1,3})\s*%/))) cur.percent = +m[1];
      else if ((m = line.match(/^\s*(?:Channel|Kanał|Kanal)\s*:\s*(\d+)/i))) cur.channel = +m[1];
      else if ((m = line.match(/^\s*(?:Band|Pasmo)\s*:\s*([\d.,]+)\s*GHz/i))) cur.band = m[1].replace(',', '.') + ' GHz';
      else if ((m = line.match(/^\s*(?:Radio type|Typ radia)\s*:\s*(.*)$/i))) cur.radio = m[1].trim();
    }
    push();
    return out;
  }

  /* ---------- Linux: nmcli -t -f SSID,BSSID,CHAN,FREQ,SIGNAL,SECURITY dev wifi list ---------- */
  function splitNmcli(line) {
    const parts = []; let cur = '';
    for (let i = 0; i < line.length; i++) {
      const c = line[i];
      if (c === '\\' && i + 1 < line.length) { cur += line[++i]; }
      else if (c === ':') { parts.push(cur); cur = ''; }
      else cur += c;
    }
    parts.push(cur);
    return parts;
  }
  function parseNmcli(text) {
    const out = [];
    for (const line of text.split(/\r?\n/)) {
      if (!line.trim()) continue;
      const [ssid, bssid, chan, freq, signal, security, active, bandwidth, rate] = splitNmcli(line);
      if (!bssid || !/^[0-9a-f:]{17}$/i.test(bssid)) continue;
      out.push(finish({
        ssid, bssid: bssid.toLowerCase(), channel: +chan || 0,
        freq: parseInt(freq, 10) || 0, percent: +signal, securityRaw: security,
        width: parseInt(bandwidth, 10) || 0, connected: /^(yes|tak|\*)$/i.test(active || ''),
        rate: parseInt(rate, 10) || 0,
      }));
    }
    return out;
  }

  /* ---------- macOS: airport -s ---------- */
  function parseAirport(text) {
    const out = [];
    for (const line of text.split(/\r?\n/)) {
      const m = line.match(/^\s*(.*?)\s+([0-9a-f]{1,2}(?::[0-9a-f]{1,2}){5})\s+(-\d+)\s+(\d+)(?:,[+-]\d+)?\s+\S+\s+\S+\s+(.*)$/i);
      if (!m) continue;
      out.push(finish({
        ssid: m[1], bssid: m[2].toLowerCase(), dbm: +m[3], channel: +m[4],
        band: +m[4] > 14 ? '5 GHz' : '2.4 GHz', securityRaw: m[5],
      }));
    }
    return out;
  }

  /* ---------- aktualne połączenie: netsh wlan show interfaces (PL + EN) ---------- */
  function parseNetshInterfaces(text) {
    const c = {}; let m;
    const get = (re) => { const r = text.match(re); return r ? r[1].trim() : ''; };
    if (!/^\s*(?:State|Stan)\s*:\s*(?:connected|po[łl][ąa]czono)/im.test(text)) return null;
    c.ssid = get(/^\s*SSID\s*:\s*(.*)$/im);
    c.bssid = get(/^\s*BSSID\s*:\s*([0-9a-f:]{17})/im).toLowerCase();
    c.radio = get(/^\s*(?:Radio type|Typ radia)\s*:\s*(.*)$/im);
    c.channel = +get(/^\s*(?:Channel|Kana[łl])\s*:\s*(\d+)/im) || 0;
    c.rate = Math.round(+get(/^\s*(?:Receive rate|Szybko[śs][ćc] odbioru)[^:]*:\s*([\d.,]+)/im).replace(',', '.')) || 0;
    c.percent = +get(/^\s*(?:Signal|Sygna[łl])\s*:\s*(\d+)\s*%/im) || null;
    return c.ssid || c.bssid ? c : null;
  }
  function parseAirportInfo(text) {
    const g = (k) => { const m = text.match(new RegExp('^\\s*' + k + '\\s*:\\s*(.*)$', 'im')); return m ? m[1].trim() : ''; };
    const ssid = g('SSID'); if (!ssid) return null;
    return { ssid, bssid: g('BSSID').toLowerCase(), channel: parseInt(g('channel'), 10) || 0, rate: parseInt(g('lastTxRate'), 10) || 0, dbm: parseInt(g('agrCtlRSSI'), 10) || null };
  }
  /* oznacza w liście sieć, z którą jest połączone urządzenie */
  function markConnected(nets, conn) {
    for (const n of nets) n.connected = !!n.connected;
    if (!conn) return nets;
    let hit = conn.bssid ? nets.find((n) => n.bssid === conn.bssid) : null;
    if (!hit && conn.ssid) {
      const cand = nets.filter((n) => n.ssid === conn.ssid && (!conn.channel || n.channel === conn.channel));
      hit = cand.sort((a, b) => b.dbm - a.dbm)[0];
    }
    if (hit) { hit.connected = true; if (conn.rate && !hit.rate) hit.rate = conn.rate; }
    return nets;
  }

  /* ---------- automatyczne rozpoznanie wklejonego tekstu / JSON ---------- */
  function parseAny(text) {
    const t = text.trim();
    if (!t) return [];
    if (t[0] === '[' || t[0] === '{') {
      try {
        const j = JSON.parse(t);
        const arr = Array.isArray(j) ? j : j.networks || [];
        return arr.map((n) => finish({
          ssid: n.ssid, bssid: (n.bssid || '').toLowerCase(), dbm: n.dbm, percent: n.percent,
          channel: n.channel, freq: n.freq, band: n.band, radio: n.radio, width: n.width, standard: n.standard, connected: !!n.connected,
          securityRaw: n.securityRaw || n.security,
        }));
      } catch (e) { /* spadamy do trybu tekstowego */ }
    }
    if (/^\s*SSID\s+\d+\s*:/im.test(t)) return parseNetsh(t);
    if (/^\s*BSSID\s+RSSI/im.test(t) || /^\s*SSID\s+BSSID\s+RSSI/im.test(t)) return parseAirport(t);
    return parseNmcli(t);
  }

  /* ---------- analiza zatłoczenia kanałów ---------- */
  function congestion(nets, band) {
    const list = nets.filter((n) => n.band === band);
    const res = {};
    const chans = band === '2.4 GHz' ? range(1, 13) : [...new Set(list.map((n) => n.channel))].sort((a, b) => a - b);
    for (const ch of chans) res[ch] = 0;
    for (const n of list) {
      const w = Math.pow(10, (n.dbm + 100) / 20); // moc względna
      for (const ch of chans) {
        let overlap;
        if (band === '2.4 GHz') { const d = Math.abs(ch - n.channel); overlap = d >= 5 ? 0 : 1 - d / 5; }
        else overlap = ch === n.channel ? 1 : 0;
        res[ch] += overlap * w;
      }
    }
    return res;
  }
  /* numer bloku kanałów 20 MHz, w który wchodzi kanał przy danej szerokości (5/6 GHz) */
  function blockOf(ch, width) {
    const step = Math.max(1, (width || 20) / 20) * 4;
    const base = ch >= 149 ? 149 : ch >= 100 ? 100 : ch >= 36 && ch < 100 ? 36 : 1;
    return base + Math.floor((ch - base) / step) * step;
  }
  /* Obciążenie każdego kanału: 0–100 % i ocena. To szacunek z mocy i liczby nakładających się sieci. */
  function channelLoads(nets, band) {
    const list = nets.filter((n) => n.band === band && n.channel);
    let chans;
    if (band === '2.4 GHz') chans = range(1, 13);
    else if (band === '5 GHz') chans = [36, 40, 44, 48, 52, 56, 60, 64, 100, 104, 108, 112, 116, 120, 124, 128, 132, 136, 140, 144, 149, 153, 157, 161, 165];
    else chans = range(1, 233).filter((x) => (x - 1) % 4 === 0);
    const present = new Set(list.map((n) => n.channel));
    chans = [...new Set(chans.concat([...present]))].sort((a, b) => a - b);
    const res = chans.map((ch) => {
      let sum = 0, count = 0;
      for (const n of list) {
        const pressure = Math.max(0, Math.min(1, (n.dbm + 95) / 50));
        const wide = (n.width || 20) / 20;
        let ov;
        if (band === '2.4 GHz') { const d = Math.abs(ch - n.channel); ov = d >= 4 + (wide > 1 ? 2 : 0) ? 0 : 1 - d / (5 + (wide > 1 ? 2 : 0)); }
        else ov = blockOf(ch, n.width) === blockOf(n.channel, n.width) ? 1 : 0;
        if (ov > 0 && pressure > 0) { sum += ov * pressure; count++; }
      }
      const load = Math.round(100 * (1 - Math.exp(-sum / 1.2)));
      return { channel: ch, load, networks: count, status: load < 25 ? 'free' : load < 55 ? 'busy' : 'overloaded' };
    });
    return res;
  }
  function bestChannel(nets, band) {
    let cand = channelLoads(nets, band);
    if (band === '2.4 GHz') cand = cand.filter((x) => [1, 6, 11].includes(x.channel));
    if (band === '5 GHz') { const nd = cand.filter((x) => [36, 40, 44, 48, 149, 153, 157, 161].includes(x.channel)); if (nd.length) cand = nd; }
    if (!cand.length) return null;
    cand.sort((a, b) => a.load - b.load || a.networks - b.networks || a.channel - b.channel);
    return cand[0].channel;
  }
  function range(a, b) { const r = []; for (let i = a; i <= b; i++) r.push(i); return r; }

  function toCSV(nets) {
    const head = ['SSID', 'BSSID', 'Producent', 'dBm', 'Sygnał %', 'Kanał', 'Szerokość MHz', 'Pasmo', 'Zabezpieczenia', 'Standard', 'Odległość m (szac.)'];
    const esc = (v) => '"' + String(v == null ? '' : v).replace(/"/g, '""') + '"';
    return [head.map(esc).join(',')].concat(
      nets.map((n) => [n.ssid, n.bssid, n.vendor, n.dbm, n.percent, n.channel, n.width, n.band, n.security, n.standard || n.radio, n.distance].map(esc).join(','))
    ).join('\n');
  }

  return { parseNetsh, parseNmcli, parseAirport, parseAny, parseNetshInterfaces, parseAirportInfo, markConnected, annotate, setOui, ouiReady, vendorOf, standardOf, estimateDistance, congestion, channelLoads, bestChannel, toCSV, freqToChannel, pctToDbm, dbmToPct };
});
