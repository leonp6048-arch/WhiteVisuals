/* Updates für Launcher und Mod. Reines Node, damit test/check.js es prüfen kann.
   Ein Verzeichnis (manifest.json) nennt Versionen, Adressen und SHA-256 der Dateien und ist mit Ed25519 unterschrieben.
   Der öffentliche Schlüssel steckt im Launcher: ein gekaperter Server kann so keine fremden Dateien unterschieben.
   Erzeugen: node tools/release.js (siehe dort). Ohne Schlüssel oder Adresse sind Updates aus. */
'use strict';
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');

const MAX_SIZE = 500 * 1024 * 1024;
const VERSION = /^\d{1,4}(\.\d{1,4}){1,3}$/;
const FILE = /^[A-Za-z0-9][A-Za-z0-9._+ -]{0,120}\.(jar|exe)$/;

const failure = (code, detail) => Object.assign(new Error(detail || code), { code });

/* release.json: { server, site, updateUrl, publicKey } */
function readRelease(file) {
  let raw = {};
  try { raw = JSON.parse(fs.readFileSync(file, 'utf8')); } catch { /* ohne Datei: alles aus */ }
  const server = secureUrl(raw.server) ? raw.server.replace(/\/+$/, '') : '';
  const site = secureUrl(raw.site) ? raw.site.replace(/\/+$/, '') : '';
  const updateUrl = secureUrl(raw.updateUrl) ? raw.updateUrl : server ? `${server}/api/updates/manifest` : '';
  const publicKey = typeof raw.publicKey === 'string' && raw.publicKey.includes('PUBLIC KEY') ? raw.publicKey : '';
  // Eigene, bei Microsoft registrierte App für die Kontoverknüpfung (leer = aus)
  const msClientId = typeof raw.msClientId === 'string' && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(raw.msClientId) ? raw.msClientId : '';
  return { server, site, updateUrl, publicKey, msClientId };
}

/* https, oder http auf dem eigenen Rechner zum Testen */
function secureUrl(value) {
  try {
    const url = new URL(value);
    return url.protocol === 'https:' || (url.protocol === 'http:' && ['localhost', '127.0.0.1'].includes(url.hostname));
  } catch {
    return false;
  }
}

/* > 0, wenn a neuer als b ist */
function compare(a, b) {
  const x = String(a).split('.').map(Number);
  const y = String(b).split('.').map(Number);
  for (let i = 0; i < Math.max(x.length, y.length); i++) {
    const d = (x[i] || 0) - (y[i] || 0);
    if (d) return d;
  }
  return 0;
}

const validEntry = (e, kind) => Boolean(e) && FILE.test(e.file) && e.file.endsWith(kind) && secureUrl(e.url)
  && (e.parts === undefined || Array.isArray(e.parts) && e.parts.length > 0 && e.parts.length <= 20 && e.parts.every(secureUrl))
  && /^[0-9a-f]{64}$/.test(e.sha256) && Number.isInteger(e.size) && e.size > 0 && e.size <= MAX_SIZE;

/* Unterschrift prüfen, dann den Inhalt */
function openManifest(text, publicKey) {
  let outer;
  try { outer = JSON.parse(text); } catch { throw failure('manifest'); }
  if (typeof outer?.payload !== 'string' || typeof outer.signature !== 'string') throw failure('manifest');
  let valid = false;
  try {
    valid = crypto.verify(null, Buffer.from(outer.payload, 'utf8'), crypto.createPublicKey(publicKey), Buffer.from(outer.signature, 'base64'));
  } catch { /* kaputter Schlüssel zählt als ungültig */ }
  if (!valid) throw failure('signature');
  const data = JSON.parse(outer.payload);
  const out = {};
  if (data.launcher && VERSION.test(data.launcher.version) && validEntry(data.launcher, '.exe')) out.launcher = data.launcher;
  if (data.mod && VERSION.test(data.mod.version) && /^\d+\.\d+(\.\d+)?$/.test(data.mod.minecraft)
      && validEntry(data.mod.jar, '.jar')) out.mod = data.mod;
  return out;
}

async function fetchManifest(release, fetchImpl = fetch) {
  if (!release.updateUrl || !release.publicKey) throw failure('disabled');
  let text;
  /* Der Server schläft nach Pausen und braucht beim Aufwachen bis zu einer Minute: langes Zeitlimit, ein zweiter Versuch */
  for (let attempt = 0; ; attempt++) {
    try {
      const response = await fetchImpl(release.updateUrl, { signal: AbortSignal.timeout(70000), headers: { 'User-Agent': 'whitevisuals-launcher' } });
      if (response.status === 404) return {};
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      text = await response.text();
      break;
    } catch (error) {
      if (attempt >= 1) throw failure('offline', error.message);
      await new Promise((resolve) => setTimeout(resolve, fetchImpl === fetch ? 4000 : 0));
    }
  }
  if (text.length > 200000) throw failure('manifest');
  return openManifest(text, release.publicKey);
}

const fileHash = (file) => crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
const intact = (file, entry) => {
  try { return fs.statSync(file).size === entry.size && fileHash(file) === entry.sha256; } catch { return false; }
};

/* Laden, Größe und Prüfsumme prüfen, erst dann an den Zielnamen schieben */
async function download(entry, dir, fetchImpl = fetch) {
  const target = path.join(dir, entry.file);
  if (intact(target, entry)) return target;
  fs.mkdirSync(dir, { recursive: true });
  const temp = `${target}.part`;
  const hash = crypto.createHash('sha256');
  let size = 0;
  const out = fs.openSync(temp, 'w');
  try {
    // GitHub nimmt keine Dateien über 100 MB: große liegen dort in Teilen und werden hier zusammengesetzt
    for (const url of entry.parts || [entry.url]) {
      const response = await fetchImpl(url, { signal: AbortSignal.timeout(10 * 60000), headers: { 'User-Agent': 'whitevisuals-launcher' } });
      if (!response.ok) throw failure('offline', `HTTP ${response.status}`);
      for await (const chunk of response.body) {
        size += chunk.length;
        if (size > entry.size) throw failure('checksum');
        hash.update(chunk);
        fs.writeSync(out, chunk);
      }
    }
  } catch (error) {
    fs.closeSync(out);
    fs.rmSync(temp, { force: true });
    throw error.code === 'checksum' ? error : failure('offline', error.message);
  }
  fs.closeSync(out);
  if (size !== entry.size || hash.digest('hex') !== entry.sha256) {
    fs.rmSync(temp, { force: true });
    throw failure('checksum');
  }
  fs.renameSync(temp, target);
  return target;
}

/* Mod laden und merken; ältere Fassungen werden nie übernommen */
async function updateMod(manifest, cache, { current, minecraft }, fetchImpl = fetch) {
  const mod = manifest.mod;
  if (!mod || mod.minecraft !== minecraft || compare(mod.version, current) <= 0) return null;
  const dir = path.join(cache, 'mod', mod.version);
  await download(mod.jar, dir, fetchImpl);
  fs.writeFileSync(path.join(cache, 'mod', 'current.json'), JSON.stringify(mod));
  for (const name of fs.readdirSync(path.join(cache, 'mod'))) {
    if (VERSION.test(name) && name !== mod.version) fs.rmSync(path.join(cache, 'mod', name), { recursive: true, force: true });
  }
  return mod.version;
}

/* Geladene Mod-Datei, wenn sie neuer ist als die mitgelieferte und unverändert */
function cachedMod(cache, { bundled, minecraft }) {
  try {
    const mod = JSON.parse(fs.readFileSync(path.join(cache, 'mod', 'current.json'), 'utf8'));
    const entry = mod.jar;
    if (mod.minecraft !== minecraft || !VERSION.test(mod.version) || !FILE.test(entry.file) || compare(mod.version, bundled) <= 0) return null;
    const file = path.join(cache, 'mod', mod.version, entry.file);
    return intact(file, entry) ? { version: mod.version, file } : null;
  } catch {
    return null;
  }
}

/* Neuer Launcher? Installationsprogramm laden und geprüft bereitlegen; gestartet wird nur auf Knopfdruck */
async function updateLauncher(manifest, cache, current, fetchImpl = fetch) {
  const entry = manifest.launcher;
  if (!entry || compare(entry.version, current) <= 0) return null;
  const file = await download(entry, path.join(cache, 'launcher', entry.version), fetchImpl);
  return { version: entry.version, file, entry };
}

module.exports = { readRelease, secureUrl, compare, openManifest, fetchManifest, download, intact, updateMod, cachedMod, updateLauncher };
