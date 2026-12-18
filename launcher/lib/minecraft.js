/* Alles rund um die Minecraft-Installation. Reines Node, ohne Electron, damit test/check.js es prüfen kann. */
'use strict';
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { execFileSync } = require('node:child_process');
const { COSMETICS, DEFAULT_LOOK } = require('../../js/logic.js');

const LANGS = ['de', 'en', 'uk', 'ru'];
const SCENES = ['saturn', 'spring', 'summer', 'autumn', 'winter', 'aurora'];
const FOLDERS = { game: '', mods: 'mods', resourcepacks: 'resourcepacks', screenshots: 'screenshots', logs: 'logs' };
const PROFILE_FILES = ['launcher_profiles.json', 'launcher_profiles_microsoft_store.json'];
const STORE_APP = 'Microsoft.4297127D64EC6_8wekyb3d8bbwe';

function defaultGameDir(env = process.env, platform = process.platform, home = os.homedir()) {
  if (platform === 'win32') return path.join(env.APPDATA || path.join(home, 'AppData', 'Roaming'), '.minecraft');
  if (platform === 'darwin') return path.join(home, 'Library', 'Application Support', 'minecraft');
  return path.join(home, '.minecraft');
}

/* Installierte Versionen: Ordner mit gleichnamiger .json-Datei */
function listVersions(gameDir) {
  const root = path.join(gameDir, 'versions');
  let entries;
  try { entries = fs.readdirSync(root, { withFileTypes: true }); } catch { return []; }
  return entries
    .filter((e) => e.isDirectory() && fs.existsSync(path.join(root, e.name, `${e.name}.json`)))
    .map((e) => e.name)
    .sort((a, b) => b.localeCompare(a, 'en', { numeric: true }));
}

/* Höchstens so viel RAM, dass dem System 2 GB bleiben */
const maxRam = (totalBytes) => Math.max(1, Math.min(32, Math.round(totalBytes / 1024 ** 3) - 2));

/* Einstellungen aus Datei oder Oberfläche: nur bekannte Werte durchlassen */
function cleanSettings(raw, totalBytes = os.totalmem()) {
  const input = raw && typeof raw === 'object' ? raw : {};
  const limit = maxRam(totalBytes);
  const look = { ...DEFAULT_LOOK };
  for (const [slot, ids] of Object.entries(COSMETICS)) {
    // Shop-Stücke prüft der Server beim Speichern im Konto, die Mod zeigt nur Gekauftes
    if (ids.includes(input.look?.[slot])) look[slot] = input.look[slot];
  }
  return {
    gameDir: typeof input.gameDir === 'string' && path.isAbsolute(input.gameDir) ? input.gameDir : defaultGameDir(),
    ram: Number.isInteger(input.ram) ? Math.min(limit, Math.max(1, input.ram)) : Math.min(4, limit),
    offlineUsername: typeof input.offlineUsername === 'string' && /^[A-Za-z0-9_]{3,16}$/.test(input.offlineUsername.trim()) ? input.offlineUsername.trim() : '',
    lang: LANGS.includes(input.lang) ? input.lang : 'en',
    theme: input.theme === 'light' ? 'light' : 'dark',
    accent: ['auto', 'ice', 'peach', 'amber', 'ember', 'sakura', 'mint', 'cyan', 'violet', 'mono'].includes(input.accent) ? input.accent : 'auto', // Akzentfarbe; auto = passend zum Hintergrund
    style: ['glass', 'solid', 'clear', 'sharp'].includes(input.style) ? input.style : 'glass', // Struktur der Flächen
    shaders: input.shaders !== false,
    variant: input.variant === 'noshaders' ? 'noshaders' : 'full',
    version: Object.hasOwn(VERSIONS, input.version) ? input.version : MOD_MC,
    scene: SCENES.includes(input.scene) ? input.scene : 'aurora',
    look,
  };
}

/* Erst in eine Nebendatei schreiben, dann umbenennen: nie eine halbe Datei */
function writeJson(file, data) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const temp = `${file}.tmp`;
  fs.writeFileSync(temp, JSON.stringify(data, null, 2));
  fs.renameSync(temp, file);
}

function readSettings(file) {
  try { return cleanSettings(JSON.parse(fs.readFileSync(file, 'utf8'))); } catch { return cleanSettings(null); }
}

const failure = (code) => Object.assign(new Error(code), { code });

/* ---------- Aetheris-Mod ---------- */

const MOD_MC = '1.21.11';
const FABRIC = require(`./fabric-${MOD_MC}.json`);
const BUNDLE = path.join(__dirname, '..', 'bundle', MOD_MC);
/* Eigene Mod-Datei: aetherisclient-<version>.jar, bis 0.7.2 whitevisuals-<version>.jar (alte Namen werden erkannt und ersetzt) */
const MOD_JAR = /^(?:aetherisclient|whitevisuals)-([\d.]+?)\.jar$/;
/* Version aus dem Namen der mitgelieferten Mod-Datei */
const modVersion = (bundle = BUNDLE) => MOD_JAR.exec((bundleJars(bundle) || []).find((n) => MOD_JAR.test(n)) || '')?.[1] || '0.0.0';
const instanceDir = (gameDir, version = MOD_MC) => path.join(gameDir, 'whitevisuals', `instance-${version}`);

/* Minecraft-Versionen im Launcher. full = der ganze Mod, lite = kleine Ausgabe aus lite/ (eine Jar, ohne Fabric API).
   java = Hauptversion, runtime = Name der Laufzeit bei Mojang, falls sie auf dem Rechner fehlt. */
const VERSIONS = {
  '26.3': { edition: 'lite', java: 25, runtime: 'java-runtime-epsilon', fabric: require('./fabric-26.3.json') },
  [MOD_MC]: { edition: 'full', java: 21, runtime: 'java-runtime-delta', fabric: FABRIC },
  '1.16.5': { edition: 'lite', java: 8, runtime: 'jre-legacy', fabric: require('./fabric-1.16.5.json') },
};
const bundleFor = (version) => (version === MOD_MC ? BUNDLE : path.join(BUNDLE, '..', version));
const LITE_JAR = /^(?:aetherisclient|nightclient)-lite-.*\.jar$/; // bis 0.7.2 nightclient-lite-…
/* Jar der Lite-Ausgabe oder null */
function liteJar(version, bundle = bundleFor(version)) {
  try { const name = fs.readdirSync(bundle).find((n) => LITE_JAR.test(n)); return name ? path.join(bundle, name) : null; } catch { return null; }
}
const liteVersion = (version) => /-([\d.]+)\.jar$/.exec(liteJar(version) || '')?.[1] || '0.0.0';
/* Liste für die Oberfläche */
const versionList = () => Object.entries(VERSIONS).map(([id, { edition }]) => ({ id, edition, ready: edition === 'full' ? Boolean(bundleJars()) : Boolean(liteJar(id)) }));

/* Die Jars aus dem Bundle oder null, solange der Mod nicht gebaut wurde */
function bundleJars(bundle = BUNDLE) {
  let jars;
  try { jars = fs.readdirSync(bundle).filter((name) => name.endsWith('.jar')); } catch { return null; }
  return jars.some((name) => MOD_JAR.test(name)) && jars.some((name) => name.startsWith('fabric-api-')) ? jars : null;
}

/* Eigene Spiel-Instanz, damit fremde Mods im normalen mods-Ordner nicht stören.
   Gibt den Instanz-Ordner zurück oder null, wenn der Mod noch nicht gebaut wurde. */
function installMod(gameDir, bundle = BUNDLE, update = null) {
  const jars = bundleJars(bundle);
  if (!jars) return null;
  // eine geladene, neuere Mod-Datei ersetzt die mitgelieferte
  const sources = jars.map((name) => (update && MOD_JAR.test(name) ? update : path.join(bundle, name)));
  const names = sources.map((file) => path.basename(file));
  const instance = instanceDir(gameDir);
  const mods = path.join(instance, 'mods');
  fs.mkdirSync(mods, { recursive: true });
  // Nur ältere Fassungen der zwei eigenen Jars entfernen; selbst hinzugefügte Mods bleiben
  for (const name of fs.readdirSync(mods)) {
    if (/^(aetherisclient|whitevisuals|fabric-api)-.*\.jar$/.test(name) && !names.includes(name)) fs.rmSync(path.join(mods, name));
  }
  for (const [i, file] of sources.entries()) fs.copyFileSync(file, path.join(mods, names[i]));
  return instance;
}

/* Legt die Fabric-Version an, falls sie fehlt. Die Bibliotheken lädt der Minecraft Launcher selbst. */
function installFabric(gameDir, fabric = FABRIC) {
  const file = path.join(gameDir, 'versions', fabric.id, `${fabric.id}.json`);
  try {
    if (JSON.parse(fs.readFileSync(file, 'utf8')).mainClass) return fabric.id;
  } catch { /* fehlt oder beschädigt: neu schreiben */ }
  writeJson(file, fabric);
  return fabric.id;
}

/* Vorhandene Profildateien lesen; wirft, bevor irgendetwas geschrieben wurde */
function readProfiles(gameDir) {
  const files = PROFILE_FILES.map((name) => path.join(gameDir, name)).filter((file) => fs.existsSync(file));
  if (!files.length) throw failure('noProfiles');
  return files.map((file) => {
    let data;
    try { data = JSON.parse(fs.readFileSync(file, 'utf8')); } catch { throw failure('badProfiles'); }
    if (!data || typeof data !== 'object' || Array.isArray(data)) throw failure('badProfiles');
    return [file, data];
  });
}

/* Legt im offiziellen Launcher das Profil „Aetheris“ an. Fremde Profile bleiben unverändert.
   Vor der ersten Änderung entsteht eine Sicherung; bei unlesbarer Datei wird nichts geschrieben. */
function saveProfile(gameDir, { version, ram, instance }, now = new Date().toISOString()) {
  if (!listVersions(gameDir).includes(version)) throw failure('noVersion');
  const parsed = readProfiles(gameDir);
  for (const [file, data] of parsed) {
    const backup = `${file}.whitevisuals-backup`;
    if (!fs.existsSync(backup)) fs.copyFileSync(file, backup);
    const profiles = data.profiles && typeof data.profiles === 'object' ? data.profiles : {};
    const old = profiles.whitevisuals ?? {};
    profiles.whitevisuals = {
      ...old, gameDir: instance, name: 'Aetheris', type: 'custom', icon: old.icon ?? 'Quartz_Block',
      created: old.created ?? now, lastUsed: now, lastVersionId: version, javaArgs: `-Xmx${ram}G`,
    };
    writeJson(file, { ...data, profiles });
  }
  return parsed.map(([file]) => file);
}

/* Sprache und Cosmetics ablegen. Module und Einstellungen gehören dem Spielmenü und bleiben unberührt. */
function saveClientConfig(gameDir, { look, lang }) {
  const file = path.join(gameDir, 'whitevisuals', 'config.json');
  let old = {};
  try { old = JSON.parse(fs.readFileSync(file, 'utf8')); } catch { /* noch keine oder beschädigte Datei */ }
  writeJson(file, { ...(old && typeof old === 'object' && !Array.isArray(old) ? old : {}), client: 'WhiteVisuals', lang, look });
  return file;
}

/* ---------- Sodium, Iris, Complementary Reimagined ----------
   Eigenständige Projekte, nicht Teil von Aetheris: der Launcher lädt die offiziellen Dateien direkt von Modrinth.
   Feste Versionen (mit diesen ist die Mod getestet); die Modrinth-API nennt Adresse und Prüfsummen, die zu den
   eingetragenen passen müssen. Geprüft werden Größe, SHA-1 und SHA-512. Complementary darf laut Lizenz (1.2.d) nicht
   mitgeliefert werden, Sodium und Iris werden es ebenfalls nicht.
   shortcut: feste Versionen; für neue Releases Versions-ID und Prüfsummen hier und in mod/modpack eintragen. */
const MODRINTH = [
  { project: 'Sodium', version: 'rkdTcxoT', dir: 'mods', name: 'sodium-fabric-0.8.14+mc1.21.11.jar', size: 1909150,
    url: 'https://cdn.modrinth.com/data/AANobbMI/versions/rkdTcxoT/sodium-fabric-0.8.14%2Bmc1.21.11.jar',
    sha1: '4a8733fe544168068d12fa94b2ab03e6c0c7bf91',
    sha512: '04c43f9e8534b87a52c42ffd51b0e344d4ef92dc9cc52da33d13af6a18bf74b05380d2027f1e0db982698d0aff274c42741c1e21b313b0cd75ed3af005fc98d9' },
  { project: 'Iris', version: 'ka9PDlsN', dir: 'mods', name: 'iris-fabric-1.10.8+mc1.21.11.jar', size: 2807718,
    url: 'https://cdn.modrinth.com/data/YL57xq9U/versions/ka9PDlsN/iris-fabric-1.10.8%2Bmc1.21.11.jar',
    sha1: 'acfbe6d065b6c35d85c14da04d35e073363f3acf',
    sha512: 'f0cad4b6af593b6fc25738c4ef5a2b346125f9693d25a0d486858e54798d2ea87b24d1497e1bb4391729d7d9e490f42771f7fb468d4e1420e372d8643f9e2055' },
  { project: 'Complementary Reimagined', version: 'RKfUB9VC', dir: 'shaderpacks', name: 'ComplementaryReimagined_r5.10.zip', size: 567387,
    url: 'https://cdn.modrinth.com/data/HVnmMxH1/versions/RKfUB9VC/ComplementaryReimagined_r5.10.zip',
    sha1: 'ce5f303920c12f858c6b4c27a521fe7a1ba70aea',
    sha512: 'edced01fb330af215ac73b8d9d31011565089f971f87145b87f413f40ee2128b48970aed26f8e5e879899647ec847b3eefca64bfc013aabbcf25275a207f663d' },
];
const SHADER_PACK = MODRINTH[2];
// Jede Fassung von Iris und Sodium im Instanz-Ordner gehört dem Launcher (ältere oder ohne Shader: entfernen)
const SHADER_MODS = /^(iris|sodium)-fabric-.*\.jar$/;

const hash = (kind, data) => require('node:crypto').createHash(kind).update(data).digest('hex');
const matches = (file, data) => data.length === file.size && hash('sha1', data) === file.sha1 && hash('sha512', data) === file.sha512;

async function fetchBytes(url) {
  const response = await fetch(url, { headers: { 'User-Agent': 'whitevisuals-launcher' }, signal: AbortSignal.timeout(5 * 60000) });
  if (!response.ok) throw new Error(`HTTP ${response.status}`);
  return Buffer.from(await response.arrayBuffer());
}

/* Adresse laut Modrinth-API; nennt die API andere Prüfsummen, wird nichts geladen. Ist die API nicht erreichbar, gilt die eingetragene Adresse. */
async function modrinthUrl(file, get) {
  let info;
  try { info = JSON.parse((await get(`https://api.modrinth.com/v2/version/${file.version}`)).toString('utf8')); } catch { return file.url; }
  const entry = info?.files?.find((f) => f.filename === file.name);
  if (!entry || entry.hashes?.sha512 !== file.sha512 || entry.hashes?.sha1 !== file.sha1) throw failure('shaderDownload');
  return /^https:\/\/cdn\.modrinth\.com\//.test(entry.url) ? entry.url : file.url;
}

async function fetchModrinth(instance, file, get) {
  const target = path.join(instance, file.dir, file.name);
  try { if (matches(file, fs.readFileSync(target))) return; } catch { /* fehlt: laden */ }
  let data;
  try { data = await get(await modrinthUrl(file, get)); } catch (error) { throw error.code ? error : failure('shaderDownload'); }
  if (!matches(file, data)) throw failure('shaderDownload');
  fs.mkdirSync(path.dirname(target), { recursive: true });
  fs.writeFileSync(`${target}.tmp`, data);
  fs.renameSync(`${target}.tmp`, target);
}

/* Hold My Items (von sapling, alle Rechte vorbehalten): nie mitgeliefert, nur direkt von Modrinth geladen und nur, wenn das
   Modul „holdmyitems“ in der Mod an ist; sonst wird die Datei entfernt. Ohne Netz startet das Spiel ohne HMI. */
const HMI = { project: 'Hold My Items', version: 'KZm1qTcU', dir: 'mods', name: 'HMI 5.1.1 (1.21.11).jar', size: 860881,
  url: 'https://cdn.modrinth.com/data/AP8rDDLS/versions/KZm1qTcU/HMI%205.1.1%20%281.21.11%29.jar',
  sha1: 'cb8c8301fcd51ed255a3d77bfcb85a0426d1a222',
  sha512: '205053d28fad6af61ad34b550759dae30fc886c84456d8984fff58f7cc0a5a73f7e04dc9b52aa042fd13f4451d8621f898cf6d43a09d2333b6e84748d37d3fd3' };
const HMI_JARS = /^HMI .*\.jar$/;

/* Not Enough Animations (von tr7zw, tr7zw Protective License: keine Weitergabe): genauso nie mitgeliefert, nur von Modrinth
   und nur mit eingeschaltetem Modul „nea“. Braucht nur die Fabric API, die ohnehin dabei ist. */
const NEA = { project: 'Not Enough Animations', version: 'UXdzulF8', dir: 'mods', name: 'notenoughanimations-fabric-1.12.8-mc1.21.11.jar', size: 1889427,
  url: 'https://cdn.modrinth.com/data/MPCX6s5C/versions/UXdzulF8/notenoughanimations-fabric-1.12.8-mc1.21.11.jar',
  sha1: '91aa6e874b65271357d19f3d078dfb752c336770',
  sha512: '1b5cb3fc754d1cff087c1afd81664ec2f7a75169c550586108e82d6228cb12d52a1d443c118de56805805386e1e4a5ad967e30e66ade41336df84e2b572d1792' };
const NEA_JARS = /^notenoughanimations-.*\.jar$/;

function wantsModule(instance, module) {
  let config;
  try { config = JSON.parse(fs.readFileSync(path.join(instance, 'whitevisuals', 'config.json'), 'utf8')); } catch { return module === 'nea'; } // neu: NEA an
  // NEA ist seit „anim2“ Standard: ältere Dateien ohne die Marke bekommen es wie die Mod einmal dazu
  if (module === 'nea' && !config.anim2) return true;
  return config.modules?.includes(module) === true;
}

/* Fremde Mod passend zu Modulen: eines an = genau diese Datei von Modrinth (alte Fassungen weg), alle aus = entfernt. Ohne Netz: ohne sie */
async function installOptional(instance, modules, file, jars, get) {
  const wanted = modules.some((module) => wantsModule(instance, module));
  const mods = path.join(instance, 'mods');
  if (fs.existsSync(mods)) for (const name of fs.readdirSync(mods)) if (jars.test(name) && !(wanted && name === file.name)) fs.rmSync(path.join(mods, name));
  if (!wanted) return false;
  try { await fetchModrinth(instance, file, get); return true; } catch { return false; }
}

// Hold My Items zeichnet die Hände immer, solange die Datei geladen ist: nur mit „Hold My Items“ oder „Echte Hände“ laden
const installHmi = (instance, get = fetchBytes) => installOptional(instance, ['holdmyitems', 'realhands'], HMI, HMI_JARS, get);
const installNea = (instance, get = fetchBytes) => installOptional(instance, ['nea'], NEA, NEA_JARS, get);

/* Eine Zeile „key=value“ in iris.properties setzen, alle anderen Zeilen bleiben */
function setIris(config, key, value) {
  let lines = [];
  try { lines = fs.readFileSync(config, 'utf8').split(/\r?\n/).filter((line) => line !== ''); } catch { /* neu */ }
  const index = lines.findIndex((line) => line.split('=')[0].trim() === key);
  if (index >= 0) lines[index] = `${key}=${value}`; else lines.push(`${key}=${value}`);
  fs.mkdirSync(path.dirname(config), { recursive: true });
  fs.writeFileSync(config, `${lines.join('\n')}\n`);
}

/* Variante „full“: Sodium und Iris laden; Shader an = auch Complementary laden und einschalten (ein selbst gewähltes Pack bleibt),
   Shader aus = enableShaders=false. Variante „noshaders“: Sodium und Iris aus der Instanz entfernen. Eigene Mods bleiben. */
async function installShaders(instance, { variant = 'full', shaders = true } = {}, get = fetchBytes) {
  const wanted = variant === 'noshaders' ? [] : MODRINTH.filter((file) => file.dir === 'mods');
  const mods = path.join(instance, 'mods');
  if (fs.existsSync(mods)) {
    for (const name of fs.readdirSync(mods)) if (SHADER_MODS.test(name) && !wanted.some((f) => f.name === name)) fs.rmSync(path.join(mods, name));
  }
  for (const file of wanted) await fetchModrinth(instance, file, get);
  if (!wanted.length) return false;
  // Marke für ShaderSetup in der Mod: der Launcher hat entschieden, die Mod schaltet beim ersten Start nichts um
  fs.mkdirSync(path.join(instance, 'whitevisuals'), { recursive: true });
  fs.writeFileSync(path.join(instance, 'whitevisuals', 'shaders-ready'), SHADER_PACK.name);
  const config = path.join(instance, 'config', 'iris.properties');
  if (!shaders) {
    setIris(config, 'enableShaders', 'false');
    return false;
  }
  await fetchModrinth(instance, SHADER_PACK, get);
  let chosen = '';
  try { chosen = (fs.readFileSync(config, 'utf8').match(/^shaderPack=(.*)$/m)?.[1] ?? '').trim(); } catch { /* noch keine Datei */ }
  if (!chosen) setIris(config, 'shaderPack', SHADER_PACK.name);
  setIris(config, 'enableShaders', 'true');
  return true;
}

/* Alles für „Spielen“: erst prüfen, dann Fabric, Mod, Profil und Konfiguration anlegen */
/* Adresse des Servers für die Mod; eine selbst angelegte Datei bleibt unangetastet */
function saveBackend(instance, server) {
  const file = path.join(instance, 'whitevisuals', 'backend.txt');
  const header = '# vom Launcher geschrieben';
  let old = null;
  try { old = fs.readFileSync(file, 'utf8'); } catch { /* neu */ }
  if (old !== null && !old.startsWith(header)) return;
  if (!server) { if (old !== null) fs.rmSync(file); return; }
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, `${header}\n${server}\n`);
}

function prepare(gameDir, settings, bundle = BUNDLE, { update = null, server = '' } = {}) {
  readProfiles(gameDir);
  if (!bundleJars(bundle)) throw failure('noBundle');
  const version = installFabric(gameDir);
  const instance = installMod(gameDir, bundle, update);
  saveBackend(instance, server);
  saveProfile(gameDir, { version, ram: settings.ram, instance });
  saveClientConfig(instance, settings);
  return instance;
}

/* Direct-start path: install Aetheris into its private instance without editing launcher_profiles.json. */
function prepareOffline(gameDir, settings, bundle = BUNDLE, { update = null, server = '' } = {}) {
  if (!bundleJars(bundle)) throw failure('noBundle');
  installFabric(gameDir);
  const instance = installMod(gameDir, bundle, update);
  saveBackend(instance, server);
  saveClientConfig(instance, settings);
  return instance;
}

/* Lite-Ausgabe: eigene Instanz mit genau einer eigenen Jar; selbst hinzugefügte Mods bleiben */
function prepareLite(gameDir, version, bundle = bundleFor(version)) {
  const jar = liteJar(version, bundle);
  if (!jar) throw failure('noBundle');
  installFabric(gameDir, VERSIONS[version].fabric);
  const instance = instanceDir(gameDir, version), mods = path.join(instance, 'mods'), name = path.basename(jar);
  fs.mkdirSync(mods, { recursive: true });
  for (const old of fs.readdirSync(mods)) if (LITE_JAR.test(old) && old !== name) fs.rmSync(path.join(mods, old));
  fs.copyFileSync(jar, path.join(mods, name));
  return instance;
}

const OFFLINE_NAME = /^[A-Za-z0-9_]{3,16}$/;
function offlineUsername(gameDir, preferred = '') {
  try {
    const file = path.join(instanceDir(gameDir), 'whitevisuals', 'accounts.json');
    const data = JSON.parse(fs.readFileSync(file, 'utf8'));
    if (OFFLINE_NAME.test(data.active || '')) return data.active;
    if (!OFFLINE_NAME.test(String(preferred).trim())) {
      const first = data.accounts?.[0];
      const name = typeof first === 'string' ? first : first?.name;
      if (OFFLINE_NAME.test(name || '')) return name;
    }
  } catch { /* use a clean default profile */ }
  if (OFFLINE_NAME.test(String(preferred).trim())) return String(preferred).trim();
  return 'WhitePlayer';
}

function offlineUuid(username) {
  const bytes = require('node:crypto').createHash('md5').update(`OfflinePlayer:${username}`, 'utf8').digest();
  bytes[6] = (bytes[6] & 0x0f) | 0x30;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = bytes.toString('hex');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

const javaVersions = new Map();
/* Hauptversion einer Java-Laufzeit (8, 21, 25 …) oder 0 */
function javaMajor(file) {
  if (javaVersions.has(file)) return javaVersions.get(file);
  let major = 0;
  try {
    const consoleJava = process.platform === 'win32' ? path.join(path.dirname(file), 'java.exe') : file;
    const result = require('node:child_process').spawnSync(consoleJava, ['-version'], { encoding: 'utf8', windowsHide: true, timeout: 5000 });
    const version = `${result.stdout || ''}\n${result.stderr || ''}`;
    const found = /version\s+"(?:1\.)?(\d+)/i.exec(version);
    if (found) major = Number(found[1]);
  } catch { /* unsuitable runtime */ }
  javaVersions.set(file, major);
  return major;
}
function findJava(gameDir, wanted = 21) {
  const fits = (file) => javaMajor(file) === wanted;
  const exe = process.platform === 'win32' ? 'javaw.exe' : 'java';
  const roots = [path.join(gameDir, 'runtime'), path.join(defaultGameDir(), 'runtime'), path.join(os.homedir(), '.minecraft', 'runtime')];
  for (const root of roots) {
    const stack = [[root, 0]];
    while (stack.length) {
      const [dir, depth] = stack.pop();
      let entries;
      try { entries = fs.readdirSync(dir, { withFileTypes: true }); } catch { continue; }
      if (entries.some((entry) => entry.isFile() && entry.name.toLowerCase() === exe.toLowerCase()) && fits(path.join(dir, exe))) return path.join(dir, exe);
      if (depth < 8) for (const entry of entries) if (entry.isDirectory()) stack.push([path.join(dir, entry.name), depth + 1]);
    }
  }
  if (process.env.JAVA_HOME) {
    const candidate = path.join(process.env.JAVA_HOME, 'bin', exe);
    if (fs.existsSync(candidate) && fits(candidate)) return candidate;
  }
  try {
    const locator = process.platform === 'win32' ? 'where.exe' : 'which';
    return execFileSync(locator, [exe], { encoding: 'utf8', windowsHide: true, stdio: ['ignore', 'pipe', 'ignore'] }).split(/\r?\n/).find((file) => file && fits(file)) || null;
  } catch { return null; }
}

const META_URL = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json';
const sha1 = (data) => require('node:crypto').createHash('sha1').update(data).digest('hex');

function childPath(root, relative) {
  const result = path.resolve(root, relative);
  if (result !== root && !result.startsWith(`${path.resolve(root)}${path.sep}`)) throw failure('minecraftDownload');
  return result;
}

async function downloadFile(url, target, info, get = fetchBytes) {
  try {
    const existing = fs.readFileSync(target);
    if ((!info?.sha1 || sha1(existing) === info.sha1) && (!info?.size || existing.length === info.size)) return existing;
  } catch { /* fetch below */ }
  let bytes;
  try { bytes = await get(url); } catch { throw failure('minecraftDownload'); }
  if ((info?.sha1 && sha1(bytes) !== info.sha1) || (info?.size && bytes.length !== info.size)) throw failure('minecraftDownload');
  fs.mkdirSync(path.dirname(target), { recursive: true });
  const temp = `${target}.tmp`;
  fs.writeFileSync(temp, bytes);
  try { fs.renameSync(temp, target); } catch { fs.rmSync(target, { force: true }); fs.renameSync(temp, target); }
  return bytes;
}

/* Plattform-Name in Mojangs Java-Liste; null = gibt es dort nicht */
function javaPlatform(platform = process.platform, arch = process.arch) {
  if (platform === 'win32') return { x64: 'windows-x64', ia32: 'windows-x86', arm64: 'windows-arm64' }[arch] || null;
  if (platform === 'darwin') return { x64: 'mac-os', arm64: 'mac-os-arm64' }[arch] || null;
  if (platform === 'linux') return { x64: 'linux', ia32: 'linux-i386' }[arch] || null;
  return null;
}

/* Java-Laufzeit von Mojang, wie sie der Minecraft Launcher holt: Dateiliste mit Prüfsummen, abgelegt unter <Spielordner>/runtime */
const RUNTIMES = 'https://piston-meta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json';
async function installJava(gameDir, version, reportProgress = () => {}, get = fetchBytes) {
  const { java, runtime } = VERSIONS[version];
  const known = findJava(gameDir, java);
  if (known) return known;
  const platform = javaPlatform();
  if (!platform) throw failure('noJava');
  let files;
  try {
    const entry = JSON.parse((await get(RUNTIMES)).toString('utf8'))[platform]?.[runtime]?.[0]?.manifest;
    const bytes = await get(entry.url);
    if (sha1(bytes) !== entry.sha1) throw new Error('sha1');
    files = Object.entries(JSON.parse(bytes.toString('utf8')).files);
  } catch { throw failure('javaDownload'); }
  const root = path.join(gameDir, 'runtime', runtime, platform, runtime);
  for (const [name, file] of files) if (file.type === 'directory') fs.mkdirSync(childPath(root, name), { recursive: true });
  try {
    await parallel(files.filter(([, file]) => file.type === 'file' && file.downloads?.raw), 12,
      ([name, file]) => downloadFile(file.downloads.raw.url, childPath(root, name), file.downloads.raw, get), (ratio) => reportProgress(Math.round(ratio * 100)));
    if (process.platform !== 'win32') { // macOS/Linux: Rechte und Verknüpfungen wie in Mojangs Liste (java, jre.bundle/…)
      for (const [name, file] of files) if (file.type === 'file' && file.executable) fs.chmodSync(childPath(root, name), 0o755);
      for (const [name, file] of files) {
        if (file.type !== 'link' || !file.target) continue;
        const at = childPath(root, name);
        childPath(root, path.join(path.dirname(name), file.target)); // Ziel muss im Laufzeit-Ordner bleiben
        fs.rmSync(at, { force: true });
        fs.mkdirSync(path.dirname(at), { recursive: true });
        fs.symlinkSync(file.target, at);
      }
    }
  } catch { throw failure('javaDownload'); }
  javaVersions.clear();
  const found = findJava(gameDir, java);
  if (!found) throw failure('noJava');
  return found;
}

function osName() { return process.platform === 'win32' ? 'windows' : process.platform === 'darwin' ? 'osx' : 'linux'; }
function ruleMatches(rule) {
  const platform = rule.os?.name;
  if (platform && platform !== osName()) return false;
  if (rule.os?.arch && !new RegExp(rule.os.arch).test(process.arch)) return false;
  if (rule.os?.version) {
    const release = os.release();
    if (!new RegExp(rule.os.version).test(release)) return false;
  }
  if (rule.features && Object.values(rule.features).some(Boolean)) return false;
  return true;
}
function allowed(item) {
  const rules = item.rules;
  if (!Array.isArray(rules) || !rules.length) return true;
  let result = !rules.some((rule) => rule.action === 'allow');
  for (const rule of rules) if (ruleMatches(rule)) result = rule.action === 'allow';
  return result;
}

function mavenArtifact(library) {
  const [group, artifact, version, classifier] = String(library.name || '').split(':');
  if (!group || !artifact || !version) return null;
  const file = `${artifact}-${version}${classifier ? `-${classifier}` : ''}.jar`;
  const relative = `${group.replaceAll('.', '/')}/${artifact}/${version}/${file}`;
  return { path: relative, url: `${String(library.url || 'https://libraries.minecraft.net/').replace(/\/?$/, '/')}${relative.split('/').map(encodeURIComponent).join('/')}`, sha1: library.sha1, size: library.size };
}

function nativeArtifact(artifact) {
  const name = artifact.path.replaceAll('\\', '/');
  if (process.platform === 'win32') {
    if (!/-natives-windows(?:-[^/]+)?\.jar$/i.test(name)) return false;
    if (process.arch === 'arm64') return /-natives-windows-arm64\.jar$/i.test(name);
    if (process.arch === 'ia32') return /-natives-windows-x86\.jar$/i.test(name);
    return /-natives-windows(?:-x86_64)?\.jar$/i.test(name);
  }
  if (process.platform === 'darwin') return /-natives-macos(?:-arm64)?\.jar$/i.test(name) && (process.arch === 'arm64' ? /arm64\.jar$/i.test(name) : /-natives-macos\.jar$/i.test(name));
  if (process.platform === 'linux') return /-natives-linux(?:-(?:arm64|aarch_64|x86_64))?\.jar$/i.test(name) && (process.arch === 'arm64' ? /(?:arm64|aarch_64)\.jar$/i.test(name) : /(?:linux\.jar|x86_64\.jar)$/i.test(name));
  return false;
}

function nativeClassifier(artifact) {
  return /-natives-(?:windows|linux|macos|osx)(?:-[^/]+)?\.jar$/i.test(artifact.path.replaceAll('\\', '/'));
}

function flattenNativeLibraries(directory) {
  const root = path.resolve(directory);
  const visit = (dir) => {
    let entries;
    try { entries = fs.readdirSync(dir, { withFileTypes: true }); } catch { return; }
    for (const entry of entries) {
      const source = path.join(dir, entry.name);
      if (entry.isDirectory()) {
        if (entry.name.toLowerCase() !== 'meta-inf') visit(source);
      } else if (dir !== root && /\.(?:dll|so|dylib)$/i.test(entry.name)) {
        const target = path.join(root, entry.name);
        if (!fs.existsSync(target)) fs.renameSync(source, target);
      }
    }
  };
  visit(root);
}

function argumentValues(items, variables) {
  const out = [];
  for (const item of items || []) {
    if (typeof item === 'string') out.push(item.replace(/\$\{([^}]+)\}/g, (_, key) => variables[key] ?? ''));
    else if (item && allowed(item)) out.push(...argumentValues(Array.isArray(item.value) ? item.value : [item.value], variables));
  }
  return out;
}

async function parallel(items, limit, task, progress) {
  let next = 0, done = 0;
  const workers = Array.from({ length: Math.min(limit, items.length) }, async () => {
    while (next < items.length) {
      const index = next++;
      await task(items[index]);
      done++;
      if (progress) progress(done / Math.max(1, items.length));
    }
  });
  await Promise.all(workers);
}

async function buildOfflineLaunch(gameDir, instance, username, ram, reportProgress = () => {}, get = fetchBytes, mcVersion = MOD_MC) {
  const FABRIC = VERSIONS[mcVersion].fabric;
  if (!OFFLINE_NAME.test(username)) throw failure('badName');
  const versionsDir = path.join(gameDir, 'versions');
  const manifestFile = path.join(versionsDir, 'version_manifest_v2.json');
  const manifestBytes = await downloadFile(META_URL, manifestFile, null, get);
  const manifest = JSON.parse(manifestBytes.toString('utf8'));
  const entry = manifest.versions?.find((version) => version.id === mcVersion);
  if (!entry?.url || !/^[a-f0-9]{40}$/i.test(entry.sha1 || '')) throw failure('noVersion');
  const baseFolder = path.join(versionsDir, mcVersion);
  const baseFile = path.join(baseFolder, `${mcVersion}.json`);
  const baseBytes = await downloadFile(entry.url, baseFile, { sha1: entry.sha1 }, get);
  const base = JSON.parse(baseBytes.toString('utf8'));
  const client = base.downloads?.client;
  if (!client?.url || !/^[a-f0-9]{40}$/i.test(client.sha1 || '')) throw failure('noVersion');
  const clientTarget = childPath(baseFolder, `${mcVersion}.jar`);
  const assetIndex = base.assetIndex;
  if (!assetIndex?.url || !assetIndex?.id) throw failure('noVersion');
  const assetsDir = path.join(gameDir, 'assets');
  const assetIndexFile = path.join(assetsDir, 'indexes', `${assetIndex.id}.json`);
  const nativeDir = path.join(instance, 'natives', `${mcVersion}-${process.platform}-${process.arch}-v2`);
  fs.mkdirSync(nativeDir, { recursive: true });

  const libraries = [...(base.libraries || []), ...(FABRIC.libraries || [])].filter(allowed);
  const artifacts = libraries.flatMap((library) => {
    const found = [];
    const artifact = library.downloads?.artifact || (library.downloads?.classifiers ? null : mavenArtifact(library));
    if (artifact?.path && artifact.url) found.push({ artifact, native: nativeArtifact(artifact) });
    // bis 1.18 stehen die nativen Dateien als eigene „classifiers“ daneben
    const key = library.natives?.[osName()]?.replace('${arch}', process.arch === 'ia32' ? '32' : '64');
    const native = key && library.downloads?.classifiers?.[key];
    if (native?.path && native.url) found.push({ artifact: native, native: true });
    return found;
  });
  const nativeJars = artifacts.filter((item) => item.native);
  // ab 26.x packt das Spiel seine nativen Dateien selbst aus (Unterordner je Bibliothek): dann gehören ihre Jars in den Klassenpfad
  const selfExtract = JSON.stringify(base.arguments?.jvm || []).includes('${natives_directory}/');
  const classpathJars = [...new Set(artifacts.filter((item) => !nativeClassifier(item.artifact) || (selfExtract && item.native)).map((item) => childPath(path.join(gameDir, 'libraries'), item.artifact.path)))];
  classpathJars.push(clientTarget);

  const indexInfo = { sha1: assetIndex.sha1, size: assetIndex.size };
  const indexBytes = await downloadFile(assetIndex.url, assetIndexFile, indexInfo, get);
  const index = JSON.parse(indexBytes.toString('utf8'));
  const objects = Object.entries(index.objects || {}).map(([name, object]) => ({ name, ...object })).filter((object) => /^[a-f0-9]{40}$/i.test(object.hash || ''));
  const logging = base.logging?.client?.file;
  const jobs = [
    { run: () => downloadFile(client.url, clientTarget, client, get) },
    ...artifacts.map(({ artifact }) => ({ run: () => downloadFile(artifact.url, childPath(path.join(gameDir, 'libraries'), artifact.path), artifact, get) })),
    ...(logging?.url ? [{ run: () => downloadFile(logging.url, path.join(assetsDir, 'log_configs', logging.id), logging, get) }] : []),
    ...objects.map((object) => ({ run: () => downloadFile(`https://resources.download.minecraft.net/${object.hash.slice(0, 2)}/${object.hash}`, path.join(assetsDir, 'objects', object.hash.slice(0, 2), object.hash), { sha1: object.hash, size: object.size }, get) })),
  ];
  reportProgress(0);
  await parallel(jobs, 12, (job) => job.run(), (ratio) => reportProgress(Math.round(ratio * 82)));
  for (const jar of nativeJars) {
    const archive = childPath(path.join(gameDir, 'libraries'), jar.artifact.path);
    const stamp = path.join(nativeDir, `${sha1(fs.readFileSync(archive))}.ready`);
    if (fs.existsSync(stamp)) continue;
    try {
      const tar = process.platform === 'win32' ? path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'tar.exe') : 'tar';
      execFileSync(tar, ['-xf', archive, '-C', nativeDir], { stdio: 'pipe', windowsHide: true });
      flattenNativeLibraries(nativeDir);
      fs.writeFileSync(stamp, 'ready');
    } catch (error) {
      throw Object.assign(failure('nativeExtract'), { message: `${jar.artifact.path}: ${error.stderr?.toString().trim() || error.message}` });
    }
  }
  flattenNativeLibraries(nativeDir);

  const versionId = FABRIC.id;
  const variables = {
    auth_player_name: username, version_name: versionId, game_directory: instance,
    assets_root: assetsDir, assets_index_name: assetIndex.id, auth_uuid: offlineUuid(username),
    auth_access_token: '0', user_type: 'legacy', version_type: 'Aetheris',
    clientid: '', auth_xuid: '', resolution_width: '1280', resolution_height: '720',
    natives_directory: nativeDir, launcher_name: 'Aetheris Launcher', launcher_version: '1',
    classpath: classpathJars.join(path.delimiter), path: logging ? path.join(assetsDir, 'log_configs', logging.id) : '',
  };
  const jvm = [...argumentValues(base.arguments?.jvm, variables), ...argumentValues(FABRIC.arguments?.jvm, variables)];
  if (!jvm.some((arg) => arg === '-cp' || arg === '-classpath')) jvm.push('-cp', variables.classpath);
  jvm.unshift(`-Xmx${ram}G`, '-Xms1G');
  const gameArgs = argumentValues(base.arguments?.game, variables);
  const args = [...jvm, FABRIC.mainClass, ...gameArgs];
  reportProgress(86);
  return { args, cwd: instance, username, uuid: variables.auth_uuid };
}

/* Programmordner der Store-App laut Windows: '' wenn keiner da ist, null wenn die Abfrage scheitert */
function storeLocation(run = execFileSync) {
  try {
    return run('powershell.exe', ['-NoProfile', '-NonInteractive', '-Command', `(Get-AppxPackage -Name ${STORE_APP.split('_')[0]}).InstallLocation`],
      { encoding: 'utf8', timeout: 15000, windowsHide: true, stdio: ['ignore', 'pipe', 'ignore'] }).trim();
  } catch { return null; }
}

/* Offiziellen Minecraft Launcher finden. Nur dieser übernimmt Anmeldung und Spielstart.
   { broken: true }: Windows kennt die Store-App noch, aber ihre Dateien fehlen. */
function findLauncher(env = process.env, exists = fs.existsSync, location = storeLocation) {
  let broken = false;
  if (env.LOCALAPPDATA && exists(path.join(env.LOCALAPPDATA, 'Packages', STORE_APP))) {
    // Der Datenordner bleibt auch liegen, wenn die Programmdateien gelöscht wurden
    const dir = location();
    if (dir === null || (dir && exists(path.join(dir, 'AppxManifest.xml')))) {
      return { command: 'explorer.exe', args: [`shell:AppsFolder\\${STORE_APP}!Minecraft`] };
    }
    broken = true;
  }
  const exe = [
    path.join(env['ProgramFiles(x86)'] || 'C:\\Program Files (x86)', 'Minecraft Launcher', 'MinecraftLauncher.exe'),
    'C:\\XboxGames\\Minecraft Launcher\\Content\\Minecraft.exe',
  ].find((file) => exists(file));
  if (exe) return { command: exe, args: [] };
  return broken ? { broken: true } : null;
}

module.exports = { javaPlatform, VERSIONS, SCENES, versionList, liteVersion, prepareLite, installJava, BUNDLE, modVersion, saveBackend, MODRINTH, HMI, NEA, installShaders, installHmi, installNea, MOD_MC, FABRIC, instanceDir, bundleJars, installMod, installFabric, prepare, prepareOffline, buildOfflineLaunch, offlineUsername, offlineUuid, findJava, FOLDERS, defaultGameDir, listVersions, maxRam, cleanSettings, readSettings, writeJson, saveProfile, saveClientConfig, findLauncher };
