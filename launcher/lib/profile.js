/* Profil: Bild, Banner und Skin liegen in der Instanz (whitevisuals/…); der Mod zeigt Bild (Avatar.java) und Skin (Skins.java) sofort an. */
'use strict';
const fs = require('node:fs');
const path = require('node:path');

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

module.exports = { read, put, model, isSkin, crop };
