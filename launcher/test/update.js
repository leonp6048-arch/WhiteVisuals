/* Updates und Fehlerberichte: Unterschrift, Prüfsummen, kein Zurückstufen, Bereinigen, ZIP. Eingebunden von check.js. */
'use strict';
const assert = require('node:assert');
const crypto = require('node:crypto');
const fs = require('node:fs');
const http = require('node:http');
const path = require('node:path');
const zlib = require('node:zlib');
const update = require('../lib/update.js');
const report = require('../lib/report.js');
const mc = require('../lib/minecraft.js');
const release = require('../tools/release.js');

/* ZIP lesen über das Inhaltsverzeichnis, mit Prüfsummen */
function unzip(buffer) {
  const end = buffer.length - 22;
  assert.strictEqual(buffer.readUInt32LE(end), 0x06054b50);
  let at = buffer.readUInt32LE(end + 16);
  const files = {};
  for (let i = 0; i < buffer.readUInt16LE(end + 10); i++) {
    assert.strictEqual(buffer.readUInt32LE(at), 0x02014b50);
    const size = buffer.readUInt32LE(at + 20);
    const nameLength = buffer.readUInt16LE(at + 28);
    const local = buffer.readUInt32LE(at + 42);
    const name = buffer.toString('utf8', at + 46, at + 46 + nameLength);
    const start = local + 30 + buffer.readUInt16LE(local + 26);
    const data = zlib.inflateRawSync(buffer.subarray(start, start + size));
    assert.strictEqual(zlib.crc32(data), buffer.readUInt32LE(at + 16), name);
    files[name] = data.toString('utf8');
    at += 46 + nameLength;
  }
  return files;
}

module.exports = async function updateChecks(dir) {
  const root = path.join(dir, 'update');
  const served = path.join(root, 'served');
  fs.mkdirSync(served, { recursive: true });
  const releaseFile = path.join(root, 'release.json');
  const keyFile = release.keygen(path.join(root, 'keys'), releaseFile);
  assert.throws(() => release.keygen(path.join(root, 'keys'), releaseFile), 'Schlüssel wird nie überschrieben');
  const privateKey = fs.readFileSync(keyFile, 'utf8');

  let uploaded = null;
  let reports = 0;
  const server = http.createServer((req, res) => {
    if (req.url === '/api/reports') {
      const chunks = [];
      req.on('data', (c) => chunks.push(c));
      return req.on('end', () => {
        uploaded = Buffer.concat(chunks);
        res.writeHead(++reports > 1 ? 429 : 201).end(JSON.stringify({ id: 'abc123' }));
      });
    }
    const file = path.join(served, path.basename(decodeURIComponent(req.url)));
    if (!fs.existsSync(file)) return res.writeHead(404).end();
    res.end(fs.readFileSync(file));
  });
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  const base = `http://127.0.0.1:${server.address().port}`;
  try {
    const make = (name, content) => {
      const file = path.join(served, name);
      fs.writeFileSync(file, content);
      return release.entry(file, base);
    };
    const full = make('whitevisuals-0.2.0.jar', 'neue mod');
    const setup = make('WhiteVisuals-Setup.exe', 'installer');
    const payload = { launcher: { version: '0.2.0', ...setup }, mod: { version: '0.2.0', minecraft: mc.MOD_MC, jar: full } };
    fs.writeFileSync(path.join(served, 'manifest.json'), release.sign(payload, privateKey));
    fs.writeFileSync(releaseFile, JSON.stringify({ ...JSON.parse(fs.readFileSync(releaseFile, 'utf8')), updateUrl: `${base}/manifest.json` }));
    const config = update.readRelease(releaseFile);
    assert.ok(config.publicKey && config.updateUrl);
    assert.strictEqual(config.server, '');
    assert.deepStrictEqual(update.readRelease(path.join(root, 'fehlt.json')), { server: '', site: '', updateUrl: '', publicKey: '', msClientId: '' });
    for (const bad of ['http://example.org', 'file:///c:/x', 'quatsch']) assert.strictEqual(update.secureUrl(bad), false, bad);
    assert.ok(update.compare('0.10.0', '0.9.9') > 0 && update.compare('1.0', '1.0.0') === 0);

    /* Große Datei in Teilen: zusammengesetzt und geprüft; fehlender oder falscher Teil lässt nichts liegen */
    make('gross.exe.part1', 'instal');
    make('gross.exe.part2', 'ler');
    const split = { ...setup, file: 'gross.exe', url: `${base}/fehlt.exe`, parts: [1, 2].map((i) => `${base}/gross.exe.part${i}`) };
    const box = path.join(root, 'teile');
    assert.strictEqual(fs.readFileSync(await update.download(split, box), 'utf8'), 'installer');
    await assert.rejects(update.download({ ...split, file: 'a.exe', parts: [split.parts[0], `${base}/weg`] }, box), { code: 'offline' });
    await assert.rejects(update.download({ ...split, file: 'b.exe', parts: [split.parts[0], split.parts[0]] }, box), { code: 'checksum' });
    assert.deepStrictEqual(fs.readdirSync(box), ['gross.exe']);
    assert.ok(!update.openManifest(release.sign({ launcher: { version: '0.2.0', ...split, parts: ['http://example.org/x'] } }, privateKey), config.publicKey).launcher);

    const manifest = await update.fetchManifest(config);
    assert.strictEqual(manifest.mod.version, '0.2.0');
    await assert.rejects(update.fetchManifest({ ...config, publicKey: '' }), { code: 'disabled' });
    await assert.rejects(update.fetchManifest({ ...config, updateUrl: 'http://127.0.0.1:1/x' }), { code: 'offline' });

    /* Fremder Schlüssel, veränderter Inhalt, gefährliche Dateinamen */
    const other = crypto.generateKeyPairSync('ed25519').privateKey;
    assert.throws(() => update.openManifest(release.sign(payload, other), config.publicKey), { code: 'signature' });
    const signed = JSON.parse(release.sign(payload, privateKey));
    signed.payload = signed.payload.replace('0.2.0', '9.9.9');
    assert.throws(() => update.openManifest(JSON.stringify(signed), config.publicKey), { code: 'signature' });
    assert.throws(() => update.openManifest('kein json', config.publicKey), { code: 'manifest' });
    const evils = [{ ...full, file: '..\\..\\boese.jar' }, { ...full, file: 'boese.exe' }, { ...full, url: 'http://example.org/x.jar' }, { ...full, size: 1e12 }];
    for (const evil of evils) {
      assert.strictEqual(update.openManifest(release.sign({ mod: { ...payload.mod, jar: evil } }, privateKey), config.publicKey).mod, undefined);
    }

    /* Mod laden: nie älter; veränderte Datei wird nicht benutzt */
    const cache = path.join(root, 'cache');
    const run = (current, minecraft = mc.MOD_MC) => update.updateMod(manifest, cache, { current, minecraft });
    assert.strictEqual(await run('0.2.0'), null);
    assert.strictEqual(await run('0.3.0'), null);
    assert.strictEqual(await run('0.1.0', '1.20.1'), null);
    assert.strictEqual(await run('0.1.0'), '0.2.0');
    const wanted = { bundled: '0.1.0', minecraft: mc.MOD_MC };
    assert.strictEqual(fs.readFileSync(update.cachedMod(cache, wanted).file, 'utf8'), 'neue mod');
    const cached = update.cachedMod(cache, wanted);
    assert.strictEqual(update.cachedMod(cache, { ...wanted, bundled: '0.2.0' }), null, 'mitgelieferte gleich neu: die mitgelieferte');
    const good = fs.readFileSync(cached.file);
    fs.writeFileSync(cached.file, 'ausgetauscht!!!');
    assert.strictEqual(update.cachedMod(cache, wanted), null);
    fs.writeFileSync(cached.file, good);

    /* Falsche Prüfsumme oder Größe: nichts bleibt liegen */
    fs.writeFileSync(path.join(served, 'whitevisuals-0.2.0.jar'), 'MANIPULIERT!!!!');
    await assert.rejects(update.download(full, path.join(root, 'bad')), { code: 'checksum' });
    assert.deepStrictEqual(fs.readdirSync(path.join(root, 'bad')), []);
    await assert.rejects(update.download({ ...full, url: `${base}/fehlt.jar` }, path.join(root, 'bad2')), { code: 'offline' });

    assert.strictEqual(await update.updateLauncher(manifest, cache, '0.2.0'), null);
    const launcher = await update.updateLauncher(manifest, cache, '0.1.0');
    assert.ok(update.intact(launcher.file, launcher.entry));

    /* Geladene Mod-Datei landet in der Instanz, die alte verschwindet */
    const bundle = path.join(root, 'bundle');
    fs.mkdirSync(bundle);
    for (const jar of ['whitevisuals-0.1.0.jar', 'fabric-api-1.jar']) fs.writeFileSync(path.join(bundle, jar), jar);
    assert.strictEqual(mc.modVersion(bundle), '0.1.0');
    const game = path.join(root, 'game');
    mc.installMod(game, bundle);
    mc.installMod(game, bundle, update.cachedMod(cache, wanted).file);
    const instance = mc.instanceDir(game);
    assert.deepStrictEqual(fs.readdirSync(path.join(instance, 'mods')).sort(), ['fabric-api-1.jar', 'whitevisuals-0.2.0.jar']);
    const backend = path.join(instance, 'whitevisuals', 'backend.txt');
    mc.saveBackend(instance, 'https://a.example');
    assert.match(fs.readFileSync(backend, 'utf8'), /https:\/\/a\.example/);
    fs.writeFileSync(backend, 'https://eigene.example\n');
    mc.saveBackend(instance, 'https://b.example');
    assert.strictEqual(fs.readFileSync(backend, 'utf8'), 'https://eigene.example\n', 'eigene Adresse bleibt');

    /* Fehlerbericht: nichts Persönliches */
    const jwt = 'eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.sig-nature_1';
    const token = 'SECRETTOKEN123456';
    const flat = '069a79f444e94726a5befca90e38aaf5';
    const secrets = [jwt, token, 'Hans_Muster', 'hans@example.com', '203.0.113.7', 'play.geheim.example', flat, '069a79f4-44e9-4726-a5be-fca90e38aaf5', 'GeheimerChat', 'passwort123'];
    fs.mkdirSync(path.join(instance, 'logs'), { recursive: true });
    fs.mkdirSync(path.join(instance, 'crash-reports'), { recursive: true });
    fs.writeFileSync(path.join(instance, 'logs', 'latest.log'), [
      `args: --username Hans_Muster --accessToken ${token} --uuid ${flat} --xuid 123`,
      '[Render thread/INFO]: Setting user: Hans_Muster',
      `(Session ID is token:${token}:${flat})`,
      `Authorization: Bearer ${jwt}`,
      'mail hans@example.com ip 203.0.113.7:25565 local 127.0.0.1',
      'Connecting to play.geheim.example, 25565',
      'player 069a79f4-44e9-4726-a5be-fca90e38aaf5',
      '[CHAT] <x> GeheimerChat',
      '"password": "passwort123"',
      'C:\\Users\\Hans Dampf\\AppData\\x und /home/hansi/x',
      'sodium 0.8.14 Version 1.21.11',
    ].join('\n'));
    fs.writeFileSync(path.join(instance, 'crash-reports', 'crash-1.txt'), 'java.lang.NullPointerException at de.whitevisuals.Hud.render');
    const files = report.collect({ instance, launcherLog: path.join(root, 'fehlt.log'), options: { home: 'C:\\Users\\Hans Dampf', user: 'Hans Dampf', names: [] } });
    const archive = report.zip(files);
    const out = unzip(archive);
    for (const name of ['crash-reports/crash-1.txt', 'latest.log', 'system.json']) assert.ok(name in out, name);
    const all = Object.values(out).join('\n');
    for (const secret of [...secrets, 'Hans Dampf', 'hansi']) assert.ok(!all.includes(secret), `im Bericht: ${secret}`);
    for (const kept of ['127.0.0.1', 'sodium 0.8.14', '1.21.11', 'NullPointerException']) assert.ok(all.includes(kept), `fehlt: ${kept}`);
    fs.writeFileSync(path.join(dir, 'bericht.zip'), archive);
    assert.strictEqual(await report.send(base, archive), 'abc123');
    assert.ok(uploaded.equals(archive));
    await assert.rejects(report.send(base, archive), { code: 'rate' });
    await assert.rejects(report.send('', archive), { code: 'disabled' });
  } finally {
    server.close();
    server.closeAllConnections();
  }
};
