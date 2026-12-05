/* Exportiert die Website-Cosmetics (js/models.js, js/cosmetics.js) für die Mod:
   assets/whitevisuals/cosmetics.json. Aufruf aus WhiteVisuals/: node mod/tools/cosmetics.js */
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const root = path.join(__dirname, '..', '..');
const models = require(path.join(root, 'js', 'models.js'));
const sprites = require(path.join(root, 'js', 'cosmetics.js'));
const rigs = require(path.join(root, 'js', 'rigs.js'));
const { SHOP } = require(path.join(root, 'js', 'logic.js'));

const flat = (cells) => [...cells.entries()].flatMap(([key, [r, g, b]]) => [...key.split(',').map(Number), (r << 16) | (g << 8) | b]);
const voxels = {};
// Hüte und Rucksäcke sind Blockmodelle mit Textur (rigs.js); Gesichter bleiben Voxel
for (const id of models.MOODS) voxels[id] = flat(models.voxels(id));
const rigged = {};
for (const id of rigs.ids) {
  const r = rigs.rig(id);
  rigged[id] = { w: r.width, h: r.height, px: Buffer.from(r.pixels).toString('base64'),
    q: r.quads.flatMap((q) => [...q.corners.flat(), ...q.normal, ...q.uv].map((v) => Math.round(v * 1000) / 1000)) };
}
for (const id of models.MOODS) voxels[`icon:${id}`] = flat(models.icon(id));
const art = {};
// Shop-Flügel und -Gegenstände plus die kostenlosen der Mod (server/src/catalog.js FREE.item und FREE.wings)
const { FREE } = require(path.join(root, 'server', 'src', 'catalog.js'));
for (const item of [...SHOP.filter((s) => s.slot === 'wings' || s.slot === 'item'), ...FREE.item.map((id) => ({ id })), ...FREE.wings.map((id) => ({ id }))]) {
  const sprite = sprites.sprite(item.id);
  art[item.id] = { origin: sprite.origin, px: sprite.pixels.flatMap((p) => [p.x, p.y, Math.round(p.depth * 10), (p.color[0] << 16) | (p.color[1] << 8) | p.color[2]]) };
}
const out = path.join(root, 'mod', 'src', 'main', 'resources', 'assets', 'whitevisuals', 'cosmetics.json');
fs.writeFileSync(out, JSON.stringify({ size: sprites.SIZE, voxels, rigs: rigged, sprites: art, hats: rigs.HATS, packs: rigs.PACKS, moods: models.MOODS, dances: models.DANCES }));
console.log('ok', out, Object.keys(voxels).length, 'voxel models', Object.keys(art).length, 'sprites', fs.statSync(out).size, 'bytes');
