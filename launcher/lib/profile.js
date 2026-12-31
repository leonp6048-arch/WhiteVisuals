/* Profil: Bild, Banner und Skin liegen in der Instanz (whitevisuals/…); der Mod zeigt Bild (Avatar.java) und Skin (Skins.java) sofort an. */
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

const FILES = ['avatar', 'banner', 'skin'];
const fileOf = (instance, name) => path.join(instance, 'whitevisuals', `${name}.png`);
const modelOf = (instance) => path.join(instance, 'whitevisuals', 'skin-model.txt');

/** Bilder als data:-Adressen (null = keins) und das Modell des Skins */
function read(instance) {
  const profile = { slim: false };
  for (const name of FILES) {
    try { profile[name] = `data:image/png;base64,${fs.readFileSync(fileOf(instance, name)).toString('base64')}`; } catch { profile[name] = null; }
  }
  try { profile.slim = fs.readFileSync(modelOf(instance), 'utf8').trim() === 'slim'; } catch { /* klassisch */ }
  return profile;
}

/** png = null entfernt das Bild */
function put(instance, name, png) {
  if (!FILES.includes(name)) throw new Error('name');
  const file = fileOf(instance, name);
  if (!png) { fs.rmSync(file, { force: true }); return; }
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(`${file}.new`, png);
  fs.renameSync(`${file}.new`, file); // das laufende Spiel sieht nie ein halbes Bild
}

function model(instance, slim) {
  fs.mkdirSync(path.dirname(modelOf(instance)), { recursive: true });
  fs.writeFileSync(modelOf(instance), slim ? 'slim' : 'classic');
  const skin = fileOf(instance, 'skin'), now = new Date();
  if (fs.existsSync(skin)) fs.utimesSync(skin, now, now); // der Mod liest beides neu, wenn sich das Bild ändert
}

/** PNG mit 64×64 Pixeln */
const isSkin = (bytes) => bytes.length > 24 && bytes.length <= 32768 && bytes.readUInt32BE(0) === 0x89504e47 && bytes.readUInt32BE(16) === 64 && bytes.readUInt32BE(20) === 64;

/** Größter mittiger Ausschnitt im Seitenverhältnis width:height */
function crop(size, width, height) {
  const scale = Math.min(size.width / width, size.height / height);
  const w = Math.max(1, Math.round(width * scale)), h = Math.max(1, Math.round(height * scale));
  return { x: Math.floor((size.width - w) / 2), y: Math.floor((size.height - h) / 2), width: w, height: h };
}

/* Eine Datei aus einem ZIP/JAR lesen, ohne das ganze Archiv zu laden; null = nicht enthalten */
function fromJar(file, name) {
  const fd = fs.openSync(file, 'r');
  try {
    const at = (start, length) => { const bytes = Buffer.alloc(length); return bytes.subarray(0, fs.readSync(fd, bytes, 0, length, start)); };
    const { size } = fs.fstatSync(fd), tail = at(Math.max(0, size - 65557), Math.min(size, 65557));
    const end = tail.lastIndexOf('PK\x05\x06', undefined, 'latin1');
    if (end < 0) return null;
    const list = at(tail.readUInt32LE(end + 16), tail.readUInt32LE(end + 12));
    for (let p = 0; p + 46 <= list.length && list.readUInt32LE(p) === 0x02014b50; p += 46 + list.readUInt16LE(p + 28) + list.readUInt16LE(p + 30) + list.readUInt16LE(p + 32)) {
      if (list.toString('utf8', p + 46, p + 46 + list.readUInt16LE(p + 28)) !== name) continue;
      const local = list.readUInt32LE(p + 42), head = at(local, 30);
      const data = at(local + 30 + head.readUInt16LE(26) + head.readUInt16LE(28), list.readUInt32LE(p + 20));
      return list.readUInt16LE(p + 10) ? zlib.inflateRawSync(data, { maxOutputLength: 1 << 20 }) : data;
    }
    return null;
  } finally { fs.closeSync(fd); }
}

/** Der originale Steve als data:-Adresse, aus einem Minecraft auf diesem Rechner: die Textur gehört Mojang und liegt deshalb nicht im Launcher */
let found = null;
function steve(gameDirs) {
  for (const root of new Set(gameDirs.map((dir) => path.join(dir, 'versions')))) {
    let names = [];
    if (!found) try { names = fs.readdirSync(root); } catch { /* noch kein Minecraft */ }
    for (const name of names) {
      try {
        const png = fromJar(path.join(root, name, `${name}.jar`), 'assets/minecraft/textures/entity/player/wide/steve.png');
        if (png && isSkin(png)) { found = `data:image/png;base64,${png.toString('base64')}`; break; }
      } catch { /* kein Spiel in diesem Ordner */ }
    }
  }
  return found;
}

module.exports = { steve, read, put, model, isSkin, crop };
