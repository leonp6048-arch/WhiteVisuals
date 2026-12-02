'use strict';
const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('launcher', {
  state: () => ipcRenderer.invoke('state'),
  save: (patch) => ipcRenderer.invoke('save', patch),
  chooseDir: () => ipcRenderer.invoke('chooseDir'),
  open: (folder) => ipcRenderer.invoke('open', folder),
  play: () => ipcRenderer.invoke('play'),
  onProgress: (fn) => ipcRenderer.on('progress', (_event, payload) => fn(payload)),
  offProgress: (fn) => ipcRenderer.off('progress', (_event, payload) => fn(payload)),
  window: (action) => ipcRenderer.send('window', action),
  checkUpdates: () => ipcRenderer.invoke('checkUpdates'),
  installUpdate: () => ipcRenderer.invoke('installUpdate'),
  exportReport: () => ipcRenderer.invoke('exportReport'),
  sendReport: () => ipcRenderer.invoke('sendReport'),
  onChange: (fn) => ipcRenderer.on('changed', () => fn()),
  accounts: {
    get: () => ipcRenderer.invoke('accounts.get'),
    set: (accounts) => ipcRenderer.invoke('accounts.set', accounts),
    add: (account) => ipcRenderer.invoke('accounts.add', account),
    delete: (accountName) => ipcRenderer.invoke('accounts.delete', accountName)
  }
});
