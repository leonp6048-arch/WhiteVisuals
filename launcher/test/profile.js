/* Profilbild, Banner und Skin (lib/profile.js) */
'use strict';
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const profile = require('../lib/profile.js');

module.exports = (dir) => {
  const instance = path.join(dir, 'profile');
  assert.deepStrictEqual(profile.read(instance), { slim: false, avatar: null, banner: null, skin: null });
  const png = (w, h) => { const b = Buffer.alloc(40); b.writeUInt32BE(0x89504e47, 0); b.writeUInt32BE(w, 16); b.writeUInt32BE(h, 20); return b; };
  assert(profile.isSkin(png(64, 64)));
  assert(!profile.isSkin(png(64, 32)) && !profile.isSkin(Buffer.from('kein Bild')) && !profile.isSkin(Buffer.concat([png(64, 64), Buffer.alloc(40000)])));
  profile.put(instance, 'skin', png(64, 64));
  fs.utimesSync(path.join(instance, 'whitevisuals', 'skin.png'), 1, 1);
  profile.model(instance, true);
  assert(fs.statSync(path.join(instance, 'whitevisuals', 'skin.png')).mtimeMs > 1000, 'der Mod merkt den Modellwechsel an der Zeit des Bildes');
  assert(profile.read(instance).slim && profile.read(instance).skin.startsWith('data:image/png;base64,'));
  profile.put(instance, 'skin', null);
  profile.put(instance, 'skin', null);
  assert.strictEqual(profile.read(instance).skin, null);
  assert.throws(() => profile.put(instance, '../x', png(1, 1)));
  assert.deepStrictEqual(profile.crop({ width: 300, height: 100 }, 1, 1), { x: 100, y: 0, width: 100, height: 100 });
  assert.deepStrictEqual(profile.crop({ width: 400, height: 400 }, 4, 1), { x: 0, y: 150, width: 400, height: 100 });
  // Steve kommt aus dem JAR eines installierten Minecraft; Ordner ohne oder mit kaputtem JAR stören nicht
  const versions = path.join(dir, 'steve', 'versions'), jar = (name, bytes) => { fs.mkdirSync(path.join(versions, name), { recursive: true }); fs.writeFileSync(path.join(versions, name, `${name}.jar`), bytes); };
  assert.strictEqual(profile.steve([path.join(dir, 'steve')]), null);
  jar('a-kaputt', 'kein ZIP');
  jar('b', require('../lib/report.js').zip([{ name: 'x.txt', text: 'x' }, { name: 'assets/minecraft/textures/entity/player/wide/steve.png', text: png(64, 64) }]));
  assert.strictEqual(profile.steve([path.join(dir, 'steve')]), `data:image/png;base64,${png(64, 64).toString('base64')}`);
};
