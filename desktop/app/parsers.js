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
    return n;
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
      const [ssid, bssid, chan, freq, signal, security] = splitNmcli(line);
      if (!bssid || !/^[0-9a-f:]{17}$/i.test(bssid)) continue;
      out.push(finish({
        ssid, bssid: bssid.toLowerCase(), channel: +chan || 0,
        freq: parseInt(freq, 10) || 0, percent: +signal, securityRaw: security,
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
          channel: n.channel, freq: n.freq, band: n.band, radio: n.radio,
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
  function bestChannel(nets, band) {
    const c = congestion(nets, band);
    let cand = Object.keys(c).map(Number);
    if (band === '2.4 GHz') cand = cand.filter((x) => [1, 6, 11].includes(x));
    if (!cand.length) return null;
    cand.sort((a, b) => c[a] - c[b]);
    return cand[0];
  }
  function range(a, b) { const r = []; for (let i = a; i <= b; i++) r.push(i); return r; }

  function toCSV(nets) {
    const head = ['SSID', 'BSSID', 'dBm', 'Sygnał %', 'Kanał', 'Pasmo', 'Zabezpieczenia', 'Standard'];
    const esc = (v) => '"' + String(v == null ? '' : v).replace(/"/g, '""') + '"';
    return [head.map(esc).join(',')].concat(
      nets.map((n) => [n.ssid, n.bssid, n.dbm, n.percent, n.channel, n.band, n.security, n.radio].map(esc).join(','))
    ).join('\n');
  }

  return { parseNetsh, parseNmcli, parseAirport, parseAny, congestion, bestChannel, toCSV, freqToChannel, pctToDbm, dbmToPct };
});
