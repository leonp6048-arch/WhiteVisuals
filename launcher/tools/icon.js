/* Rendert das App-Symbol (tools/icon.html) in allen Größen und baut build/icon.ico (für Installer, Programm und Verknüpfungen):
   ./node_modules/electron/dist/electron.exe tools/icon.js */
'use strict';
const { app, BrowserWindow } = require('electron');
const fs = require('node:fs');
const path = require('node:path');

const SIZES = [16, 20, 24, 32, 40, 48, 64, 96, 128, 256];

/* ICO mit eingebetteten PNGs (Windows Vista und neuer): jede Größe einzeln gezeichnet, nicht verkleinert */
function ico(images) {
  const head = Buffer.alloc(6 + 16 * images.length);
  head.writeUInt16LE(0, 0);
  head.writeUInt16LE(1, 2);
  head.writeUInt16LE(images.length, 4);
  let offset = head.length;
  images.forEach(({ size, png }, i) => {
    const at = 6 + 16 * i;
    head.writeUInt8(size >= 256 ? 0 : size, at);
    head.writeUInt8(size >= 256 ? 0 : size, at + 1);
    head.writeUInt16LE(1, at + 4); // Farbebenen
    head.writeUInt16LE(32, at + 6); // Bit je Pixel
    head.writeUInt32LE(png.length, at + 8);
    head.writeUInt32LE(offset, at + 12);
    offset += png.length;
  });
  return Buffer.concat([head, ...images.map((image) => image.png)]);
}

app.whenReady().then(async () => {
  const win = new BrowserWindow({ show: false, width: 300, height: 300, webPreferences: { offscreen: true } });
  await win.loadFile(path.join(__dirname, 'icon.html'));
  const render = async (size) => Buffer.from((await win.webContents.executeJavaScript(`window.render(${size})`)).split(',')[1], 'base64');
  const images = [];
  for (const size of SIZES) images.push({ size, png: await render(size) });
  const build = path.join(__dirname, '..', 'build');
  fs.writeFileSync(path.join(build, 'icon.ico'), ico(images));
  fs.writeFileSync(path.join(build, 'icon-1024.png'), await render(1024));
  fs.writeFileSync(path.join(build, 'icon-256.png'), images.at(-1).png);
  console.log('ok', SIZES.join(' '), '+ 1024');
  app.quit();
});
