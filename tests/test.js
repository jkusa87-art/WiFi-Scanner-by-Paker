const assert = require('assert'), fs = require('fs'), P = require('../shared/parsers.js');
const a = P.parseNetsh(fs.readFileSync(__dirname + '/netsh_pl.txt', 'utf8'));
assert.strictEqual(a.length, 4);
assert.deepStrictEqual([a[0].ssid, a[0].channel, a[0].band, a[0].dbm, a[0].security], ['DomowaSiec', 44, '5 GHz', -56, 'WPA2']);
assert.strictEqual(a[1].band, '2.4 GHz'); assert.strictEqual(a[1].freq, 2437);
assert.strictEqual(a[2].security, 'Otwarta'); assert.strictEqual(a[2].securityLevel, 0);
assert.strictEqual(a[3].ssid, '(ukryta)'); assert.strictEqual(a[3].security, 'WPA3');
const b = P.parseNmcli(fs.readFileSync(__dirname + '/nmcli.txt', 'utf8'));
assert.strictEqual(b.length, 3);
assert.strictEqual(b[0].ssid, 'Net:Work'); assert.strictEqual(b[0].bssid, 'aa:bb:cc:dd:ee:10');
assert.strictEqual(b[1].security, 'Otwarta'); assert.strictEqual(b[2].security, 'WPA2/WPA3'); assert.strictEqual(b[2].band, '5 GHz');
const all = a.concat(b);
console.log('congestion 2.4', P.congestion(all, '2.4 GHz'));
console.log('best 2.4:', P.bestChannel(all, '2.4 GHz'), 'best 5:', P.bestChannel(all, '5 GHz'));
const j = P.parseAny(JSON.stringify({ networks: [{ ssid: 'x', bssid: 'AA:BB:CC:DD:EE:99', dbm: -60, channel: 36, freq: 5180, security: 'WPA2' }] }));
assert.strictEqual(j[0].band, '5 GHz'); assert.strictEqual(P.parseAny(fs.readFileSync(__dirname + '/netsh_pl.txt', 'utf8')).length, 4);
assert.ok(P.toCSV(all).includes('DomowaSiec'));
console.log('OK');

// --- 1.1: producent, standard, ukryte sieci, obciążenie, połączenie ---
(function () {
  const P = require('../shared/parsers.js');
  const assert = require('assert');
  P.setOui('088AF1;MERCUSYS\n9C5322;TP-Link\n0C8AF1;Inny');
  assert.strictEqual(P.vendorOf('08:8a:f1:1a:af:53'), 'MERCUSYS');
  assert.strictEqual(P.vendorOf('0e:8a:f1:1a:af:52'), ''); // bit lokalny wyzerowany: 0e -> 0c
  assert.strictEqual(P.standardOf('802.11ax', '5 GHz'), 'Wi-Fi 6');
  assert.strictEqual(P.standardOf('802.11ax', '6 GHz'), 'Wi-Fi 6E');
  assert.strictEqual(P.standardOf('802.11ac', '5 GHz'), 'Wi-Fi 5');
  assert.strictEqual(P.standardOf('802.11n', '2.4 GHz'), 'Wi-Fi 4');
  assert.strictEqual(P.standardOf('802.11be', '5 GHz'), 'Wi-Fi 7');
  const d = P.estimateDistance(-54, 5180); assert(d >= 2 && d <= 3, 'dystans ' + d);
  const nets = P.parseNmcli('Halo:08\\:8A\\:F1\\:1A\\:AF\\:52:6:2437 MHz:90:WPA2:yes:40 MHz:300 Mbit/s\n:0E\\:8A\\:F1\\:1A\\:AF\\:52:6:2437 MHz:80:WPA2:no:20 MHz:130 Mbit/s');
  P.annotate(nets);
  assert.strictEqual(nets[0].connected, true); assert.strictEqual(nets[0].width, 40);
  assert.strictEqual(nets[1].hidden, true); assert.strictEqual(nets[1].ssidGuess, '');
  const loads = P.channelLoads(nets, '2.4 GHz');
  assert(loads.find((x) => x.channel === 6).load > loads.find((x) => x.channel === 1).load);
  assert.strictEqual(P.bestChannel(nets, '2.4 GHz') !== 6, true);
  const ni = P.parseNetshInterfaces('    Stan                   : Połączono\n    SSID                   : Halo\n    BSSID                  : 08:8a:f1:1a:af:53\n    Typ radia              : 802.11ax\n    Kanał                  : 36\n    Szybkość odbioru (Mb/s): 1201\n    Sygnał                 : 95%\n');
  assert.strictEqual(ni.ssid, 'Halo'); assert.strictEqual(ni.channel, 36); assert.strictEqual(ni.rate, 1201);
  assert.strictEqual(P.parseNetshInterfaces('    Stan : Rozłączono\n'), null);
  console.log('OK 1.1');
})();
// 1.1.14 — malformed imports, regional uncertainty and security regressions
{
  const { allowedExternal, isAppPage } = require('../desktop/security');
  const { pathToFileURL } = require('node:url');
  const path = require('node:path');
  assert(allowedExternal('https://jkusa87-art.github.io/'));
  assert(allowedExternal('https://github.com/jkusa87-art/WiFi-Scanner-by-Paker'));
  for (const u of ['file:///C:/Windows/win.ini', 'ms-settings:', 'http://jkusa87-art.github.io/', 'https://jkusa87-art.github.io.evil.example/', 'https://evil@jkusa87-art.github.io/', 'https://github.com/other/repo']) assert(!allowedExternal(u));
  const index = path.join(__dirname, '../desktop/app/index.html');
  assert(isAppPage(pathToFileURL(index).href, index));
  assert(!isAppPage('https://jkusa87-art.github.io/', index));
  const n = (extra) => ({ssid:'Test',bssid:'08:8a:f1:01:02:03',dbm:-50,...extra});
  const parse = (...rows) => P.parseAny(JSON.stringify(rows));
  assert.deepStrictEqual(parse(n({bssid:'\"><img onerror=alert(1)>'})), []);
  assert.deepStrictEqual(parse(n({dbm:'<img>', percent:null})), []);
  assert.strictEqual(parse(n({freq:5975,band:'5 GHz',channel:36}))[0].channel, 5);
  assert.strictEqual(parse(n({freq:5975,band:'5 GHz',channel:36}))[0].band, '6 GHz');
  assert.strictEqual(P.freqToChannel(5935), 2);
  assert.strictEqual(P.freqToChannel(2483), 0);
  assert.strictEqual(P.freqToChannel(7116), 0);
  assert.strictEqual(parse(n({channel:5,radio:'802.11ax'}))[0].band, '');
  assert.strictEqual(parse(n({freq:2412,security:'[OWE]'}))[0].security, 'Enhanced Open (OWE)');
  assert.strictEqual(parse(n({freq:2412,security:'WPA3-SAE CCMP'}))[0].securityLevel, 3);
  assert.strictEqual(parse(n({freq:2412,security:'WEP NONE'}))[0].security, 'WEP');
  assert.strictEqual(parse(n({freq:2412,security:''}))[0].security, '—');
  assert.strictEqual(P.bestChannel([], '5 GHz'), null);
  assert([36,40,44,48].includes(P.bestChannel(parse(n({freq:5745,width:80})), '5 GHz')));
  const six = parse(n({freq:5975,width:80,centerFreq:5985}));
  assert.strictEqual(P.bestChannel(six, '6 GHz'), 5);
  assert(P.channelLoads(six,'6 GHz').find(x=>x.channel===9).load > 0);
  assert.strictEqual(P.vendorOf('0e:8a:f1:1a:af:52'), '');
  assert.strictEqual(parse(n({ssid:'(ukryta)',freq:2412}))[0].hidden, false);
  assert(P.toCSV(parse(n({ssid:' =2+2',freq:2412}))).includes("\"' =2+2\""));
  const fr = 'SSID 1 : Test\n    Authentification : WPA2\n    BSSID 1 : 08:8a:f1:01:02:03\n    Signal : 80%\n    Canal : 6\n    Bande : 2,4 GHz';
  assert.strictEqual(P.parseNetsh(fr)[0].channel, 6);
  {
  const PC = require('../shared/parsers.js');
  assert.strictEqual(PC.centerChannel({ band: '5 GHz', channel: 36, width: 80 }), 42); // 80 MHz na kanale 36 zajmuje 36–48
  assert.strictEqual(PC.centerChannel({ band: '5 GHz', channel: 157, width: 80, centerFreq: 5775 }), 155);
  assert.strictEqual(PC.centerChannel({ band: '5 GHz', channel: 104, width: 40 }), 102);
  assert.strictEqual(PC.centerChannel({ band: '2.4 GHz', channel: 6, width: 20 }), 6);
  assert.strictEqual(PC.centerChannel({ band: '6 GHz', channel: 37, width: 160 }), 47);
}
console.log('OK 1.1.14 — import, OWE, 6 GHz, kanały, linki, CSV');
}
