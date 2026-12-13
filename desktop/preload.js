const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('paker', { scan: () => ipcRenderer.invoke('scan') });
