/* Selbsttest ohne Abhängigkeiten:  node test/check.js
   Arbeitet nur in einem Wegwerf-Ordner, nie im echten .minecraft. */
'use strict';
const assert = require('node:assert');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const mc = require('../lib/minecraft.js');

const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'wv-launcher-'));
const profiles = path.join(dir, 'launcher_profiles.json');
const version = (name, withJson = true) => {
  fs.mkdirSync(path.join(dir, 'versions', name), { recursive: true });
  if (withJson) fs.writeFileSync(path.join(dir, 'versions', name, `${name}.json`), '{}');
};
const code = (fn) => { try { fn(); return 'ok'; } catch (e) { return e.code; } };
const GB = 1024 ** 3;
const pending = []; // Prüfungen mit Warten, laufen am Ende

try {
  /* Versionen */
  assert.deepStrictEqual(mc.listVersions(path.join(dir, 'fehlt')), []);
  version('1.20.4'); version('1.21.11'); version('1.21.4'); version('kaputt', false);
  assert.deepStrictEqual(mc.listVersions(dir), ['1.21.11', '1.21.4', '1.20.4']);

  /* Einstellungen: fremde und gefährliche Werte werden verworfen */
  assert.strictEqual(mc.maxRam(16 * GB), 14);
  assert.strictEqual(mc.maxRam(2 * GB), 1);
  const clean = mc.cleanSettings({ ram: 999, lang: 'xx', theme: 'pink', gameDir: '../x', modules: ['fps'], look: { hat: 'halo', cape: 'mono' } }, 8 * GB);
  assert.strictEqual(clean.ram, 6);
  assert.deepStrictEqual([clean.lang, clean.theme, clean.modules], ['en', 'light', undefined], 'Module gehören dem Spiel');
  assert.deepStrictEqual([mc.cleanSettings({ theme: 'dark' }).theme, mc.cleanSettings({ ...clean, theme: 'dark' }).theme], ['light', 'dark'], 'altes „dark“ war nur die Vorgabe');
  assert.ok(path.isAbsolute(clean.gameDir) && !clean.gameDir.includes('..'));
  assert.deepStrictEqual([clean.look.hat, clean.look.cape], ['halo', 'mono'], 'Look wird gespeichert, den Besitz prüfen Server und Mod');
  assert.strictEqual(mc.cleanSettings({ look: { hat: 'erfunden' } }).look.hat, 'none');
  assert.strictEqual(mc.cleanSettings({ ram: '8; calc' }, 8 * GB).ram, 4);

  /* Profil: ohne Datei oder Version wird nichts angelegt */
  assert.strictEqual(code(() => mc.saveProfile(dir, { version: '1.21.4', ram: 4 })), 'noProfiles');
  fs.writeFileSync(profiles, '{ kaputt');
  assert.strictEqual(code(() => mc.saveProfile(dir, { version: '1.21.4', ram: 4 })), 'badProfiles');
  assert.strictEqual(fs.readFileSync(profiles, 'utf8'), '{ kaputt');
  const original = JSON.stringify({ profiles: { other: { name: 'Meins' } }, settings: { keep: true } });
  fs.writeFileSync(profiles, original);
  assert.strictEqual(code(() => mc.saveProfile(dir, { version: '../../boese', ram: 4 })), 'noVersion');
  assert.strictEqual(fs.readFileSync(profiles, 'utf8'), original);

  mc.saveProfile(dir, { version: '1.21.4', ram: 4 }, '2026-01-01T00:00:00.000Z');
  mc.saveProfile(dir, { version: '1.21.11', ram: 6 }, '2026-02-01T00:00:00.000Z');
  const saved = JSON.parse(fs.readFileSync(profiles, 'utf8'));
  assert.deepStrictEqual(saved.profiles.other, { name: 'Meins' }, 'fremde Profile bleiben');
  assert.deepStrictEqual(saved.settings, { keep: true });
  assert.deepStrictEqual([saved.profiles.whitevisuals.lastVersionId, saved.profiles.whitevisuals.javaArgs, saved.profiles.whitevisuals.created], ['1.21.11', '-Xmx6G', '2026-01-01T00:00:00.000Z']);
  assert.strictEqual(fs.readFileSync(`${profiles}.whitevisuals-backup`, 'utf8'), original, 'Sicherung bleibt das Original');

  /* Konfiguration: Module und Farben aus dem Spielmenü bleiben unberührt */
  const config = JSON.parse(fs.readFileSync(mc.saveClientConfig(dir, clean), 'utf8'));
  assert.deepStrictEqual([config.lang, config.look.cape, 'modules' in config], ['en', 'mono', false]);
  mc.writeJson(path.join(dir, 'whitevisuals', 'config.json'), { modules: ['outline'], settings: { 'outline.color': '#ff0000' } });
  const merged = JSON.parse(fs.readFileSync(mc.saveClientConfig(dir, clean), 'utf8'));
  assert.deepStrictEqual([merged.modules, merged.settings, merged.lang], [['outline'], { 'outline.color': '#ff0000' }, 'en']);

  /* Mod: eigene Instanz, fremde Jars bleiben */
  const bundle = path.join(dir, 'bundle');
  assert.strictEqual(mc.installMod(dir, bundle), null);
  fs.mkdirSync(bundle);
  for (const jar of ['aetherisclient-0.2.0.jar', 'fabric-api-1.jar']) fs.writeFileSync(path.join(bundle, jar), jar);
  const mods = path.join(mc.instanceDir(dir), 'mods');
  fs.mkdirSync(mods, { recursive: true });
  for (const jar of ['whitevisuals-0.1.0.jar', 'sodium.jar']) fs.writeFileSync(path.join(mods, jar), 'x');
  mc.installMod(dir, bundle);
  assert.deepStrictEqual(fs.readdirSync(mods).sort(), ['aetherisclient-0.2.0.jar', 'fabric-api-1.jar', 'sodium.jar'] /* alte whitevisuals-0.1.0.jar ist weg */);

  /* Fabric-Version: vollständig, wird nur bei Bedarf geschrieben */
  assert.strictEqual(mc.FABRIC.inheritsFrom, mc.MOD_MC);
  for (const needed of ['fabric-loader:0.20.1', 'intermediary:1.21.11', 'sponge-mixin', 'asm:']) {
    assert.ok(mc.FABRIC.libraries.some((l) => l.name.includes(needed) && l.url === 'https://maven.fabricmc.net/'), needed);
  }

  /* „Spielen“: ohne Profildatei oder Bundle wird nichts angelegt */
  const game = path.join(dir, 'frisch');
  fs.mkdirSync(game);
  assert.strictEqual(code(() => mc.prepare(game, clean, bundle)), 'noProfiles');
  fs.writeFileSync(path.join(game, 'launcher_profiles.json'), '{ kaputt');
  assert.strictEqual(code(() => mc.prepare(game, clean, bundle)), 'badProfiles');
  assert.deepStrictEqual(fs.readdirSync(game), ['launcher_profiles.json']);
  fs.writeFileSync(path.join(game, 'launcher_profiles.json'), original);
  assert.strictEqual(code(() => mc.prepare(game, clean, path.join(dir, 'leer'))), 'noBundle');
  assert.deepStrictEqual(fs.readdirSync(game), ['launcher_profiles.json']);

  const instance = mc.prepare(game, clean, bundle);
  const versionFile = path.join(game, 'versions', mc.FABRIC.id, `${mc.FABRIC.id}.json`);
  assert.deepStrictEqual(JSON.parse(fs.readFileSync(versionFile, 'utf8')), mc.FABRIC);
  const profile = JSON.parse(fs.readFileSync(path.join(game, 'launcher_profiles.json'), 'utf8')).profiles;
  assert.deepStrictEqual([profile.whitevisuals.lastVersionId, profile.whitevisuals.gameDir, profile.other.name], [mc.FABRIC.id, instance, 'Meins']);
  assert.ok(fs.existsSync(path.join(instance, 'mods', 'aetherisclient-0.2.0.jar')) && fs.existsSync(path.join(instance, 'whitevisuals', 'config.json')));
  // Eine vorhandene Versionsdatei wird nicht überschrieben, eine beschädigte ersetzt
  fs.writeFileSync(versionFile, JSON.stringify({ mainClass: 'eigene' }));
  mc.prepare(game, clean, bundle);
  assert.strictEqual(JSON.parse(fs.readFileSync(versionFile, 'utf8')).mainClass, 'eigene');
  fs.writeFileSync(versionFile, 'kaputt');
  mc.prepare(game, clean, bundle);
  assert.strictEqual(JSON.parse(fs.readFileSync(versionFile, 'utf8')).mainClass, mc.FABRIC.mainClass);

  /* Launcher-Suche: nur der offizielle Minecraft Launcher (Store-App oder Desktop) */
  const local = { LOCALAPPDATA: 'C:\L', 'ProgramFiles(x86)': 'C:\P' };
  const storeData = path.join(local.LOCALAPPDATA, 'Packages', 'Microsoft.4297127D64EC6_8wekyb3d8bbwe');
  const desktop = path.join(local['ProgramFiles(x86)'], 'Minecraft Launcher', 'MinecraftLauncher.exe');
  assert.strictEqual(mc.findLauncher(local, () => false, () => ''), null);
  assert.strictEqual(mc.findLauncher(local, (file) => file === desktop, () => '').command, desktop);
  assert.strictEqual(mc.findLauncher(local, (file) => file === storeData || file === path.join('C:\S', 'AppxManifest.xml'), () => 'C:\S').command, 'explorer.exe');
  assert.deepStrictEqual(mc.findLauncher(local, (file) => file === storeData, () => ''), { broken: true });

  /* Oberfläche: alle Texte vorhanden, in vier Sprachen; alle eingebundenen Dateien existieren */
  globalThis.I18N = require('../../js/i18n.js');
  require('../ui/strings.js');
  const read = (file) => fs.readFileSync(path.join(__dirname, '..', 'ui', file), 'utf8');
  const html = read('index.html');
  const script = read('launcher.js');
  const need = (key) => assert.ok(globalThis.I18N.DICT[key]?.length === 4 && globalThis.I18N.DICT[key].every(Boolean), `Text fehlt: ${key}`);
  for (const [, key] of html.matchAll(/data-i18n(?:-aria)?="([\w.]+)"/g)) need(key);
  for (const [, key] of script.matchAll(/\bt\('([\w.]+)'/g)) need(key);
  for (const key of Object.keys(mc.FOLDERS)) need(`l.folder.${key}`);
  for (const key of ['noLauncher', 'brokenLauncher', 'noVersion', 'noProfiles', 'badProfiles', 'noBundle', 'write', 'noFolder', 'shaderDownload']) need(`l.err.${key}`);

  // Sodium, Iris, Complementary von Modrinth (siehe test/modrinth.js)
  assert.strictEqual(mc.cleanSettings({}).shaders, true);
  assert.strictEqual(mc.cleanSettings({ shaders: false }).shaders, false);
  pending.push(require('./modrinth.js')(dir));
  pending.push(require('./workshop.js')(dir));
  for (const key of ['modOffline', 'cfSetup', 'noModFile', 'needsShaders', 'modBlocked', 'modCheck']) need(`l.err.${key}`);
  require('./friends.js')(dir);
  require('./profile.js')(dir);
  pending.push(require('./account.js')(dir));
  for (const [, file] of html.matchAll(/(?:src|href)="([^"#]+\.(?:js|css))"/g)) assert.ok(fs.existsSync(path.join(__dirname, '..', 'ui', file)), `Datei fehlt: ${file}`);

  pending.push(require('./update.js')(dir));
} catch (error) {
  fs.rmSync(dir, { recursive: true, force: true });
  throw error;
}
Promise.all(pending)
  .then(() => console.log('Launcher: alle Prüfungen bestanden.'))
  .catch((error) => { console.error(error); process.exitCode = 1; })
  .finally(() => fs.rmSync(dir, { recursive: true, force: true }));
