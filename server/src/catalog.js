'use strict';
/* Shop-Stücke, Tarife und erlaubte Looks. Dieselbe Datei wie die Website (js/logic.js): eine Quelle für Preise. */
const { PLANS, SHOP, shopItem, ITEM_PRICE, COSMETICS, planStatus, buyPlan } = require('../../js/logic.js');

/* Kostenlose Stücke je Slot (Website-Grundauswahl plus die eingebauten Stücke der Mod) */
const FREE = {
  wings: ['wing_dragon', 'wing_phoenix', 'wing_butterfly', 'wing_mecha', 'wing_aetheris', 'wing_noir', 'wing_glass', 'angelwing', 'aetherwing', 'aurorawing', 'voidwing', 'sakurawing', 'stormwing', 'goldwing', 'bloodwing', 'frostwing', 'nebulawing', 'wing_celestial', 'wing_inferno', 'wing_cyber', 'wing_fairy'], back: ['pack_aetheris', 'pack_galaxy', 'pack_crystal', 'pack_ember', 'pack_neon', 'pack_sakura', 'pack_crown', 'pack_snow', 'pack_wave', 'pack_comet', 'pack_babydragon', 'pack_jet', 'pack_katanas', 'pack_panda'], mood: [],
  item: ['item_lantern', 'item_staff', 'item_katana', 'item_torch', 'item_rose', 'item_wand', 'item_scythe', 'item_spear', 'item_orb', 'item_blossom', 'item_aetherblade', 'item_auroratwin', 'item_iceaxe', 'item_moonstaff', 'item_book', 'item_fan', 'item_umbrella', 'item_feather', 'item_hammer', 'item_dagger', 'item_crossbolt', 'item_snowglobe', 'item_dragonblade', 'item_trident', 'item_guitar', 'item_neonblade'],
  cape: ['whitevisuals', 'orbit', 'raster', 'mono', 'cape_eclipse', 'cape_wave', 'cape_grid', 'cape_constellation', 'cape_split', 'cape_aurora', 'cape_sunset', 'cape_circuit', 'cape_sakura', 'cape_koi', 'cape_storm', 'cape_galaxy', 'cape_fuji'],
  hat: ['cone', 'catears', 'foxears', 'bandana', 'hat_aetheris', 'hat_aurorahalo', 'hat_beanie', 'hat_visor', 'hat_frostcrown', 'hat_horns', 'hat_antlers', 'hat_samurai', 'hat_tophat', 'hat_flowers', 'hat_wolf', 'hat_planet', 'hat_kitsune', 'hat_oni', 'hat_nekohelm', 'hat_valkyrie'],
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
