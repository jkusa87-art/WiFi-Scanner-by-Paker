const { execFile } = require('child_process');
const P = require('./app/parsers.js');

const run = (cmd, args) => new Promise((res) =>
  execFile(cmd, args, { timeout: 25000, windowsHide: true, maxBuffer: 4 * 1024 * 1024, encoding: 'utf8' },
    (err, stdout, stderr) => res({ err, stdout: stdout || '', stderr: stderr || '' })));

async function scan() {
  if (process.platform === 'win32') {
    const r = await run('cmd.exe', ['/d', '/c', 'chcp 65001>nul && netsh wlan show networks mode=bssid']);
    const nets = P.parseNetsh(r.stdout);
    if (nets.length) return { networks: nets };
    if (/location|lokalizac/i.test(r.stdout)) return { error: 'Windows blokuje skanowanie bez dostępu do lokalizacji. Włącz: Ustawienia → Prywatność i zabezpieczenia → Lokalizacja (oraz zezwól aplikacjom klasycznym).' };
    if (/not running|nie jest uruchomiona|no wireless interface|brak interfejs/i.test(r.stdout + r.stderr)) return { error: 'Nie znaleziono karty Wi-Fi lub usługa WLAN AutoConfig jest wyłączona.' };
    return { error: 'Nie znaleziono sieci. ' + (r.stderr || r.stdout).trim().slice(0, 200) };
  }
  if (process.platform === 'linux') {
    const r = await run('nmcli', ['-t', '-f', 'SSID,BSSID,CHAN,FREQ,SIGNAL,SECURITY', 'dev', 'wifi', 'list', '--rescan', 'yes']);
    if (r.err && !r.stdout) return { error: 'Wymagany jest NetworkManager (nmcli). ' + r.stderr.trim().slice(0, 200) };
    return { networks: P.parseNmcli(r.stdout) };
  }
  if (process.platform === 'darwin') {
    const air = '/System/Library/PrivateFrameworks/Apple80211.framework/Versions/Current/Resources/airport';
    const r = await run(air, ['-s']);
    const nets = P.parseAirport(r.stdout);
    if (nets.length) return { networks: nets };
    return { error: 'Nowsze wersje macOS usunęły narzędzie skanowania. Użyj wersji na Androida albo strony z wklejonym wynikiem.' };
  }
  return { error: 'Nieobsługiwany system.' };
}
module.exports = { scan };
