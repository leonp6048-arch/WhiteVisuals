'use strict';
const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('launcher', {
  state: () => ipcRenderer.invoke('state'),
  save: (patch) => ipcRenderer.invoke('save', patch),
  chooseDir: () => ipcRenderer.invoke('chooseDir'),
  open: (folder) => ipcRenderer.invoke('open', folder),
  play: () => ipcRenderer.invoke('play'),
  window: (action) => ipcRenderer.send('window', action),
  checkUpdates: () => ipcRenderer.invoke('checkUpdates'),
  installUpdate: () => ipcRenderer.invoke('installUpdate'),
  exportReport: () => ipcRenderer.invoke('exportReport'),
  sendReport: () => ipcRenderer.invoke('sendReport'),
  onChange: (fn) => ipcRenderer.on('changed', () => fn()),
  login: (login, password) => ipcRenderer.invoke('login', login, password),
  register: (name, password, terms) => ipcRenderer.invoke('register', name, password, terms),
  deleteAccount: (password) => ipcRenderer.invoke('deleteAccount', password),
  logout: () => ipcRenderer.invoke('logout'),
  refreshAccount: () => ipcRenderer.invoke('refreshAccount'),
  website: (hash) => ipcRenderer.invoke('website', hash),
  friends: (action, value) => ipcRenderer.invoke('friends', action, value),
  mods: (action, value) => ipcRenderer.invoke('mods', action, value),
  unlink: (uuid) => ipcRenderer.invoke('unlink', uuid),
  msStart: () => ipcRenderer.invoke('msStart'),
  msCancel: () => ipcRenderer.invoke('msCancel'),
  onMsResult: (fn) => ipcRenderer.on('ms-result', (event, result) => fn(result)),
  onProgress: (fn) => ipcRenderer.on('progress', (event, percent) => fn(percent)),
});
