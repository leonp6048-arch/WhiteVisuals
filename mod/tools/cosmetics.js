/* Exportiert die Website-Cosmetics (js/models.js, js/cosmetics.js) für die Mod:
   assets/whitevisuals/cosmetics.json. Aufruf aus WhiteVisuals/: node mod/tools/cosmetics.js */
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const root = path.join(__dirname, '..', '..');
const models = require(path.join(root, 'js', 'models.js'));
const sprites = require(path.join(root, 'js', 'cosmetics.js'));
const { SHOP } = require(path.join(root, 'js', 'logic.js'));

const flat = (cells) => [...cells.entries()].flatMap(([key, [r, g, b]]) => [...key.split(',').map(Number), (r << 16) | (g << 8) | b]);
const voxels = {};
for (const id of [...models.HATS, ...models.PACKS, ...models.MOODS]) voxels[id] = flat(models.voxels(id));
for (const id of models.MOODS) voxels[`icon:${id}`] = flat(models.icon(id));
const art = {};
for (const item of SHOP.filter((s) => s.slot === 'wings' || s.slot === 'item')) {
  const sprite = sprites.sprite(item.id);
  art[item.id] = { origin: sprite.origin, px: sprite.pixels.flatMap((p) => [p.x, p.y, Math.round(p.depth * 10), (p.color[0] << 16) | (p.color[1] << 8) | p.color[2]]) };
}
const out = path.join(root, 'mod', 'src', 'main', 'resources', 'assets', 'whitevisuals', 'cosmetics.json');
fs.writeFileSync(out, JSON.stringify({ size: sprites.SIZE, voxels, sprites: art, hats: models.HATS, packs: models.PACKS, moods: models.MOODS, dances: models.DANCES }));
console.log('ok', out, Object.keys(voxels).length, 'voxel models', Object.keys(art).length, 'sprites', fs.statSync(out).size, 'bytes');
