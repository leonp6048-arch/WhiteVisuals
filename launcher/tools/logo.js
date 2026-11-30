/* Zeichnet das Logo (tools/logo.html) in Electron und speichert es als PNG:
   ./node_modules/electron/dist/electron.exe tools/logo.js  → build/logo-2048.png */
'use strict';
const { app, BrowserWindow } = require('electron');
const fs = require('node:fs');
const path = require('node:path');

app.whenReady().then(async () => {
  const win = new BrowserWindow({ show: false, width: 400, height: 400 });
  await win.loadFile(path.join(__dirname, 'logo.html'));
  const url = await win.webContents.executeJavaScript('window.done');
  const out = path.join(__dirname, '..', 'build', 'logo-2048.png');
  fs.writeFileSync(out, Buffer.from(url.split(',')[1], 'base64'));
  console.log('ok', out);
  app.quit();
});
