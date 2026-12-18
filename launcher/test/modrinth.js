/* Sodium, Iris und Complementary: Prüfsummen, Antwort der Modrinth-API, Varianten. Ohne Netz: ein falscher Abruf liefert die Dateien. */
'use strict';
const assert = require('node:assert');
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const mc = require('../lib/minecraft.js');

module.exports = async function modrinth(root) {
  // Die eingetragenen Prüfsummen gehören zu den eingetragenen Adressen (Name, Version, Projekt)
  for (const file of mc.MODRINTH) {
    assert.ok(file.url.startsWith(`https://cdn.modrinth.com/data/`) && file.url.includes(`/versions/${file.version}/`), file.name);
    assert.ok(/^[0-9a-f]{40}$/.test(file.sha1) && /^[0-9a-f]{128}$/.test(file.sha512), file.name);
  }
  // Echte Dateien kennen wir hier nicht: die Prüfung muss also jede falsche Datei ablehnen
  const instance = path.join(root, 'modrinth');
  fs.mkdirSync(path.join(instance, 'mods'), { recursive: true });
  for (const name of ['iris-fabric-1.9.0+mc1.21.10.jar', 'sodium-fabric-0.8.14+mc1.21.11.jar', 'other.jar']) fs.writeFileSync(path.join(instance, 'mods', name), 'x');

  const calls = [];
  const fake = (files) => async (url) => {
    calls.push(url);
    const version = /api\.modrinth\.com\/v2\/version\/(\w+)$/.exec(url)?.[1];
    if (version) {
      const file = mc.MODRINTH.find((f) => f.version === version);
      return Buffer.from(JSON.stringify({ files: [{ filename: file.name, url: file.url, hashes: { sha1: file.sha1, sha512: files.apiSha512 ?? file.sha512 } }] }));
    }
    if (files.offline) throw new Error('offline');
    return Buffer.from('falsch');
  };

  // Falsche Datei: abgelehnt, nichts liegt halb da
  await assert.rejects(mc.installShaders(instance, { variant: 'full', shaders: true }, fake({})), { code: 'shaderDownload' });
  assert.ok(calls[0].includes('api.modrinth.com/v2/version/rkdTcxoT') && calls[1].startsWith('https://cdn.modrinth.com/'));
  assert.ok(!fs.readdirSync(path.join(instance, 'mods')).some((n) => n.endsWith('.tmp')));
  assert.ok(!fs.existsSync(path.join(instance, 'mods', 'iris-fabric-1.9.0+mc1.21.10.jar')), 'alte Iris-Fassung entfernt');
  // API nennt andere Prüfsummen: gar nicht erst laden
  calls.length = 0;
  await assert.rejects(mc.installShaders(instance, { variant: 'full' }, fake({ apiSha512: 'a'.repeat(128) })), { code: 'shaderDownload' });
  assert.strictEqual(calls.length, 1);
  // Netz weg: Fehler shaderDownload statt Absturz
  await assert.rejects(mc.installShaders(instance, { variant: 'full' }, fake({ offline: true })), { code: 'shaderDownload' });

  // Richtige Dateien (hier: eigene Prüfsummen eingesetzt) werden abgelegt und nicht erneut geladen
  const content = (file) => Buffer.alloc(file.size, file.name);
  const original = mc.MODRINTH.map((f) => ({ ...f }));
  for (const file of mc.MODRINTH) {
    file.sha1 = crypto.createHash('sha1').update(content(file)).digest('hex');
    file.sha512 = crypto.createHash('sha512').update(content(file)).digest('hex');
  }
  try {
    const good = async (url) => {
      if (url.includes('api.modrinth.com')) throw new Error('API nicht erreichbar'); // dann gilt die eingetragene Adresse
      return content(mc.MODRINTH.find((f) => f.url === url));
    };
    fs.mkdirSync(path.join(instance, 'config'), { recursive: true });
    fs.writeFileSync(path.join(instance, 'config', 'iris.properties'), 'maxShadowRenderDistance=32\n');
    assert.strictEqual(await mc.installShaders(instance, { variant: 'full', shaders: true }, good), true);
    assert.deepStrictEqual(fs.readdirSync(path.join(instance, 'mods')).sort(), ['iris-fabric-1.10.8+mc1.21.11.jar', 'other.jar', 'sodium-fabric-0.8.14+mc1.21.11.jar']);
    assert.ok(fs.existsSync(path.join(instance, 'shaderpacks', 'ComplementaryReimagined_r5.10.zip')));
    assert.strictEqual(fs.readFileSync(path.join(instance, 'config', 'iris.properties'), 'utf8'), 'maxShadowRenderDistance=32\nshaderPack=ComplementaryReimagined_r5.10.zip\nenableShaders=true\n');
    // schon vorhanden: kein Abruf
    assert.strictEqual(await mc.installShaders(instance, { variant: 'full', shaders: false }, async () => assert.fail('erneut geladen')), false);
    assert.match(fs.readFileSync(path.join(instance, 'config', 'iris.properties'), 'utf8'), /enableShaders=false/);
    assert.ok(fs.existsSync(path.join(instance, 'whitevisuals', 'shaders-ready')), 'Mod überschreibt „Shader aus“ nicht');
    // ohne Shader: Sodium und Iris verschwinden, eigene Mods bleiben
    assert.strictEqual(await mc.installShaders(instance, { variant: 'noshaders', shaders: true }, async () => assert.fail('geladen')), false);
    assert.deepStrictEqual(fs.readdirSync(path.join(instance, 'mods')), ['other.jar']);
  } finally {
    original.forEach((f, i) => Object.assign(mc.MODRINTH[i], f));
  }

  // Hold My Items: nur mit „holdmyitems“ oder „realhands“ (die Mod zeichnet sonst immer Hände), sonst entfernt; Ladefehler verhindern das Spielen nicht
  const hmi = path.join(root, 'hmi');
  fs.mkdirSync(path.join(hmi, 'mods'), { recursive: true });
  fs.writeFileSync(path.join(hmi, 'mods', 'HMI 5.0 (1.21.11).jar'), 'alt');
  fs.mkdirSync(path.join(hmi, 'whitevisuals'), { recursive: true });
  fs.writeFileSync(path.join(hmi, 'whitevisuals', 'config.json'), JSON.stringify({ modules: [], anim2: true }));
  assert.strictEqual(await mc.installHmi(hmi, async () => assert.fail('ohne Modul geladen')), false);
  assert.deepStrictEqual(fs.readdirSync(path.join(hmi, 'mods')), []);
  fs.writeFileSync(path.join(hmi, 'whitevisuals', 'config.json'), JSON.stringify({ modules: ['realhands'], anim2: true }));
  assert.strictEqual(await mc.installHmi(hmi, async () => { throw new Error('offline'); }), false);
  const data = Buffer.alloc(mc.HMI.size, 'h'), saved = { ...mc.HMI };
  Object.assign(mc.HMI, { sha1: crypto.createHash('sha1').update(data).digest('hex'), sha512: crypto.createHash('sha512').update(data).digest('hex') });
  try {
    assert.strictEqual(await mc.installHmi(hmi, async (url) => { if (url.includes('api.modrinth.com')) throw new Error('API'); return data; }), true);
    assert.deepStrictEqual(fs.readdirSync(path.join(hmi, 'mods')), [mc.HMI.name]);
  } finally {
    Object.assign(mc.HMI, saved);
  }
  // Not Enough Animations: nach Modul (seit „anim2“ Standard an; ältere Dateien ohne Marke bekommen es), HMI bleibt unberührt
  assert.strictEqual(await mc.installNea(hmi, async () => assert.fail('ohne Modul geladen')), false);
  fs.writeFileSync(path.join(hmi, 'mods', 'notenoughanimations-fabric-1.0-mc1.21.11.jar'), 'alt');
  fs.writeFileSync(path.join(hmi, 'whitevisuals', 'config.json'), JSON.stringify({ modules: ['nea'] }));
  const neaData = Buffer.alloc(mc.NEA.size, 'n'), neaSaved = { ...mc.NEA };
  Object.assign(mc.NEA, { sha1: crypto.createHash('sha1').update(neaData).digest('hex'), sha512: crypto.createHash('sha512').update(neaData).digest('hex') });
  try {
    assert.strictEqual(await mc.installNea(hmi, async () => neaData), true);
    assert.ok(fs.readdirSync(path.join(hmi, 'mods')).includes(mc.NEA.name));
    assert.ok(!fs.readdirSync(path.join(hmi, 'mods')).includes('notenoughanimations-fabric-1.0-mc1.21.11.jar'), 'alte Fassung entfernt');
  } finally {
    Object.assign(mc.NEA, neaSaved);
  }
};
