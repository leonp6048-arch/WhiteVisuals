/* Alles rund um die Minecraft-Installation. Reines Node, ohne Electron, damit test/check.js es prüfen kann. */
'use strict';
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { execFileSync } = require('node:child_process');
const { COSMETICS, shopItem, DEFAULT_LOOK } = require('../../js/logic.js');

const LANGS = ['de', 'en', 'uk', 'ru'];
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
    // Shop-Stücke werden erst gespeichert, wenn ein Konto-Server den Besitz bestätigen kann
    if (ids.includes(input.look?.[slot]) && !shopItem(input.look[slot])) look[slot] = input.look[slot];
  }
  return {
    gameDir: typeof input.gameDir === 'string' && path.isAbsolute(input.gameDir) ? input.gameDir : defaultGameDir(),
    ram: Number.isInteger(input.ram) ? Math.min(limit, Math.max(1, input.ram)) : Math.min(4, limit),
    lang: LANGS.includes(input.lang) ? input.lang : 'en',
    theme: input.theme === 'light' ? 'light' : 'dark',
    shaders: input.shaders !== false,
    variant: input.variant === 'noshaders' ? 'noshaders' : 'full',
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

/* ---------- WhiteVisuals-Mod ---------- */

const MOD_MC = '1.21.11';
const FABRIC = require(`./fabric-${MOD_MC}.json`);
const BUNDLE = path.join(__dirname, '..', 'bundle', MOD_MC);
/* Version aus dem Namen der mitgelieferten Mod-Datei */
const modVersion = (bundle = BUNDLE) => /^whitevisuals-([\d.]+?)\.jar$/.exec((bundleJars(bundle) || []).find((n) => n.startsWith('whitevisuals-')) || '')?.[1] || '0.0.0';
const instanceDir = (gameDir) => {
  // Bei TLauncher Legacy nutzen wir direkt den game-Ordner, damit Mods in /mods landen
  // und vom Launcher ohne Profil-Umschaltung gefunden werden.
  if (gameDir.includes('.tlauncher')) return gameDir;
  return path.join(gameDir, 'whitevisuals', `instance-${MOD_MC}`);
};

/* Die Jars aus dem Bundle oder null, solange der Mod nicht gebaut wurde */
function bundleJars(bundle = BUNDLE) {
  let jars;
  try { jars = fs.readdirSync(bundle).filter((name) => name.endsWith('.jar')); } catch { return null; }
  return ['whitevisuals-', 'fabric-api-'].every((prefix) => jars.some((name) => name.startsWith(prefix))) ? jars : null;
}

/* Eigene Spiel-Instanz, damit fremde Mods im normalen mods-Ordner nicht stören.
   Gibt den Instanz-Ordner zurück oder null, wenn der Mod noch nicht gebaut wurde. */
function installMod(gameDir, bundle = BUNDLE, update = null) {
  const jars = bundleJars(bundle);
  if (!jars) return null;
  // eine geladene, neuere Mod-Datei ersetzt die mitgelieferte
  const sources = jars.map((name) => (update && name.startsWith('whitevisuals-') ? update : path.join(bundle, name)));
  const names = sources.map((file) => path.basename(file));
  const instance = instanceDir(gameDir);
  const mods = path.join(instance, 'mods');
  fs.mkdirSync(mods, { recursive: true });
  // Nur ältere Fassungen der zwei eigenen Jars entfernen; selbst hinzugefügte Mods bleiben
  for (const name of fs.readdirSync(mods)) {
    if (/^(whitevisuals|fabric-api)-.*\.jar$/.test(name) && !names.includes(name)) fs.rmSync(path.join(mods, name));
  }
  for (const [i, file] of sources.entries()) fs.copyFileSync(file, path.join(mods, names[i]));
  return instance;
}

/* Legt die Fabric-Version an, falls sie fehlt. Die Bibliotheken lädt der Minecraft Launcher selbst. */
function installFabric(gameDir) {
  const file = path.join(gameDir, 'versions', FABRIC.id, `${FABRIC.id}.json`);
  try {
    if (JSON.parse(fs.readFileSync(file, 'utf8')).mainClass) return FABRIC.id;
  } catch { /* fehlt oder beschädigt: neu schreiben */ }
  writeJson(file, FABRIC);
  return FABRIC.id;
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

/* Legt im offiziellen Launcher oder TLauncher das Profil „WhiteVisuals“ an. Fremde Profile bleiben unverändert.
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
      ...old, gameDir: instance, name: 'WhiteVisuals', type: 'custom', icon: old.icon ?? 'Quartz_Block',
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
   Eigenständige Projekte, nicht Teil von WhiteVisuals: der Launcher lädt die offiziellen Dateien direkt von Modrinth.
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

/* Programmordner der Store-App laut Windows: '' wenn keiner da ist, null wenn die Abfrage scheitert */
function storeLocation(run = execFileSync) {
  try {
    return run('powershell.exe', ['-NoProfile', '-NonInteractive', '-Command', `(Get-AppxPackage -Name ${STORE_APP.split('_')[0]}).InstallLocation`],
      { encoding: 'utf8', timeout: 15000, windowsHide: true, stdio: ['ignore', 'pipe', 'ignore'] }).trim();
  } catch { return null; }
}

/* ---------- Launcher-Suche ---------- */

/* Offiziellen Minecraft Launcher finden: Legacy Launcher, Desktop-App oder Store-App.
   Gibt null zurück, wenn keiner gefunden wird.
   Für die Store-App wird 'explorer.exe' mit dem minecraft:-Protokoll zurückgegeben.
   Liefert { broken: true }, wenn die Store-App existiert, aber weder sie noch ein
   Desktop-Launcher startbar sind. */
function findLauncher(env = process.env, exists = fs.existsSync, run = execFileSync) {
  if (process.platform !== 'win32') return null;

  const localAppData = env.LOCALAPPDATA;
  const programFilesX86 = env['ProgramFiles(x86)'] || 'C:\\Program Files (x86)';

  let storeBroken = false;

  // 1. Legacy Launcher (TLauncher legacy): liegt in AppData\Roaming\.tlauncher
  //    PRÄFERENZ: User will explizit den Legacy Launcher nutzen
  const roaming = env.APPDATA;
  if (roaming) {
    const llPath = path.join(roaming, '.tlauncher', 'legacy', 'Minecraft', 'LL.exe');
    if (exists(llPath)) {
      return { command: llPath, args: [], isTLauncher: true };
    }
  }

  // 2. Microsoft Store App prüfen
  if (localAppData) {
    const storeData = path.join(localAppData, 'Packages', STORE_APP);
    if (exists(storeData)) {
      const storeLoc = storeLocation(run) || storeData;
      if (exists(path.join(storeLoc, 'AppxManifest.xml'))) {
        return { command: 'explorer.exe', args: ['minecraft:'], isStore: true };
      }
      storeBroken = true; // Store-App vorhanden, aber nicht startbar
    }
  }

  // 3. Desktop-App (Minecraft Launcher)
  if (programFilesX86) {
    const desktop = path.join(programFilesX86, 'Minecraft Launcher', 'MinecraftLauncher.exe');
    if (exists(desktop)) {
      return { command: desktop, args: [], isTLauncher: false };
    }
  }

  return storeBroken ? { broken: true } : null;
}

/* ---------- Java ---------- */

/* Ein Java 21 finden: mitgeliefertes JRE, Minecraft-eigenes JRE, oder im PATH/PROGRAMFILES */
function findJava(env = process.env, exists = fs.existsSync, platform = process.platform) {
  const candidates = [];
  if (env.JAVA_HOME) candidates.push(path.join(env.JAVA_HOME, 'bin', platform === 'win32' ? 'java.exe' : 'java'));
  if (platform === 'win32') {
    const pf = env['ProgramFiles'] || 'C:\\Program Files';
    for (const vendor of ['Java', 'Eclipse Adoptium', 'Microsoft', 'Zulu', 'BellSoft', 'Amazon Corretto']) {
      try {
        for (const name of fs.readdirSync(path.join(pf, vendor))) candidates.push(path.join(pf, vendor, name, 'bin', 'java.exe'));
      } catch { /* nicht vorhanden */ }
    }
  }
  const found = candidates.find((file) => exists(file));
  return found || 'java';
}

/* ---------- Launcher-Suche ---------- */

/* Offiziellen Minecraft Launcher finden: Desktop-App oder Store-App.
   Gibt null zurück, wenn keiner gefunden wird.
   Für die Store-App wird 'explorer.exe' mit dem minecraft:-Protokoll zurückgegeben.
   Liefert { broken: true }, wenn die Store-App existiert, aber weder sie noch ein
   Desktop-Launcher startbar sind. */
function findLauncher(env = process.env, exists = fs.existsSync, run = execFileSync) {
  if (process.platform !== 'win32') return null;

  const localAppData = env.LOCALAPPDATA;
  const programFilesX86 = env['ProgramFiles(x86)'] || 'C:\\Program Files (x86)';

  let storeBroken = false;

  // 1. Legacy Launcher (TLauncher legacy): liegt in AppData\Roaming\.tlauncher
  //    PRÄFERENZ: User will explizit den Legacy Launcher nutzen
  const roaming = env.APPDATA;
  if (roaming) {
    const llPath = path.join(roaming, '.tlauncher', 'legacy', 'Minecraft', 'LL.exe');
    if (exists(llPath)) {
      return { command: llPath, args: [], isTLauncher: true };
    }
  }

  // 2. Microsoft Store App prüfen
  if (localAppData) {
    const storeData = path.join(localAppData, 'Packages', STORE_APP);
    if (exists(storeData)) {
      const storeLoc = storeLocation(run) || storeData;
      if (exists(path.join(storeLoc, 'AppxManifest.xml'))) {
        return { command: 'explorer.exe', args: ['minecraft:'], isStore: true };
      }
      storeBroken = true; // Store-App vorhanden, aber nicht startbar
    }
  }

  // 3. Desktop-App (Minecraft Launcher)
  if (programFilesX86) {
    const desktop = path.join(programFilesX86, 'Minecraft Launcher', 'MinecraftLauncher.exe');
    if (exists(desktop)) {
      return { command: desktop, args: [], isTLauncher: false };
    }
  }

  return storeBroken ? { broken: true } : null;
}

/* Spielverzeichnis des TLauncher Legacy: .tlauncher/legacy/Minecraft/game */
function tlauncherGameDir(env = process.env) {
  const roaming = env.APPDATA || path.join(env.USERPROFILE, 'AppData', 'Roaming');
  return path.join(roaming, '.tlauncher', 'legacy', 'Minecraft', 'game');
}

module.exports = { BUNDLE, modVersion, saveBackend, MODRINTH, installShaders, MOD_MC, FABRIC, instanceDir, bundleJars, installMod, installFabric, prepare, FOLDERS, defaultGameDir, tlauncherGameDir, listVersions, maxRam, cleanSettings, readSettings, writeJson, saveProfile, saveClientConfig, findJava, findLauncher };
