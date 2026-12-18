'use strict';
/* Shop-Stücke, Tarife und erlaubte Looks. Dieselbe Datei wie die Website (js/logic.js): eine Quelle für Preise. */
const { PLANS, SHOP, shopItem, ITEM_PRICE, COSMETICS, planStatus, buyPlan } = require('../../js/logic.js');

/* Kostenlose Stücke je Slot (Website-Grundauswahl plus die eingebauten Stücke der Mod) */
const FREE = {
  wings: ['wing_dragon', 'wing_phoenix', 'wing_butterfly', 'wing_mecha', 'angelwing', 'aetherwing', 'aurorawing', 'voidwing', 'sakurawing', 'stormwing', 'goldwing', 'bloodwing', 'frostwing', 'nebulawing'], back: ['pack_aetheris', 'pack_galaxy', 'pack_crystal', 'pack_ember', 'pack_neon', 'pack_sakura', 'pack_crown', 'pack_snow', 'pack_wave', 'pack_comet'], mood: [],
  item: ['item_lantern', 'item_staff', 'item_katana', 'item_torch', 'item_rose', 'item_wand', 'item_scythe', 'item_spear', 'item_orb', 'item_blossom'],
  cape: ['whitevisuals', 'orbit', 'raster', 'mono', 'cape_eclipse', 'cape_wave', 'cape_grid', 'cape_constellation', 'cape_split', 'cape_aurora', 'cape_sunset', 'cape_circuit'],
  hat: ['cone', 'catears', 'foxears', 'bandana', 'headset_studio', 'headset_neon', 'headset_gamer', 'headset_aurora', 'headset_mono'],
  pet: ['fox', 'cat', 'slime', 'spirit', 'bee', 'phantom', 'owl', 'bat', 'dragon', 'penguin', 'axolotl', 'frog'],
  petspot: ['shoulder', 'float'],
  trail: ['line', 'cubes'], particles: ['snow', 'stars'], frame: ['fine', 'corner', 'double'],
};
const SLOTS = Object.keys(FREE);

const allowed = (slot, id) => id === 'none' || FREE[slot].includes(id) || shopItem(id)?.slot === slot;

/* Nur bekannte Slots und Werte durchlassen (Besitz wird erst beim Veröffentlichen geprüft) */
function cleanLook(raw) {
  const look = {};
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return look;
  for (const slot of SLOTS) {
    const id = raw[slot];
    if (typeof id === 'string' && Object.hasOwn(FREE, slot) && allowed(slot, id)) look[slot] = id;
  }
  return look;
}

/* Was andere sehen: kostenlose und gekaufte Stücke. „locked“ = nur beim Besitzer selbst sichtbar */
function publish(look, owned) {
  const published = {};
  const locked = [];
  for (const [slot, id] of Object.entries(cleanLook(look))) {
    if (id === 'none') continue;
    if (FREE[slot].includes(id) || owned.has(id)) published[slot] = id;
    else locked.push(id);
  }
  return { published, locked };
}

const mayEmote = (id, owned) => (shopItem(id)?.slot === 'emote' || shopItem(id)?.slot === 'mood') && owned.has(id);

module.exports = { PLANS, SHOP, shopItem, ITEM_PRICE, COSMETICS, FREE, planStatus, buyPlan, cleanLook, publish, mayEmote };
