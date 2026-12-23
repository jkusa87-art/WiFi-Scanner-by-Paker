const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('paker', { scan: () => ipcRenderer.invoke('scan') });
contextBridge.exposeInMainWorld('pakerFolder', (a) => ipcRenderer.invoke('paker-folder', a));
