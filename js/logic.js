/* Daten und reine Logik (ohne DOM und ohne Texte). Läuft im Browser und in test/check.js. */
(function (root) {
  'use strict';

  const HOUR = 3600e3;
  const DAY = 24 * HOUR;

  /* pros/cons sind Textschlüssel, die Übersetzungen stehen in i18n.js */
  const PLANS = {
    d30: { id: 'd30', days: 30, cents: 199, pros: ['low', 'modules', 'cosmetics', 'cloud'], cons: ['ends30', 'perDay', 'triple'] },
    d90: { id: 'd90', days: 90, cents: 349, pros: ['save90', 'rare', 'modules', 'cosmetics', 'cloud'], cons: ['ends90', 'upfront', 'double'] },
    life: { id: 'life', days: null, cents: 699, pros: ['forever', 'cheaperFour', 'modules', 'cosmetics', 'cloudForever'], cons: ['highest', 'breakEven', 'asLongAs'] },
  };

  const CATEGORIES = ['all', 'fx', 'hud', 'perf', 'util'];

  /* [id, Kategorie, Tag-Schlüssel] */
  const MODULES = [
    ['particles', 'fx', ['particles', 'optics']], ['crit', 'fx', ['effect', 'light']], ['damage', 'fx', ['display', 'animation']],
    ['jump', 'fx', ['animation']], ['hat', 'fx', ['cosmetic']], ['trails', 'fx', ['cosmetic', 'light']],
    ['viewmodel', 'fx', ['display', 'firstPerson']], ['aspect', 'fx', ['camera']], ['sky', 'fx', ['atmosphere', 'shader']],
    ['bright', 'fx', ['light']], ['norender', 'fx', ['comfort', 'clarity']],
    ['island', 'hud', ['hud', 'info']], ['targethud', 'hud', ['hud']], ['watermark', 'hud', ['hud', 'branding']], ['keys', 'hud', ['hud']],
    ['potions', 'hud', ['hud']], ['menus', 'hud', ['interface', 'profiles']],
    ['boost', 'perf', ['performance']], ['limit', 'perf', ['performance']], ['updates', 'perf', ['comfort']],
    ['targetfx', 'fx', ['effect', 'animation']], ['killfx', 'fx', ['effect', 'light']], ['ambient', 'fx', ['particles', 'atmosphere']],
    ['skyshader', 'fx', ['shader', 'atmosphere']], ['weather', 'fx', ['atmosphere']], ['outline', 'fx', ['shader', 'light']],
    ['blockoverlay', 'fx', ['optics']], ['motionblur', 'fx', ['camera', 'animation']], ['crosshair', 'fx', ['display']],
    ['draghud', 'hud', ['hud', 'interface']], ['totem', 'hud', ['hud', 'info']], ['tnt', 'hud', ['display']],
    ['armorwarn', 'hud', ['hud', 'clarity']], ['shulker', 'hud', ['interface', 'clarity']], ['keystrokes', 'hud', ['hud']],
    ['deathpoint', 'hud', ['info', 'comfort']],
    ['cooldowns', 'util', ['display', 'info']], ['minezone', 'util', ['display']], ['regions', 'util', ['display', 'clarity']],
    ['mace', 'util', ['display']], ['cmdguard', 'util', ['comfort']], ['streamer', 'util', ['comfort', 'interface']],
    ['hitsound', 'util', ['effect', 'comfort']], ['dummy', 'util', ['animation']], ['waypoints', 'util', ['info', 'interface']],
  ].map(([id, cat, tags]) => ({ id, cat, tags }));

  /* Einzeln kaufbare Stücke je Slot: id und Leuchtfarbe */
  const STOCK = {
    wings: 'polarwing:72e7ff emberwing:ff9864 lilacwing:c79aff tidewing:69ffd5 verdant:46c93f sunstrike:f5b313 nightshade:9a4dff crimson:ff3b3b raven:8a92ad basalt:b9bdc6 glacier:38c6ff blossom:ff8fbe seraph:dfe9ff obsidian:6f7690 sapphire:3f9dff',
    item: 'tidebreaker:57d6bd',
    cape: 'cape_blade:3fe0d8 cape_night:f2ead8 cape_silver:aebde0',
    hat: 'pumpkinwitch:ff9a1f voidcap:9a4dff limeslime:2ee6a6 springfruit:6fd13a halo:ffd21f stoneguard:e58aa6 desertmask:35d9d0 deepsea:6a5cd0 bearcap:b07d5a rustplate:c9977f capybara:d9a94f chicken:ff5a40 frogking:58b534 sheep:d9c3a8 crown:ffd21f wizard:7a5cff mushroom:ff4a3d headphones:ff3b6b cowboy:b07440 astronaut:9fc4ff',
    back: 'pack_silver:c9ced8 pack_moon:8f96ff pack_bolt:ffd23f pack_signal:ff5560 pack_flame:ff7a1f pack_jungle:6fb53c pack_zigzag:e8e8e8 pack_star:ffd23f pack_heart:ff3b6b',
    mood: 'mood_happy:ffd23f mood_angry:ff3b30 mood_sad:4db8ff mood_love:ff3b6b mood_wow:ffe14d mood_cool:4dd2ff',
  };
  const NEW_ITEMS = ['polarwing', 'emberwing', 'lilacwing', 'tidewing', 'crown', 'wizard', 'astronaut', 'pack_star'];
  const SHOP = Object.entries(STOCK).flatMap(([slot, entries]) => entries.split(' ').map((entry) => {
    const [id, hex] = entry.split(':');
    return { id, slot, color: `#${hex}`, isNew: NEW_ITEMS.includes(id) };
  }));
  const shopItem = (id) => SHOP.find((s) => s.id === id);
  const ITEM_PRICE = { cents: 39, rub: 39 };

  /* Alle Auswahlmöglichkeiten je Slot: kostenlose Stücke (in der Mod für alle frei) plus Shop-Stücke */
  const FREE = {
    wings: 'wing_dragon wing_phoenix wing_butterfly wing_mecha wing_aetheris wing_noir wing_glass angelwing aetherwing aurorawing voidwing sakurawing stormwing goldwing bloodwing frostwing nebulawing wing_celestial wing_inferno wing_cyber wing_fairy'.split(' '),
    item: 'item_lantern item_staff item_katana item_torch item_rose item_wand item_scythe item_spear item_orb item_blossom item_aetherblade item_auroratwin item_iceaxe item_moonstaff item_book item_fan item_umbrella item_feather item_hammer item_dagger item_crossbolt item_snowglobe item_dragonblade item_trident item_guitar item_neonblade'.split(' '),
    cape: 'whitevisuals orbit raster mono cape_eclipse cape_wave cape_grid cape_constellation cape_split cape_aurora cape_sunset cape_circuit cape_sakura cape_koi cape_storm cape_galaxy cape_fuji'.split(' '),
    elytra: 'ely_aetheris ely_noir ely_angel ely_phoenix ely_sakura ely_raven ely_dragon ely_void ely_frost ely_emerald ely_aurora ely_galaxy ely_mecha ely_butterfly ely_peacock ely_monarch ely_storm ely_obsidian ely_koi ely_cyber'.split(' '),
    hat: 'cone catears foxears bandana hat_aetheris hat_aurorahalo hat_beanie hat_visor hat_frostcrown hat_horns hat_antlers hat_samurai hat_tophat hat_flowers hat_wolf hat_planet hat_kitsune hat_oni hat_nekohelm hat_valkyrie'.split(' '),
    back: 'pack_aetheris pack_galaxy pack_crystal pack_ember pack_neon pack_sakura pack_crown pack_snow pack_wave pack_comet pack_babydragon pack_jet pack_katanas pack_panda'.split(' '),
    mood: [], trail: ['line', 'cubes'], particles: ['snow', 'stars'], frame: [],
  };
  const COSMETICS = Object.fromEntries(Object.entries(FREE).map(([slot, free]) => [slot,
    slot === 'frame' ? ['fine', 'corner', 'double'] : ['none', ...free, ...SHOP.filter((s) => s.slot === slot).map((s) => s.id)]]));

  /* Effekte der Mod, im Shop als Bilder aus dem Spiel (assets/cosmetics/fx) */
  const EFFECTS = {
    trails: 'trail_ribbon trail_line trail_comet trail_wave trail_double trail_dots trail_stars trail_circles trail_cubes trail_sparkle trail_notes trail_hanzi trail_helix trail_flame trail_rainbow trail_hoops trail_dash trail_ghosts trail_aether'.split(' '),
    auras: 'aura_stars aura_snow aura_orbit aura_embers aura_runes aura_hearts aura_galaxy aura_bubbles aura_petals aura_lightning aura_rings aura_aetheris aura_starcrown aura_comets aura_constellation aura_halolight aura_vortex aura_wisps aura_feathers aura_pulse'.split(' '),
    armorfx: 'fx_glow fx_heartbeat fx_energy fx_glint fx_shimmer fx_wave fx_rainbow fx_frost fx_ember fx_duo'.split(' '),
  };
  /* Kostenlose Stücke im Shop: zum Anprobieren oder als Bild, ohne Kauf */
  const FREE_SHOWN = [
    ...['wings', 'elytra', 'cape', 'hat', 'back', 'item'].flatMap((slot) => FREE[slot].map((id) => ({ id, slot, color: '#9fe6f5', free: true }))),
    ...Object.entries(EFFECTS).flatMap(([slot, ids]) => ids.map((id) => ({ id, slot, color: '#9fe6f5', free: true, picture: true }))),
  ];

  const DEFAULT_LOOK = { wings: 'none', item: 'none', back: 'none', mood: 'none', cape: 'orbit', elytra: 'none', hat: 'none', trail: 'none', particles: 'stars', frame: 'fine' };
  const DEFAULT_MODULES = ['island', 'targethud', 'targetfx', 'outline']; // wie mod/…/Settings.java

  /* ---------- Tarif-Logik ---------- */

  function planStatus(plan, now) {
    if (!plan || !Object.hasOwn(PLANS, plan.id)) return { active: false, expired: false };
    if (PLANS[plan.id].days === null) return { active: true, expired: false, lifetime: true };
    const left = plan.end - now;
    if (!(left > 0)) return { active: false, expired: true };
    return {
      active: true, expired: false, lifetime: false,
      days: Math.floor(left / DAY),
      hours: Math.floor((left % DAY) / HOUR),
      minutes: Math.floor((left % HOUR) / 60e3),
      ratio: Math.min(1, left / (plan.end - plan.start)),
    };
  }

  /* Neuer Tarif nach Kauf. Restlaufzeit bleibt erhalten; Lifetime kann nicht überschrieben werden. */
  function buyPlan(current, id, now) {
    const next = Object.hasOwn(PLANS, id) ? PLANS[id] : null;
    const status = planStatus(current, now);
    if (!next || status.lifetime) return null;
    if (next.days === null) return { id, start: now, end: null };
    // Beim Verlängern bleibt der Name des längeren Tarifs stehen (90 + 30 Tage heißt weiter „90 Tage“).
    return {
      id: status.active && PLANS[current.id].days > next.days ? current.id : id,
      start: status.active ? current.start : now,
      end: (status.active ? current.end : now) + next.days * DAY,
    };
  }

  /* ---------- Gespeicherte Daten prüfen ---------- */

  const newAccount = (name) => ({ name, plan: null, purchases: [], owned: [], look: { ...DEFAULT_LOOK }, modules: [...DEFAULT_MODULES], configs: [] });
  const isObj = (v) => v !== null && typeof v === 'object' && !Array.isArray(v);
  const text = (v, max) => (typeof v === 'string' ? v.slice(0, max) : '');
  const moduleIds = (v) => (Array.isArray(v) ? v.filter((id) => MODULES.some((m) => m.id === id)) : [...DEFAULT_MODULES]);
  const validPlan = (p) => isObj(p) && Object.hasOwn(PLANS, p.id) && Number.isFinite(p.start) && (p.id === 'life' || Number.isFinite(p.end));

  function sanitize(raw) {
    const state = { session: null, accounts: {} };
    if (!isObj(raw) || !isObj(raw.accounts)) return state;
    for (const [email, a] of Object.entries(raw.accounts)) {
      if (!isObj(a) || !email.includes('@')) continue;
      const acc = newAccount(text(a.name, 32) || 'Player');
      if (validPlan(a.plan)) acc.plan = a.plan;
      const isItem = (id) => Boolean(shopItem(id));
      if (Array.isArray(a.owned)) acc.owned = [...new Set(a.owned.filter(isItem))];
      if (Array.isArray(a.purchases)) acc.purchases = a.purchases.filter((p) => isObj(p) && Number.isFinite(p.date) && (p.item ? isItem(p.item) : Object.hasOwn(PLANS, p.id)));
      for (const [slot, ids] of Object.entries(COSMETICS)) {
        const value = a.look?.[slot];
        // Shop-Stücke nur ausrüsten, wenn sie gekauft wurden
        if (ids.includes(value) && (!isItem(value) || acc.owned.includes(value))) acc.look[slot] = value;
      }
      acc.modules = moduleIds(a.modules);
      if (Array.isArray(a.configs)) {
        acc.configs = a.configs.filter(isObj).map((c) => ({ ...(typeof c.id === 'string' && { id: c.id.slice(0, 32) }), name: text(c.name, 32) || 'Profil', modules: moduleIds(c.modules) }));
      }
      state.accounts[email] = acc;
    }
    if (Object.hasOwn(state.accounts, raw.session)) state.session = raw.session;
    return state;
  }

  const api = { FREE_SHOWN, HOUR, DAY, PLANS, SHOP, shopItem, ITEM_PRICE, CATEGORIES, MODULES, COSMETICS, DEFAULT_LOOK, DEFAULT_MODULES, planStatus, buyPlan, newAccount, sanitize };
  if (typeof module !== 'undefined') module.exports = api;
  else root.WV = api;
})(this);
