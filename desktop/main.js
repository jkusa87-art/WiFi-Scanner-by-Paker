const { app, BrowserWindow, ipcMain, Menu, shell } = require('electron');
const path = require('path');
const { scan } = require('./scanner');

function createWindow() {
  const win = new BrowserWindow({
    width: 1180, height: 760, minWidth: 760, minHeight: 520, backgroundColor: '#0f1420',
    title: 'WiFi Scanner by Paker', icon: path.join(__dirname, 'icon.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true },
  });
  win.loadFile(path.join(__dirname, 'app', 'index.html'));
  win.webContents.setWindowOpenHandler(({ url }) => { shell.openExternal(url); return { action: 'deny' }; });
}
Menu.setApplicationMenu(null);
ipcMain.handle('scan', () => scan());
app.whenReady().then(createWindow);
app.on('window-all-closed', () => app.quit());
