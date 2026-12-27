/* Werkstatt: Suche, Prüfsummen, Abhängigkeiten, Bestand. Ohne Netz: ein falscher Abruf liefert die Antworten. */
'use strict';
const assert = require('node:assert');
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const workshop = require('../lib/workshop.js');

const V = '1.21.11';
const sum = (kind, data) => crypto.createHash(kind).update(data).digest('hex');

module.exports = async function check(root) {
  const instance = path.join(root, 'workshop'), mods = path.join(instance, 'mods');
  const names = () => (fs.existsSync(mods) ? fs.readdirSync(mods).sort() : []);
  const jar = (name) => Buffer.from(`jar ${name}`);
  let broken = '';
  const version = (name, deps = [], type = 'release') => ({ version_type: type, version_number: name.slice(0, -4), dependencies: deps.map((d) => ({ dependency_type: 'required', project_id: d })),
    files: [{ primary: true, filename: name, url: `https://cdn.modrinth.com/data/${encodeURIComponent(name)}`, size: jar(name).length, hashes: { sha512: sum('sha512', name === broken ? 'x' : jar(name)) } }] });
  let main = 'main-1.jar';
  const versions = { main: () => [version('main-beta.jar', [], 'beta'), version(main, ['lib', 'fapi'])], lib: () => [version('lib.jar', ['main'])], fapi: () => [version('fabric-api-9.jar')],
    sod: () => [version('sodium-fabric-9.jar')], needsod: () => [version('extra.jar', ['sod'])], evil: () => [version('../evil.jar')], fake: () => [version('aetherisclient-9.9.9.jar')], none: () => [] };
  const urls = [];
  const get = async (url) => {
    urls.push(url);
    const { hostname, pathname } = new URL(url), id = pathname.split('/')[3];
    if (hostname === 'cdn.modrinth.com') return jar(decodeURIComponent(pathname.slice(6)));
    if (pathname.endsWith('/search')) return Buffer.from(JSON.stringify({ offset: 0, total_hits: 2, hits: [{ project_id: 'AANobbMI', slug: 'sodium', title: 'Sodium' }] }));
    if (pathname.endsWith('/version')) return Buffer.from(JSON.stringify(versions[id]()));
    return Buffer.from(JSON.stringify({ id, slug: id, title: id.toUpperCase() }));
  };
  const net = { get, server: 'https://srv' };
  const install = (id, options) => workshop.install(net, instance, V, { source: 'modrinth', id }, options);

  const found = await workshop.search(net, V, { source: 'modrinth', text: 'a&b' });
  assert.deepStrictEqual([found.more, found.hits[0].managed], [true, true], 'Sodium verwaltet der Launcher');
  assert.ok(urls[0].includes('query=a%26b') && decodeURIComponent(urls[0]).includes(`versions:${V}`));
  assert.strictEqual((await workshop.search(net, '1.16.5', { source: 'modrinth' })).hits[0].managed, false, 'Lite verwaltet nichts');

  // falsche Prüfsumme der Bibliothek: gar nichts wird geschrieben
  broken = 'lib.jar';
  await assert.rejects(install('main'), { code: 'modCheck' });
  assert.deepStrictEqual(names(), []);
  broken = '';
  assert.deepStrictEqual(await install('main'), ['MAIN', 'LIB'], 'Release statt Beta, Bibliothek dazu, Fabric API ist schon da, Kreis endet');
  assert.deepStrictEqual(names(), ['lib.jar', 'main-1.jar']);
  main = 'main-2.jar';
  assert.deepStrictEqual(await install('main'), ['MAIN'], 'neue Fassung ersetzt die alte, die Bibliothek bleibt');
  assert.deepStrictEqual(names(), ['lib.jar', 'main-2.jar']);
  // Auswahl: gewählte Version zuerst; genau die gewählte Datei wird geladen, auch eine Beta
  assert.deepStrictEqual((await workshop.versions(net, [V, '1.16.5'], { source: 'modrinth', id: 'main' })).map((f) => [f.mc, f.name, f.label]),
    [[V, 'main-beta.jar', 'main-beta'], [V, 'main-2.jar', 'main-2'], ['1.16.5', 'main-beta.jar', 'main-beta'], ['1.16.5', 'main-2.jar', 'main-2']]);
  await assert.rejects(workshop.versions(net, [V], { source: 'modrinth', id: '../x' }), { code: 'noModFile' });
  const pick = (file) => workshop.install(net, instance, V, { source: 'modrinth', id: 'main', file });
  await assert.rejects(pick('other.jar'), { code: 'noModFile' });
  await pick('main-beta.jar');
  assert.deepStrictEqual(names(), ['lib.jar', 'main-beta.jar']);
  await pick('main-2.jar');
  assert.deepStrictEqual(names(), ['lib.jar', 'main-2.jar']);
  for (const [id, code] of [['evil', 'modCheck'], ['fake', 'modCheck'], ['none', 'noModFile'], ['../x', 'noModFile']]) await assert.rejects(install(id), { code }, id);
  await assert.rejects(install('needsod', { variant: 'noshaders' }), { code: 'needsShaders' });
  await assert.rejects(workshop.install(net, instance, V, { source: 'constructor', id: 'main' }), { code: 'modOffline' });

  // Bestand: auch selbst hineingelegte Mods, nie Aetheris oder verwaltete Dateien
  for (const name of ['aetherisclient-1.0.0.jar', 'fabric-api-1.jar', 'mine.jar']) fs.writeFileSync(path.join(mods, name), 'x');
  assert.deepStrictEqual(workshop.installed(instance, V).map((m) => [m.file, m.title]), [['lib.jar', 'LIB'], ['main-2.jar', 'MAIN'], ['mine.jar', 'mine']]);
  const erased = [];
  const erase = async (file) => { erased.push(path.basename(file)); fs.rmSync(file); };
  for (const file of ['aetherisclient-1.0.0.jar', '../../x.jar', 'mine.jar']) await workshop.remove(instance, V, file, erase);
  assert.deepStrictEqual(erased, ['mine.jar']);

  // CurseForge über den Server: sha1, gesperrte Mods, noch kein Schlüssel
  const cf = (files) => ({ server: 'https://srv', get: async (url) => {
    if (url.startsWith('https://edge.forgecdn.net/')) return jar('cf.jar');
    assert.ok(url.startsWith('https://srv/api/curseforge/mods/7'), url);
    return Buffer.from(JSON.stringify(url.includes('/files') ? { files } : { id: '7', title: 'CF', page: 'https://www.curseforge.com/minecraft/mc-mods/cf' }));
  } });
  const file = { name: 'cf.jar', url: 'https://edge.forgecdn.net/files/1/cf.jar', size: jar('cf.jar').length, release: true, sha1: sum('sha1', jar('cf.jar')), md5: '', deps: [] };
  const mod = { source: 'curseforge', id: '7' };
  await assert.rejects(workshop.install(cf([{ ...file, url: '' }]), instance, V, mod), { code: 'modBlocked', page: 'https://www.curseforge.com/minecraft/mc-mods/cf' });
  await assert.rejects(workshop.install(cf([{ ...file, url: 'https://evil.example/cf.jar' }]), instance, V, mod), { code: 'modCheck' });
  assert.deepStrictEqual(await workshop.install(cf([file]), instance, V, mod), ['CF']);
  await assert.rejects(workshop.search({ server: 'https://srv', get: async () => { throw new Error('HTTP 503'); } }, V, { source: 'curseforge' }), { code: 'cfSetup' });
  assert.ok(workshop.isPage('https://modrinth.com/mod/x') && !workshop.isPage('https://modrinth.com.evil.example/') && !workshop.isPage('file:///c:/x'));
};
