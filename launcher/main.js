'use strict';
const { app, BrowserWindow, dialog, ipcMain, nativeImage, safeStorage, shell } = require('electron');
const { spawn } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const mc = require('./lib/minecraft.js');
const update = require('./lib/update.js');
const report = require('./lib/report.js');
const account = require('./lib/account.js');
const microsoft = require('./lib/microsoft.js');
const workshop = require('./lib/workshop.js');
const gameFriends = require('./lib/friends.js');
const profile = require('./lib/profile.js');

// Bis 1.6.8 hieß die App „WhiteVisuals Launcher“: wer den Ordner schon hat, behält ihn (Anmeldung, Einstellungen, Minecraft)
const oldData = path.join(app.getPath('appData'), 'WhiteVisuals Launcher');
app.setPath('userData', process.env.WV_USER_DATA || (fs.existsSync(oldData) ? oldData : path.join(app.getPath('appData'), 'AetherisClient'))); // WV_USER_DATA für Tests

const PAGE = path.join(__dirname, 'ui', 'index.html');
const settingsFile = () => path.join(app.getPath('userData'), 'settings.json');
let settings;
let win;
let minecraftProcess = null;
let preparingMinecraft = false;
// WV_RELEASE nur für Tests aus dem Quellordner; die installierte App liest immer ihre eigene release.json
const release = update.readRelease((!app.isPackaged && process.env.WV_RELEASE) || path.join(__dirname, 'release.json'));
const { version: VERSION } = require('./package.json'); // app.getVersion() meldet in Testläufen die Electron-Version
const cacheDir = () => path.join(app.getPath('userData'), 'updates');
const logFile = () => path.join(app.getPath('userData'), 'launcher.log');
/* Stand der Updates für die Oberfläche: off | checking | current | offline | invalid | ready (neuer Launcher) */
let updates = { state: release.updateUrl && release.publicKey ? 'checking' : 'off', mod: null, launcher: null };
let newLauncher = null;

/* Kleines eigenes Protokoll (höchstens ~200 KB), landet im Fehlerbericht */
function log(...parts) {
  try {
    const file = logFile();
    if (fs.existsSync(file) && fs.statSync(file).size > 200000) fs.renameSync(file, `${file}.old`);
    fs.appendFileSync(file, `${new Date().toISOString()} ${parts.join(' ')}\n`);
  } catch { /* ohne Protokoll weiter */ }
}

/* ---------- Aetheris-Konto ---------- */
const sessionFile = () => path.join(app.getPath('userData'), 'session.bin');
/* Mit der Windows-Anmeldung verschlüsselt; ohne Verschlüsselung bleibt die Sitzung nur im Speicher */
async function saveSession(token) {
  if (!token) return account.writeSession(sessionFile(), null);
  if (!await safeStorage.isAsyncEncryptionAvailable()) return;
  const data = await safeStorage.encryptStringAsync(token);
  account.writeSession(sessionFile(), token, () => data);
}
async function loadSession() {
  try {
    const opened = await safeStorage.decryptStringAsync(fs.readFileSync(sessionFile()));
    const text = typeof opened === 'string' ? opened : opened?.result;
    return account.readSession(sessionFile(), () => text);
  } catch {
    return null;
  }
}
let session = { token: null, me: null, beta: false, state: 'out' }; // out | checking | in | offline
let player = null; // Spieler-Sitzung dieses Kontos für Freunde: { token, uuid, name }
let msLogin = null; // laufende Microsoft-Anmeldung: { userCode, url, cancelled }

const api = (method, route, body) => account.call(release.server, method, route, { token: session.token, body });

/* Freunde gehören zum Spieler des Kontos; dessen Token wird bei Bedarf geholt und einmal erneuert */
const newPlayer = () => api('POST', '/api/me/player');
async function playerApi(method, route, body) {
  for (let retry = false; ; retry = true) {
    player ??= await newPlayer();
    try { return await account.call(release.server, method, route, { token: player.token, body }); } catch (error) {
      if (error.code !== 'expired' || retry) throw error;
      player = null;
    }
  }
}

/* Konto neu laden; abgelaufene Anmeldung = abmelden, ohne Netz = letzter Stand bleibt */
async function refreshAccount() {
  if (!session.token) return;
  try {
    const [me, health] = await Promise.all([api('GET', '/api/me'), api('GET', '/api/health').catch(() => null)]);
    session = { ...session, me, beta: health?.payments === 'beta', state: 'in' };
    // Look vom Konto übernehmen: was auf der Website oder im Spiel gewählt wurde, gilt auch hier
    if (me.look && Object.keys(me.look).length) store({ look: { ...settings.look, ...me.look } });
  } catch (error) {
    if (error.code === 'expired') { signOut(); return; }
    session = { ...session, state: session.me ? 'in' : 'offline' };
  }
  publish();
}

function signOut() {
  session = { token: null, me: null, beta: false, state: 'out' };
  player = null;
  saveSession(null).catch(() => {});
}

const bundleNow = () => mc.BUNDLE;
const modNow = () => update.cachedMod(cacheDir(), { bundled: mc.modVersion(bundleNow()), minecraft: mc.MOD_MC });

async function checkUpdates() {
  if (updates.state === 'off') return;
  updates = { ...updates, state: 'checking' };
  publish();
  try {
    const manifest = await update.fetchManifest(release);
    const current = modNow()?.version ?? mc.modVersion(bundleNow());
    const fresh = await update.updateMod(manifest, cacheDir(), { current, minecraft: mc.MOD_MC });
    if (fresh) log('Mod-Update geladen:', fresh);
    // Launcher-Update gibt es nur als Windows-Installer; macOS/Linux laden die neue Version von der Website
    newLauncher = (app.isPackaged && process.platform === 'win32') || process.env.WV_UPDATE_TEST ? await update.updateLauncher(manifest, cacheDir(), VERSION) : null;
    updates = { state: newLauncher ? 'ready' : 'current', mod: modNow()?.version ?? null, launcher: newLauncher?.version ?? null };
  } catch (error) {
    log('Update-Prüfung:', error.code || '', error.message);
    updates = { ...updates, state: error.code === 'offline' ? 'offline' : 'invalid' };
  }
  publish();
}

function publish() {
  win?.webContents.send('changed');
}

function snapshot() {
  return {
    settings,
    gameDirExists: fs.existsSync(settings.gameDir),
    maxRam: mc.maxRam(os.totalmem()),
    // fehlt Java, lädt „Spielen“ es selbst von Mojang (Windows, macOS, Linux)
    launcherFound: Boolean(mc.javaPlatform()) || Boolean(mc.findJava(settings.gameDir, mc.VERSIONS[settings.version].java)),
    offlineUsername: mc.offlineUsername(settings.gameDir, settings.offlineUsername),
    versions: mc.versionList(),
    modReady: Boolean(mc.versionList().find((v) => v.id === settings.version)?.ready),
    modMc: settings.version,
    modVersion: settings.version === mc.MOD_MC ? modNow()?.version ?? mc.modVersion(bundleNow()) : mc.liteVersion(settings.version),
    appVersion: VERSION,
    updates,
    canSend: Boolean(release.server),
    profile: profile.read(mc.instanceDir(settings.gameDir)),
    steve: profile.steve([settings.gameDir, mc.defaultGameDir()]),
    account: { state: session.state, me: session.me, beta: session.beta, mayPlay: account.mayPlay(session.me) },
    server: release.server,
    ms: { setUp: Boolean(release.msClientId), pending: msLogin && !msLogin.cancelled ? { userCode: msLogin.userCode, url: msLogin.url } : null },
  };
}

/* Look auch im Konto speichern (Website und Spiel sehen ihn); ohne Netz nur lokal */
function syncLook() {
  if (session.token) api('PUT', '/api/me', { look: settings.look }).then((me) => { session.me = me; }).catch(() => {});
}

function store(patch) {
  // Den Spielordner ändert nur der Ordner-Dialog, nie die Oberfläche selbst.
  settings = mc.cleanSettings({ ...settings, ...patch, gameDir: settings.gameDir });
  mc.writeJson(settingsFile(), settings);
  // Gibt es die Instanz schon, bekommt der Mod Sprache und Cosmetics sofort.
  const instance = mc.instanceDir(settings.gameDir);
  if (fs.existsSync(instance)) {
    try { mc.saveClientConfig(instance, settings); } catch { /* wird beim nächsten „Spielen“ nachgeholt */ }
  }
}

/* Nur die eigene Seite darf die Brücke benutzen */
function handle(channel, fn) {
  ipcMain.handle(channel, (event, ...args) => {
    if (event.senderFrame?.url.split(/[?#]/)[0] !== pathToFileURL(PAGE).href) throw new Error('forbidden');
    return fn(...args);
  });
}

handle('state', snapshot);
handle('save', (patch) => {
  store(patch && typeof patch === 'object' ? patch : {});
  if (patch?.look) syncLook();
  return snapshot();
});
handle('chooseDir', async () => {
  const result = await dialog.showOpenDialog(win, { defaultPath: settings.gameDir, properties: ['openDirectory'] });
  if (!result.canceled && result.filePaths[0]) {
    settings = mc.cleanSettings({ ...settings, gameDir: result.filePaths[0] });
    mc.writeJson(settingsFile(), settings);
  }
  return snapshot();
});
handle('open', async (key) => {
  if (!Object.hasOwn(mc.FOLDERS, key)) return { error: 'noFolder' };
  const instance = mc.instanceDir(settings.gameDir, settings.version);
  const base = key === 'game' && !fs.existsSync(instance) ? settings.gameDir : instance;
  const target = path.join(base, mc.FOLDERS[key]);
  if (key === 'logs' && !fs.existsSync(target)) {
    return (await shell.openPath(fs.existsSync(logFile()) ? logFile() : app.getPath('userData'))) ? { error: 'noFolder' } : { ok: true };
  }
  if (!fs.existsSync(target) || !fs.statSync(target).isDirectory()) return { error: 'noFolder' };
  return (await shell.openPath(target)) ? { error: 'noFolder' } : { ok: true };
});
async function signIn(route, body) {
  try {
    const result = await account.call(release.server, 'POST', route, { body });
    player = null;
    session = { token: result.token, me: result.me, beta: false, state: 'in' };
    try { await saveSession(result.token); } catch { /* nur für diese Sitzung */ }
    await refreshAccount();
    return { ok: true };
  } catch (error) {
    return { error: error.code || 'offline' };
  }
}
handle('login', (login, password) => signIn('/api/auth/login', { login: String(login || ''), password: String(password || '') }));
/* Nur Name und Passwort; die Zustimmung kommt aus dem Häkchen im Formular */
handle('register', (name, password, terms) => signIn('/api/auth/register', { name: String(name || ''), password: String(password || ''), termsAccepted: terms === true }));
handle('deleteAccount', async (password) => {
  try { await api('DELETE', '/api/me', { password: String(password || '') }); } catch (error) { return { error: error.code || 'offline' }; }
  signOut();
  return { ok: true };
});
handle('logout', async () => {
  try { await api('POST', '/api/auth/logout'); } catch { /* lokal trotzdem abmelden */ }
  signOut();
  return snapshot();
});
handle('refreshAccount', async () => { await refreshAccount(); return snapshot(); });
handle('website', (hash) => shell.openExternal(`${release.site}/${/^(#[\w-]*|[a-z]+\.html)$/.test(hash) ? hash : ''}`));
/* Freunde: Liste, hinzufügen (Anfrage an den Aetheris-Namen), annehmen, ablehnen oder entfernen. Jede Antwort enthält die neue Liste vom Server
   (friends, nur mit Konto) und die des Spiels (local, geht ohne Konto); das laufende Spiel liest seine Datei von selbst neu. */
const cleanUuid = (uuid) => String(uuid).replace(/[^0-9a-f-]/gi, '');
const FRIENDS = {
  list: () => ['GET', '/api/mc/friends'],
  add: (name) => ['POST', '/api/mc/friends/request', { name: String(name || '').trim() }],
  accept: (uuid) => ['POST', '/api/mc/friends/accept', { uuid: cleanUuid(uuid) }],
  remove: (friend) => ['DELETE', `/api/mc/friends/${cleanUuid(friend?.uuid)}`],
};
handle('friends', async (action, value) => {
  if (!Object.hasOwn(FRIENDS, action)) return { error: 'server' };
  const instance = mc.instanceDir(settings.gameDir);
  let result = {};
  if (session.token && (action !== 'remove' || value?.uuid)) {
    try { result = await playerApi(...FRIENDS[action](value)); } catch (error) { result = { error: error.code || 'offline' }; }
  }
  try {
    if (action === 'add' && !['self', 'limit'].includes(result.error)) result.error = gameFriends.add(instance, String(value || '').trim()) ?? result.error;
    else if (action === 'remove' && !result.error) gameFriends.remove(instance, value?.name);
  } catch { result.error = 'write'; }
  return { ...result, local: gameFriends.list(instance) };
});
/* Profilbild, Banner und Skin: auswählen (action pick), entfernen (remove) oder das Modell des Skins umstellen (model) */
const PICTURES = { avatar: [256, 256], banner: [1200, 300] };
handle('profile', async (action, value) => {
  const instance = mc.instanceDir(settings.gameDir);
  try {
    if (action === 'model') profile.model(instance, value === 'slim');
    else if (action === 'remove') profile.put(instance, value, null);
    else if (action === 'pick') {
      const size = Object.hasOwn(PICTURES, value) ? PICTURES[value] : null;
      const result = await dialog.showOpenDialog(win, { properties: ['openFile'], filters: [{ name: 'PNG, JPG', extensions: size ? ['png', 'jpg', 'jpeg'] : ['png'] }] });
      if (result.canceled || !result.filePaths[0]) return snapshot();
      if (fs.statSync(result.filePaths[0]).size > 30e6) return { error: 'picture' };
      const bytes = fs.readFileSync(result.filePaths[0]);
      if (size) {
        const image = nativeImage.createFromBuffer(bytes);
        if (image.isEmpty()) return { error: 'picture' };
        profile.put(instance, value, image.crop(profile.crop(image.getSize(), ...size)).resize({ width: size[0], height: size[1], quality: 'best' }).toPNG());
      } else {
        if (!profile.isSkin(bytes) || nativeImage.createFromBuffer(bytes).isEmpty()) return { error: 'skin' };
        profile.put(instance, 'skin', bytes);
      }
    }
  } catch (error) {
    log('Profil:', error.message);
    return { error: 'write' };
  }
  return snapshot();
});
/* Werkstatt: Mods für die gewählte Minecraft-Version suchen, installieren, in den Papierkorb legen */
const MODS = {
  search: (value, net, instance, version) => workshop.search(net, version, value),
  installed: (value, net, instance, version) => ({ mods: workshop.installed(instance, version) }),
  versions: async (value, net, instance, version) => ({ files: await workshop.versions(net, [version, ...mc.versionList().filter((v) => v.ready && v.id !== version).map((v) => v.id)], value) }),
  install: async (value, net, instance, version) => ({ titles: await workshop.install(net, instance, version, value, settings) }),
  remove: async (file, net, instance, version) => { await workshop.remove(instance, version, String(file), (target) => shell.trashItem(target)); return { ok: true }; },
  page: async (url) => { if (workshop.isPage(url)) await shell.openExternal(url); return { ok: true }; },
  folder: async (value, net, instance) => {
    fs.mkdirSync(path.join(instance, 'mods'), { recursive: true });
    return (await shell.openPath(path.join(instance, 'mods'))) ? { error: 'noFolder' } : { ok: true };
  },
};
handle('mods', async (action, value) => {
  if (!Object.hasOwn(MODS, action)) return { error: 'server' };
  const version = action === 'install' && Object.hasOwn(mc.VERSIONS, value?.mc) ? value.mc : settings.version;
  try {
    return await MODS[action](value ?? {}, { get: mc.fetchBytes, server: release.server }, mc.instanceDir(settings.gameDir, version), version);
  } catch (error) {
    log('Werkstatt:', action, error.code || '', error.message);
    if (error.code === 'modBlocked' && workshop.isPage(error.page)) shell.openExternal(error.page);
    return { error: ['modOffline', 'cfSetup', 'noModFile', 'needsShaders', 'modBlocked', 'modCheck'].includes(error.code) ? error.code : 'write' };
  }
});
handle('unlink', async (uuid) => {
  try { session.me = await api('DELETE', `/api/me/players/${cleanUuid(uuid)}`); } catch (error) { return { error: error.code || 'offline' }; }
  return snapshot();
});
/* Microsoft: Code anzeigen, Seite öffnen, auf Bestätigung warten, dann das Minecraft-Konto beim Server verknüpfen */
handle('msStart', async () => {
  if (msLogin) msLogin.cancelled = true;
  let device;
  try { device = await microsoft.start(release.msClientId); } catch (error) { return { error: error.code }; }
  const current = { userCode: device.userCode, url: device.url, cancelled: false };
  msLogin = current;
  shell.openExternal(device.url);
  publish();
  (async () => {
    let result;
    try {
      const token = await microsoft.finish(release.msClientId, device, { cancelled: () => current.cancelled });
      session.me = await api('POST', '/api/me/minecraft', { token });
      result = { ok: true };
    } catch (error) {
      result = { error: error.code || 'msXbox' };
    }
    if (msLogin === current) msLogin = null;
    if (!current.cancelled) win?.webContents.send('ms-result', result);
    publish();
  })();
  return { ok: true, userCode: device.userCode, url: device.url };
});
handle('msCancel', () => { if (msLogin) msLogin.cancelled = true; msLogin = null; return snapshot(); });

handle('play', async () => {
  if (preparingMinecraft || minecraftProcess && minecraftProcess.exitCode === null) return { error: 'alreadyRunning' };
  if (!account.mayPlay(session.me)) return { error: session.me ? 'noPlan' : 'signedOut' };
  const username = mc.offlineUsername(settings.gameDir, settings.offlineUsername);
  const version = settings.version, full = version === mc.MOD_MC;
  preparingMinecraft = true;
  try {
    progress(2);
    const java = await mc.installJava(settings.gameDir, version, (percent) => progress(2 + Math.round(percent * .2)));
    progress(22);
    const instance = full ? mc.prepareOffline(settings.gameDir, settings, bundleNow(), { update: modNow()?.file ?? null, server: release.server }) : mc.prepareLite(settings.gameDir, version);
    progress(35);
    if (full) {
      // Aetheris account data is separate from the local offline Minecraft identity.
      account.writeOwned(instance, session.me, session.beta);
      let own = null;
      if (session.token) try { own = await newPlayer(); } catch (error) { log('Online-Sitzung:', error.code || ''); }
      account.writeGameSession(instance, own);
      progress(50);
      await mc.installShaders(instance, settings); // Sodium, Iris und Complementary von Modrinth (je nach Variante)
      await mc.installHmi(instance); // Hold My Items und Not Enough Animations immer; an/aus schaltet die Mod im Spiel
      await mc.installNea(instance);
    }
    progress(65);
    const launch = await mc.buildOfflineLaunch(settings.gameDir, instance, username, settings.ram,
      (percent) => progress(65 + Math.round(percent * .3)), undefined, version);
    return await new Promise((resolve) => {
      const child = spawn(java, launch.args, { cwd: launch.cwd, detached: false, stdio: ['ignore', 'pipe', 'pipe'], windowsHide: false });
      minecraftProcess = child;
      let output = '';
      let settled = false;
      const remember = (chunk) => { output = (output + chunk.toString()).slice(-12000); };
      child.stdout.on('data', remember);
      child.stderr.on('data', remember);
      child.once('error', (error) => {
        log('Minecraft starten:', error.message);
        if (!settled) { settled = true; resolve({ error: 'minecraftStart' }); }
      });
      child.once('spawn', () => {
        win?.hide();
        const stable = setTimeout(() => {
          if (settled) return;
          settled = true;
          progress(100);
          resolve({ ok: true, username });
        }, 10000);
        child.once('exit', (code, signal) => {
          clearTimeout(stable);
          const details = output.trim();
          log(`Minecraft завершилась при запуске (code=${code}, signal=${signal || 'none'}):`, details || 'без вывода');
          if (win && !win.isDestroyed()) { win.show(); win.focus(); }
          if (!settled) { settled = true; resolve({ error: 'minecraftStart' }); }
        });
      });
    });
  } catch (error) {
    log('Spielstart:', error.code || '', error.message);
    return { error: ['noVersion', 'noBundle', 'shaderDownload', 'minecraftDownload', 'nativeExtract', 'badName', 'noJava', 'javaDownload'].includes(error.code) ? error.code : 'write' };
  } finally {
    preparingMinecraft = false;
  }
});
const progress = (percent) => win?.webContents.send('progress', percent);
handle('checkUpdates', async () => { await checkUpdates(); return snapshot(); });
handle('installUpdate', async () => {
  // erneut prüfen: die Datei darf seit dem Laden nicht verändert worden sein
  if (!newLauncher || !update.intact(newLauncher.file, newLauncher.entry)) return { error: 'checksum' };
  const child = spawn(newLauncher.file, [], { detached: true, stdio: 'ignore' });
  return new Promise((resolve) => {
    child.once('error', (error) => { log('Update starten:', error.message); resolve({ error: 'write' }); });
    child.once('spawn', () => { child.unref(); resolve({ ok: true }); setTimeout(() => app.quit(), 500); });
  });
});

const collectReport = () => report.zip(report.collect({
  instance: mc.instanceDir(settings.gameDir), launcherLog: logFile(),
  system: { launcher: VERSION, mod: modNow()?.version ?? mc.modVersion(bundleNow()), variant: settings.variant, shaders: settings.shaders, ramGB: settings.ram },
}));
handle('exportReport', async () => {
  const name = `aetherisclient-report-${new Date().toISOString().slice(0, 10)}.zip`;
  const result = await dialog.showSaveDialog(win, { defaultPath: path.join(app.getPath('desktop'), name), filters: [{ name: 'ZIP', extensions: ['zip'] }] });
  if (result.canceled || !result.filePath) return { canceled: true };
  try {
    fs.writeFileSync(result.filePath, collectReport());
    shell.showItemInFolder(result.filePath);
    return { ok: true };
  } catch (error) {
    log('Bericht speichern:', error.message);
    return { error: 'write' };
  }
});
/* Senden nur nach ausdrücklicher Bestätigung in einem Systemfenster */
handle('sendReport', async () => {
  if (!release.server) return { error: 'disabled' };
  const files = report.collect({ instance: mc.instanceDir(settings.gameDir), launcherLog: logFile() });
  const german = settings.lang === 'de';
  const answer = await dialog.showMessageBox(win, {
    type: 'question', buttons: german ? ['Abbrechen', 'Senden'] : ['Cancel', 'Send'], defaultId: 0, cancelId: 0, title: 'Aetheris',
    message: german ? 'Fehlerbericht an Aetheris senden?' : 'Send the error report to Aetheris?',
    detail: `${german ? 'Zugangsdaten, Namen, Chat und Adressen werden vorher entfernt. Enthalten:' : 'Sign-in data, names, chat and addresses are removed first. Included:'}\n\n${files.map((f) => f.name).join('\n')}`,
  });
  if (answer.response !== 1) return { canceled: true };
  try {
    return { id: await report.send(release.server, collectReport()) };
  } catch (error) {
    log('Bericht senden:', error.code || '', error.message);
    return { error: error.code || 'offline' };
  }
});
ipcMain.on('window', (event, action) => {
  const target = BrowserWindow.fromWebContents(event.sender);
  if (action === 'minimize') target?.minimize();
  if (action === 'close') target?.close();
});

function createWindow() {
  win = new BrowserWindow({
    width: 1180, height: 740, minWidth: 940, minHeight: 620, frame: false, show: false, backgroundColor: '#000000', title: 'Aetheris Client',
    icon: path.join(__dirname, 'ui', 'icon.png'), // Taskleiste beim Start aus dem Quellordner; die .exe hat build/icon.ico
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: true, nodeIntegration: false },
  });
  win.once('ready-to-show', () => win.show());
  win.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  win.webContents.on('will-navigate', (event) => event.preventDefault());
  win.loadFile(PAGE);
}

if (!app.requestSingleInstanceLock()) {
  app.quit();
} else {
  app.on('second-instance', () => { if (win?.isMinimized()) win.restore(); win?.focus(); });
  process.on('uncaughtException', (error) => { log('Fehler:', error.stack || error.message); });
  app.whenReady().then(async () => {
    settings = mc.readSettings(settingsFile());
    log('Start', VERSION);
    const token = await loadSession();
    if (token) {
      session = { token, me: null, beta: false, state: 'checking' };
      refreshAccount();
    }
    createWindow();
    checkUpdates();
    setInterval(checkUpdates, 6 * 3600e3).unref();
  });
  app.on('window-all-closed', () => app.quit());
}
