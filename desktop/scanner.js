const path = require('node:path');
const { execFile } = require('child_process');
const P = require('./app/parsers.js');

const run = (cmd, args) => new Promise((res) =>
  execFile(cmd, args, { env: process.platform === 'linux' ? { ...process.env, LC_ALL: 'C' } : process.env, timeout: 25000, windowsHide: true, maxBuffer: 4 * 1024 * 1024, encoding: 'utf8' },
    (err, stdout, stderr) => res({ err, stdout: stdout || '', stderr: stderr || '' })));

// Windows zwraca z netsh listę z pamięci podręcznej; odświeża ją dopiero po skanie.
// Zlecamy więc skan przez WlanScan (wlanapi.dll) i chwilę czekamy na wyniki.
const WLAN_SCAN_PS = `
Add-Type -TypeDefinition @"
using System; using System.Runtime.InteropServices;
public class PakerWlan {
  [DllImport("wlanapi.dll")] static extern int WlanOpenHandle(uint v, IntPtr r, out uint neg, out IntPtr h);
  [DllImport("wlanapi.dll")] static extern int WlanCloseHandle(IntPtr h, IntPtr r);
  [DllImport("wlanapi.dll")] static extern int WlanEnumInterfaces(IntPtr h, IntPtr r, out IntPtr list);
  [DllImport("wlanapi.dll")] static extern int WlanScan(IntPtr h, ref Guid g, IntPtr ssid, IntPtr ie, IntPtr res);
  [DllImport("wlanapi.dll")] static extern void WlanFreeMemory(IntPtr p);
  public static void Scan() {
    uint n; IntPtr h;
    if (WlanOpenHandle(2, IntPtr.Zero, out n, out h) != 0) return;
    IntPtr l;
    if (WlanEnumInterfaces(h, IntPtr.Zero, out l) == 0) {
      int c = Marshal.ReadInt32(l);
      for (int i = 0; i < c; i++) {
        byte[] b = new byte[16];
        Marshal.Copy(new IntPtr(l.ToInt64() + 8 + i * 532), b, 0, 16);
        Guid g = new Guid(b);
        WlanScan(h, ref g, IntPtr.Zero, IntPtr.Zero, IntPtr.Zero);
      }
      WlanFreeMemory(l);
    }
    WlanCloseHandle(h, IntPtr.Zero);
  }
}
"@
[PakerWlan]::Scan()
`;
let lastTrigger = 0;
async function triggerWinScan() {
  if (Date.now() - lastTrigger < 6000) return;
  lastTrigger = Date.now();
  const enc = Buffer.from(WLAN_SCAN_PS, 'utf16le').toString('base64');
  await run(path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'WindowsPowerShell', 'v1.0', 'powershell.exe'), ['-NoProfile', '-NonInteractive', '-EncodedCommand', enc]);
  await new Promise((r) => setTimeout(r, 3500)); // skan wszystkich kanałów trwa kilka sekund
}

async function scanOnce() {
  if (process.platform === 'win32') {
    await triggerWinScan();
    const r = await run('cmd.exe', ['/d', '/c', 'chcp 65001>nul && netsh wlan show networks mode=bssid']);
    const nets = P.parseNetsh(r.stdout);
    if (nets.length) {
      const ci = await run('cmd.exe', ['/d', '/c', 'chcp 65001>nul && netsh wlan show interfaces']);
      return { networks: nets, connection: P.parseNetshInterfaces(ci.stdout) };
    }
    if (/location|lokalizac/i.test(r.stdout)) return { error: 'Windows blokuje skanowanie bez dostępu do lokalizacji. Włącz: Ustawienia → Prywatność i zabezpieczenia → Lokalizacja (oraz zezwól aplikacjom klasycznym).' };
    if (/not running|nie jest uruchomiona|no wireless interface|brak interfejs/i.test(r.stdout + r.stderr)) return { error: 'Nie znaleziono karty Wi-Fi lub usługa WLAN AutoConfig jest wyłączona.' };
    return { error: 'Nie znaleziono sieci. ' + (r.stderr || r.stdout).trim().slice(0, 200) };
  }
  if (process.platform === 'linux') {
    const args = (fields) => ['-t', '-f', fields, 'dev', 'wifi', 'list', '--rescan', 'yes'];
    // starsze wersje nmcli nie znają pól BANDWIDTH/RATE — wtedy próbujemy krótszej listy
    let r = await run('nmcli', args('SSID,BSSID,CHAN,FREQ,SIGNAL,SECURITY,ACTIVE,BANDWIDTH,RATE'));
    if (r.err && /field|invalid/i.test(r.stderr)) r = await run('nmcli', args('SSID,BSSID,CHAN,FREQ,SIGNAL,SECURITY,ACTIVE'));
    if (r.err && /field|invalid/i.test(r.stderr)) r = await run('nmcli', args('SSID,BSSID,CHAN,FREQ,SIGNAL,SECURITY'));
    if (r.err && !r.stdout) return { error: 'Wymagany jest NetworkManager (nmcli). ' + r.stderr.trim().slice(0, 200) };
    return { networks: P.parseNmcli(r.stdout) };
  }
  if (process.platform === 'darwin') {
    const air = '/System/Library/PrivateFrameworks/Apple80211.framework/Versions/Current/Resources/airport';
    const r = await run(air, ['-s']);
    const nets = P.parseAirport(r.stdout);
    if (nets.length) {
      const ci = await run(air, ['-I']);
      return { networks: nets, connection: P.parseAirportInfo(ci.stdout) };
    }
    return { error: 'Nowsze wersje macOS usunęły narzędzie skanowania. Użyj wersji na Androida albo strony z wklejonym wynikiem.' };
  }
  return { error: 'Nieobsługiwany system.' };
}
// Single-flight + short cooldown even if a renderer or button requests repeatedly.
let inFlight, recent, finished = 0;
function scan() {
  if (inFlight) return inFlight;
  if (recent && Date.now() - finished < 6000) return Promise.resolve({ ...recent, cached: true });
  inFlight = scanOnce().then(r => { recent = { ...r, measuredAt: Date.now() }; finished = Date.now(); return recent; }).finally(() => { inFlight = null; });
  return inFlight;
}
module.exports = { scan };
