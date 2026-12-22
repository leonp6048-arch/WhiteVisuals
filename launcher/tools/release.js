/* Veröffentlichen:
     node tools/release.js keygen
         einmalig: Schlüsselpaar anlegen. Der öffentliche Teil kommt in release.json, der private bleibt
         in release-keys/ (nie hochladen, sicher aufbewahren: ohne ihn keine Updates mehr).
     node tools/release.js publish
         legt Setup und Mod unter releases/v<Version>/ ab (Setup in Teilen zu 45 MB, wegen der GitHub-Grenze von 100 MB;
         der Launcher setzt sie zusammen), schreibt das unterschriebene Verzeichnis releases/manifest.json
         und setzt den Download-Knopf der Website (index.html, wv-download) auf die neue Fassung.
         Adressen: Ordner von updateUrl aus release.json (GitHub, Zweig main) + /v<Version>/…
         Vorher: Versionen erhöht (mod/build.gradle, launcher/package.json), „npm run bundle“ und „npm run dist“.
         Danach committen und main pushen: ab dann finden Launcher und Mod die neue Fassung. */
'use strict';
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const update = require('../lib/update.js');

const root = path.join(__dirname, '..');
const project = path.join(root, '..');

function keygen(keyDir = path.join(root, 'release-keys'), releaseFile = path.join(root, 'release.json')) {
  const secret = path.join(keyDir, 'update.private.pem');
  if (fs.existsSync(secret)) throw new Error(`Schlüssel gibt es schon: ${secret}`);
  const { publicKey, privateKey } = crypto.generateKeyPairSync('ed25519', {
    publicKeyEncoding: { type: 'spki', format: 'pem' }, privateKeyEncoding: { type: 'pkcs8', format: 'pem' },
  });
  fs.mkdirSync(keyDir, { recursive: true });
  fs.writeFileSync(secret, privateKey, { mode: 0o600 });
  let release = {};
  try { release = JSON.parse(fs.readFileSync(releaseFile, 'utf8')); } catch { /* neu */ }
  fs.writeFileSync(releaseFile, `${JSON.stringify({ server: '', updateUrl: '', ...release, publicKey }, null, 2)}\n`);
  return secret;
}

function entry(file, base) {
  const data = fs.readFileSync(file);
  const name = path.basename(file), url = `${base}/${encodeURIComponent(name)}`;
  const parts = data.length > PART ? { parts: Array.from({ length: Math.ceil(data.length / PART) }, (_, i) => `${url}.part${i + 1}`) } : {};
  return { file: name, url, ...parts, sha256: crypto.createHash('sha256').update(data).digest('hex'), size: data.length };
}

function sign(payload, privateKey) {
  const text = JSON.stringify(payload);
  return JSON.stringify({ payload: text, signature: crypto.sign(null, Buffer.from(text, 'utf8'), privateKey).toString('base64') }, null, 2);
}

const PART = 45 * 1024 * 1024; // unter GitHubs Warnschwelle von 50 MB

/* Datei nach releases/<Ordner>/ legen; groß = in Teilen (alte Teile und ganze Fassung vorher weg) */
function place(file, dir) {
  const name = path.basename(file);
  for (const old of fs.existsSync(dir) ? fs.readdirSync(dir) : []) if (old === name || old.startsWith(`${name}.part`)) fs.rmSync(path.join(dir, old));
  fs.mkdirSync(dir, { recursive: true });
  const data = fs.readFileSync(file);
  if (data.length <= PART) return fs.writeFileSync(path.join(dir, name), data);
  for (let i = 0; i * PART < data.length; i++) fs.writeFileSync(path.join(dir, `${name}.part${i + 1}`), data.subarray(i * PART, (i + 1) * PART));
}

function publish(releaseFile = path.join(root, 'release.json')) {
  const release = update.readRelease(releaseFile);
  if (!release.server || !release.updateUrl.endsWith('/manifest.json')) throw new Error('In release.json fehlt "server" oder "updateUrl" (…/releases/manifest.json)');
  const privateKey = fs.readFileSync(path.join(root, 'release-keys', 'update.private.pem'), 'utf8');
  const { MOD_MC } = require('../lib/minecraft.js');
  const modVersion = /^version = '([\d.]+)'/m.exec(fs.readFileSync(path.join(project, 'mod', 'build.gradle'), 'utf8'))[1];
  const launcherVersion = require('../package.json').version;
  const folder = `v${launcherVersion}`;
  const base = `${release.updateUrl.slice(0, -'/manifest.json'.length)}/${folder}`;
  const files = { setup: path.join(root, 'dist', 'AetherisClient-Setup.exe'), jar: path.join(root, 'bundle', MOD_MC, `aetherisclient-${modVersion}.jar`) };
  const payload = {
    created: new Date().toISOString(),
    // url: ganze Datei über den Server, für Launcher bis 1.1.0, die keine Teile kennen
    launcher: { version: launcherVersion, ...entry(files.setup, base), url: `${release.server}/releases/${folder}/${path.basename(files.setup)}` },
    mod: { version: modVersion, minecraft: MOD_MC, jar: entry(files.jar, base) },
  };
  const manifest = sign(payload, privateKey);
  update.openManifest(manifest, release.publicKey); // passt der private Schlüssel zum eingebauten öffentlichen?
  const out = path.join(project, 'releases');
  for (const file of Object.values(files)) place(file, path.join(out, folder));
  fs.writeFileSync(path.join(out, 'manifest.json'), `${manifest}\n`);
  // Download-Knopf der Website: gleiche Domain, neue Fassung
  const page = path.join(project, 'index.html');
  const html = fs.readFileSync(page, 'utf8');
  const meta = /<meta name="wv-download" content="[^"]*">/;
  if (!meta.test(html)) throw new Error('index.html: <meta name="wv-download"> fehlt');
  fs.writeFileSync(page, html.replace(meta, `<meta name="wv-download" content="releases/${folder}/AetherisClient-Setup.exe">`));
  return { payload, folder: path.join(out, folder) };
}

if (require.main === module) {
  const [command, argument] = process.argv.slice(2);
  try {
    if (command === 'keygen') console.log('Privater Schlüssel:', keygen(), '\nÖffentlicher Schlüssel steht in release.json. Danach den Launcher neu bauen.');
    else if (command === 'publish') {
      const { payload, folder } = publish();
      console.log(`Abgelegt in ${folder} und releases/manifest.json, Download-Knopf gesetzt. Nach dem Push erreichbar unter:`);
      for (const file of [payload.launcher, payload.mod.jar]) console.log(' ', file.url);
      console.log('Dann: git add releases index.html && git commit -m "Release" && git push');
    } else console.log('node tools/release.js keygen | publish');
  } catch (error) {
    console.error(error.message);
    process.exit(1);
  }
}

module.exports = { keygen, sign, entry, place, publish };
