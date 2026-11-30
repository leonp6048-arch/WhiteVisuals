/* Protokolle und Absturzberichte einsammeln, Zugangsdaten und Persönliches entfernen, als ZIP packen. Reines Node. */
'use strict';
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const zlib = require('node:zlib');

const PER_FILE = 400 * 1024; // je Datei nur das Ende
const MAX_ZIP = 3 * 1024 * 1024;

const escape = (text) => text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

/* Reihenfolge zählt: erst Bekanntes (Token, Name), dann Allgemeines */
function redact(text, { home = os.homedir(), user = os.userInfo().username, names = [] } = {}) {
  let out = String(text);
  const players = new Set(names.filter(Boolean));
  for (const match of out.matchAll(/Setting user: ([A-Za-z0-9_]{3,16})/g)) players.add(match[1]);
  const rules = [
    [/(--(?:accessToken|session|uuid|username|xuid|clientId|userProperties)[ =,]+)[^\s,\]]+/gi, '$1<entfernt>'],
    [/eyJ[A-Za-z0-9_-]{6,}\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+/g, '<token>'],
    [/(Session ID is )[^\s)\]]+/gi, '$1<entfernt>'],
    [/\btoken:[A-Za-z0-9._-]{8,}(:[0-9a-fA-F-]+)?/g, 'token:<entfernt>'],
    [/((?:access_?token|refresh_?token|session_?id|client_?secret|password|passwort|authorization|api_?key)["']?\s*[:=]\s*(?:Bearer\s+)?["']?)[^\s"',}\]]+/gi, '$1<entfernt>'],
    [/Bearer\s+[A-Za-z0-9._-]{8,}/g, 'Bearer <entfernt>'],
    [/\b[0-9a-f]{32,}\b/gi, '<hex>'],
    [/\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\b/gi, '<uuid>'],
    [/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g, '<email>'],
    [/(Connecting to )[^\s,]+(, \d+)?/g, '$1<server>'],
    [/\b(?!127\.0\.0\.1\b)(?!0\.0\.0\.0\b)(?:(?:25[0-5]|2[0-4]\d|1?\d?\d)\.){3}(?:25[0-5]|2[0-4]\d|1?\d?\d)(?::\d{2,5})?\b(?![.\w-])/g, '<ip>'],
    [/(\[CHAT\] ).*$/gm, '$1<entfernt>'],
  ];
  for (const [pattern, replacement] of rules) out = out.replace(pattern, replacement);
  // Benutzerordner und Benutzername, in beiden Schreibweisen der Trennzeichen
  if (home) for (const form of [home, home.replace(/\\/g, '/'), home.replace(/\\/g, '\\\\')]) out = out.replace(new RegExp(escape(form), 'gi'), '~');
  out = out.replace(/([A-Za-z]:[\\/]+Users[\\/]+)[^\\/\s"']+/g, '$1<benutzer>').replace(/(\/(?:home|Users)\/)[^/\s"']+/g, '$1<benutzer>');
  for (const name of [...players, user]) {
    if (name && name.length >= 3) out = out.replace(new RegExp(`(?<![A-Za-z0-9_])${escape(name)}(?![A-Za-z0-9_])`, 'gi'), '<name>');
  }
  return out;
}

function tail(file, limit = PER_FILE) {
  const size = fs.statSync(file).size;
  const buffer = Buffer.alloc(Math.min(size, limit));
  const handle = fs.openSync(file, 'r');
  try { fs.readSync(handle, buffer, 0, buffer.length, size - buffer.length); } finally { fs.closeSync(handle); }
  return buffer.toString('utf8');
}

const newest = (dir, pattern, count) => {
  try {
    return fs.readdirSync(dir).filter((n) => pattern.test(n)).map((n) => path.join(dir, n))
      .sort((a, b) => fs.statSync(b).mtimeMs - fs.statSync(a).mtimeMs).slice(0, count);
  } catch {
    return [];
  }
};

/* Welche Dateien in den Bericht kommen: [{name, text}] schon bereinigt */
function collect({ instance, launcherLog, system = {}, options }) {
  const sources = [];
  if (launcherLog) sources.push(['launcher.log', launcherLog]);
  sources.push(['latest.log', path.join(instance, 'logs', 'latest.log')]);
  sources.push(['whitevisuals-config.json', path.join(instance, 'whitevisuals', 'config.json')]);
  for (const file of newest(path.join(instance, 'crash-reports'), /\.txt$/, 3)) sources.push([`crash-reports/${path.basename(file)}`, file]);
  for (const file of newest(instance, /^hs_err_pid\d+\.log$/, 1)) sources.push([path.basename(file), file]);
  const files = [];
  for (const [name, file] of sources) {
    try { files.push({ name, text: redact(tail(file), options) }); } catch { /* gibt es nicht */ }
  }
  let mods = [];
  try { mods = fs.readdirSync(path.join(instance, 'mods')); } catch { /* noch keine */ }
  const info = {
    created: new Date().toISOString(), os: `${os.type()} ${os.release()} ${os.arch()}`, cpu: os.cpus()[0]?.model ?? '?',
    memoryGB: Math.round(os.totalmem() / 1024 ** 3), ...system, mods,
  };
  files.unshift({ name: 'system.json', text: redact(JSON.stringify(info, null, 2), options) });
  return files;
}

/* Kleines ZIP (Deflate) ohne Zusatzpakete */
function zip(files, now = new Date()) {
  const time = (now.getHours() << 11) | (now.getMinutes() << 5) | (now.getSeconds() >> 1);
  const date = ((now.getFullYear() - 1980) << 9) | ((now.getMonth() + 1) << 5) | now.getDate();
  const parts = [];
  const central = [];
  let offset = 0;
  for (const file of files) {
    const name = Buffer.from(file.name, 'utf8');
    const data = Buffer.from(file.text, 'utf8');
    const packed = zlib.deflateRawSync(data, { level: 9 });
    const crc = zlib.crc32(data);
    const local = Buffer.alloc(30);
    local.writeUInt32LE(0x04034b50, 0);
    local.writeUInt16LE(20, 4);
    local.writeUInt16LE(0x0800, 6); // Namen in UTF-8
    local.writeUInt16LE(8, 8);
    local.writeUInt16LE(time, 10);
    local.writeUInt16LE(date, 12);
    local.writeUInt32LE(crc, 14);
    local.writeUInt32LE(packed.length, 18);
    local.writeUInt32LE(data.length, 22);
    local.writeUInt16LE(name.length, 26);
    parts.push(local, name, packed);
    const entry = Buffer.alloc(46);
    entry.writeUInt32LE(0x02014b50, 0);
    entry.writeUInt16LE(20, 4);
    local.copy(entry, 6, 4, 30); // gleiche Felder wie im lokalen Kopf
    entry.writeUInt32LE(offset, 42);
    central.push(entry, name);
    offset += local.length + name.length + packed.length;
  }
  const directory = Buffer.concat(central);
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0);
  end.writeUInt16LE(files.length, 8);
  end.writeUInt16LE(files.length, 10);
  end.writeUInt32LE(directory.length, 12);
  end.writeUInt32LE(offset, 16);
  return Buffer.concat([...parts, directory, end]);
}

/* An den eigenen Server senden; gibt die Berichtsnummer zurück */
async function send(server, archive, fetchImpl = fetch) {
  if (!server) throw Object.assign(new Error('disabled'), { code: 'disabled' });
  if (archive.length > MAX_ZIP) throw Object.assign(new Error('size'), { code: 'size' });
  let response;
  try {
    response = await fetchImpl(`${server}/api/reports`, { method: 'POST', body: archive, headers: { 'Content-Type': 'application/zip' }, signal: AbortSignal.timeout(30000) });
  } catch (error) {
    throw Object.assign(new Error(error.message), { code: 'offline' });
  }
  if (!response.ok) throw Object.assign(new Error(`HTTP ${response.status}`), { code: response.status === 429 ? 'rate' : 'offline' });
  return (await response.json()).id;
}

module.exports = { redact, collect, zip, send };
