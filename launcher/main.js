'use strict';
const { app, BrowserWindow, dialog, ipcMain, shell } = require('electron');
const { spawn } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const mc = require('./lib/minecraft.js');
const update = require('./lib/update.js');
const report = require('./lib/report.js');

if (process.env.WV_USER_DATA) app.setPath('userData', process.env.WV_USER_DATA); // für Tests

const PAGE = path.join(__dirname, 'ui', 'index.html');
const settingsFile = () => path.join(app.getPath('userData'), 'settings.json');
let settings;
let win;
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
    newLauncher = app.isPackaged || process.env.WV_UPDATE_TEST ? await update.updateLauncher(manifest, cacheDir(), VERSION) : null;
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
    accounts: settings.accounts || [],
    currentAccount: settings.currentAccount || null,
    gameDirExists: fs.existsSync(settings.gameDir),
    maxRam: mc.maxRam(os.totalmem()),
    // Schnelle Prüfung ohne Windows-Abfrage; ob die App wirklich da ist, klärt „Spielen“
    launcherFound: Boolean(mc.findLauncher(process.env, fs.existsSync, () => null)),
    modReady: Boolean(mc.bundleJars()),
    modMc: mc.MOD_MC,
    modVersion: modNow()?.version ?? mc.modVersion(bundleNow()),
    appVersion: VERSION,
    updates,
    canSend: Boolean(release.server),
  };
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

/* TLauncher Auto-Login aktivieren, damit Minecraft direkt ohne Login-Bildschirm startet */
mc.enableTlauncherAutoLogin = function() {
  const tlauncherProps = path.join(process.env.APPDATA || path.join(process.env.USERPROFILE, 'AppData', 'Roaming'), '.tlauncher', 'legacy', 'Minecraft', 'tl.properties');
  try {
    const content = fs.readFileSync(tlauncherProps, 'utf8');
    const updated = content.replace(/^login\.auto=false$/m, 'login.auto=true');
    if (updated !== content) {
      fs.writeFileSync(tlauncherProps, updated);
    }
  } catch { /* TLauncher nicht installiert oder Eigenschaften nicht lesbar */ }
};

/* Nur die eigene Seite darf die Brücke benutzen */
function handle(channel, fn) {
  ipcMain.handle(channel, (event, ...args) => {
    if (event.senderFrame?.url.split(/[?#]/)[0] !== pathToFileURL(PAGE).href) throw new Error('forbidden');
    return fn(...args);
  });
}

handle('state', snapshot);
handle('save', (patch) => { store(patch && typeof patch === 'object' ? patch : {}); return snapshot(); });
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
  const target = path.join(settings.gameDir, mc.FOLDERS[key]);
  if (!fs.existsSync(target) || !fs.statSync(target).isDirectory()) return { error: 'noFolder' };
  return (await shell.openPath(target)) ? { error: 'noFolder' } : { ok: true };
});
handle('play', async () => {
  const launcher = mc.findLauncher();
  if (!launcher) return { error: 'noLauncher' };
  if (launcher.broken) return { error: 'brokenLauncher' };
  const progress = (pct, step) => win?.webContents.send('progress', { percent: pct, step });
  try {
    // Bei TLauncher wird automatisch dessen Spielverzeichnis verwendet,
    // damit Mods, Profil und Konfiguration dort landen, wo der Client sie lädt.
    if (launcher.isTLauncher) {
      const tlauncherGameDir = mc.tlauncherGameDir(process.env);
      settings = mc.cleanSettings({ ...settings, gameDir: tlauncherGameDir });
    } else {
      settings = mc.cleanSettings({ ...settings, gameDir: settings.gameDir });
    }
    mc.writeJson(settingsFile(), settings);
    const instance = mc.prepare(settings.gameDir, settings, bundleNow(), { update: modNow()?.file ?? null, server: release.server });
    progress(40, 'modReady');
    // Phase 2: Shader-Installation (Sodium, Iris, Complementary von Modrinth)
    await mc.installShaders(instance, settings); // Sodium, Iris und Complementary von Modrinth (je nach Variante)
    progress(70, 'shadersReady');
    // Phase 2.1: TLauncher Auto-Login aktivieren, damit Minecraft direkt startet
    if (launcher.isTLauncher) {
      try { mc.enableTlauncherAutoLogin(); } catch (_) {}
    }
    // Phase 3: Minecraft-Prozess starten
    progress(90, 'starting');
    return new Promise((resolve) => {
      const child = spawn(launcher.command, launcher.args, { detached: true, stdio: 'ignore', cwd: path.dirname(launcher.command) });
      child.once('error', () => { progress(0, 'error'); resolve({ error: 'noLauncher' }); });
      child.once('spawn', () => { child.unref(); progress(100, 'started'); resolve({ ok: true }); });
    });
  } catch (error) {
    progress(0, 'error');
    log('Spielstart:', error.code || '', error.message);
    return { error: ['noVersion', 'noProfiles', 'badProfiles', 'noBundle', 'shaderDownload', 'write'].includes(error.code) ? error.code : 'write' };
  }
});
handle('splash', async () => {
  // Signal that the mod should show the WhiteVisuals splash screen
  const instanceDir = mc.instanceDir(settings.gameDir);
  const ready = fs.existsSync(path.join(instanceDir, 'whitevisuals', 'shaders-ready'));
  return { splashReady: ready };
});
handle('accounts.get', async () => {
  return data.accounts || [];
});
handle('accounts.set', async (accounts) => {
  settings.accounts = accounts;
  mc.writeJson(settingsFile(), settings);
  return { ok: true };
});
handle('accounts.add', async (account) => {
  const accounts = await handle('accounts.get');
  accounts.push(account);
  await handle('accounts.set', accounts);
  return { ok: true };
});
handle('accounts.delete', async (accountName) => {
  const accounts = await handle('accounts.get');
  const filtered = accounts.filter((acc) => acc.name !== accountName);
  await handle('accounts.set', filtered);
  return { ok: true };
});

const collectReport = () => report.zip(report.collect({
  instance: mc.instanceDir(settings.gameDir), launcherLog: logFile(),
  system: { launcher: VERSION, mod: modNow()?.version ?? mc.modVersion(bundleNow()), variant: settings.variant, shaders: settings.shaders, ramGB: settings.ram },
}));
handle('exportReport', async () => {
  const name = `whitevisuals-report-${new Date().toISOString().slice(0, 10)}.zip`;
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
    type: 'question', buttons: german ? ['Abbrechen', 'Senden'] : ['Cancel', 'Send'], defaultId: 0, cancelId: 0, title: 'WhiteVisuals',
    message: german ? 'Fehlerbericht an WhiteVisuals senden?' : 'Send the error report to WhiteVisuals?',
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
    width: 1180, height: 740, minWidth: 940, minHeight: 620, frame: false, show: false, backgroundColor: '#000000', title: 'WhiteVisuals Launcher',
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
  app.whenReady().then(() => {
    settings = mc.readSettings(settingsFile());
    log('Start', VERSION);
    createWindow();
    checkUpdates();
    setInterval(checkUpdates, 6 * 3600e3).unref();
  });
  app.on('window-all-closed', () => app.quit());
}