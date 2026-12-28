const { app, BrowserWindow, ipcMain, Menu, shell, session } = require('electron');
require('./menu-pol.js'); // Wklej pod prawym przyciskiem
const path = require('path');
const saveDir = require('./paker-folder')('Skaner Wi-Fi', 'Wi-Fi Scanner'); // Pulpit/Paker/<nazwa>, do zmiany w ustawieniach
const { scan } = require('./scanner');
const { isAppPage, allowedExternal } = require('./security');
const index = path.join(__dirname, 'app', 'index.html');
let win;
function createWindow() {
  win = new BrowserWindow({
    width: 1180, height: 760, minWidth: 760, minHeight: 520, backgroundColor: '#0f1420',
    title: 'WiFi Scanner by Paker', icon: path.join(__dirname, 'icon.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true, webSecurity: true },
  });
  const wc = win.webContents;
  wc.on('will-navigate', (event, url) => { if (!isAppPage(url, index)) event.preventDefault(); });
  wc.on('will-redirect', (event, url) => { if (!isAppPage(url, index)) event.preventDefault(); });
  wc.setWindowOpenHandler(({ url }) => {
    if (allowedExternal(url)) void shell.openExternal(url).catch(() => {});
    return { action: 'deny' };
  });
  win.loadFile(index);
}
Menu.setApplicationMenu(null);
ipcMain.handle('scan', (event) => {
  if (!win || win.isDestroyed() || event.sender !== win.webContents || event.senderFrame !== win.webContents.mainFrame || !isAppPage(event.senderFrame.url, index)) throw new Error('Untrusted scan origin');
  return scan();
});
app.whenReady().then(() => {
  saveDir.downloads(session.defaultSession);
  session.defaultSession.setPermissionRequestHandler((_wc, _permission, callback) => callback(false));
  session.defaultSession.setPermissionCheckHandler(() => false);
  createWindow();
});
app.on('window-all-closed', () => app.quit());
