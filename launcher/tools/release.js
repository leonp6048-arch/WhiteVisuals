/* Veröffentlichen:
     node tools/release.js keygen
         einmalig: Schlüsselpaar anlegen. Der öffentliche Teil kommt in release.json, der private bleibt
         in release-keys/ (nie hochladen, sicher aufbewahren: ohne ihn keine Updates mehr).
     node tools/release.js publish <Basis-Adresse der Downloads>
         z. B. https://github.com/NAME/REPO/releases/download/v0.2.0
         erzeugt das unterschriebene Verzeichnis server/updates/manifest.json (und dist/manifest.json).
         Vorher: Versionen erhöht (mod/build.gradle, launcher/package.json), „npm run bundle“ und „npm run dist“.
         Danach die genannten Dateien unter dieser Adresse hochladen. */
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
  const name = path.basename(file);
  return { file: name, url: `${base}/${encodeURIComponent(name)}`, sha256: crypto.createHash('sha256').update(data).digest('hex'), size: data.length };
}

function sign(payload, privateKey) {
  const text = JSON.stringify(payload);
  return JSON.stringify({ payload: text, signature: crypto.sign(null, Buffer.from(text, 'utf8'), privateKey).toString('base64') }, null, 2);
}

function publish(base) {
  if (!update.secureUrl(base)) throw new Error('Basis-Adresse muss mit https:// beginnen');
  const clean = base.replace(/\/+$/, '');
  const privateKey = fs.readFileSync(path.join(root, 'release-keys', 'update.private.pem'), 'utf8');
  const { MOD_MC } = require('../lib/minecraft.js');
  const modVersion = /^version = '([\d.]+)'/m.exec(fs.readFileSync(path.join(project, 'mod', 'build.gradle'), 'utf8'))[1];
  const launcherVersion = require('../package.json').version;
  const jar = (folder, name) => entry(path.join(root, 'bundle', folder, name), clean);
  const payload = {
    created: new Date().toISOString(),
    launcher: { version: launcherVersion, ...entry(path.join(root, 'dist', 'WhiteVisuals-Setup.exe'), clean) },
    mod: {
      version: modVersion, minecraft: MOD_MC,
      jar: jar(MOD_MC, `whitevisuals-${modVersion}.jar`),
    },
  };
  const manifest = sign(payload, privateKey);
  const release = update.readRelease(path.join(root, 'release.json'));
  update.openManifest(manifest, release.publicKey); // passt der private Schlüssel zum eingebauten öffentlichen?
  for (const file of [path.join(project, 'server', 'updates', 'manifest.json'), path.join(project, 'dist', 'manifest.json')]) {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, `${manifest}\n`);
  }
  return payload;
}

if (require.main === module) {
  const [command, argument] = process.argv.slice(2);
  try {
    if (command === 'keygen') console.log('Privater Schlüssel:', keygen(), '\nÖffentlicher Schlüssel steht in release.json. Danach den Launcher neu bauen.');
    else if (command === 'publish') {
      const payload = publish(argument);
      console.log('Verzeichnis geschrieben. Hochladen:');
      for (const file of [payload.launcher, payload.mod.jar]) console.log(' ', file.url);
    } else console.log('node tools/release.js keygen | publish <https://…>');
  } catch (error) {
    console.error(error.message);
    process.exit(1);
  }
}

module.exports = { keygen, sign, entry };
