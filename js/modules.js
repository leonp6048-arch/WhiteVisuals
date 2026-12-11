/* Module wie im Spielmenü (Daten aus dem Mod: js/modules-data.js), Vorschau-Fenster, Balken je Bereich, Vorher/Nachher-Regler */
(function () {
  'use strict';

  const DATA = window.WV_MODULES;
  const $ = (s, root = document) => root.querySelector(s);
  const LANG_INDEX = { de: 0, en: 1, uk: 2, ru: 3 };
  const lang = () => LANG_INDEX[window.I18N?.lang ?? document.documentElement.lang] ?? 1;
  const t = (key, vars) => window.I18N.t(key, vars);
  const esc = (v) => String(v).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]);

  // Module, die in der Beispiel-Config (Screenshots der Seite) an sind: Schalter zeigen genau diesen Stand
  const ON = new Set(['targethud', 'lowfire', 'sky', 'damagenumbers', 'armorhud', 'inventory', 'hotbar', 'selfnametag', 'killfx', 'worldparticles',
    'particles', 'hat', 'jump', 'trails', 'blockoverlay', 'tnttimer', 'hitcolor', 'targetfx', 'zoom', 'freelook', 'waypoints', 'chathelper',
    'commandsafe', 'lootbox', 'seasons', 'rendertweaks', 'playerglow', 'potions', 'menuwaves', 'lowhp', 'effectnotify', 'miniitems', 'crosshair',
    'cooldowns', 'crystalaura', 'heathaze', 'customsounds', 'island', 'trajectories', 'discord', 'blockanim', 'hitmarker', 'itemphysics', 'hitboxes',
    'weather', 'chattweaks', 'nameprotect', 'autogg', 'eathelper', 'optimizations', 'shader', 'swing', 'viewmodel', 'friends', 'itemswap', 'outline',
    'fireaura', 'mainmenu', 'keystrokes', 'bossbar', 'armorwarn', 'serverguard', 'vanillaplus', 'birds', 'wetworld', 'nametags', 'enchants', 'debuginfo',
    'killcards', 'notifications', 'kithelper', 'paperdoll', 'fthelper', 'healthbar', 'playerstyle', 'fogdistance', 'blockoutline', 'blockfx',
    'timechanger', 'colorgrade', 'flighttrails', 'fireflies', 'bowcharge', 'hitwave', 'tntwave', 'breadcrumbs', 'deathmark', 'killspray', 'friendglow',
    'critfx', 'animations', 'camera', 'handtrail', 'potionfx', 'itemscroller', 'shulker', 'online', 'group', 'autorespawn', 'swapwheel', 'elytraswap',
    'fastxp', 'fastswap', 'usetracker', 'nbttooltips', 'lockslot', 'scoreboardhp', 'armorfx', 'wings', 'backpack', 'mobcosmetics', 'helditem', 'skin',
    'pixelart', 'aura', 'emotes', 'butterflies', 'atmosphere', 'fogglow', 'nosky', 'invstyle', 'chestview', 'nohurtcam', 'equipsmooth', 'nea',
    'bright', 'scoreboard', 'totempop']);
  // Echte Spielbilder, auf denen das Modul zu sehen ist
  const SHOT = {
    hitboxes: 'story-1-aim', targetfx: 'story-1-aim', playerglow: 'story-1-aim', targethud: 'story-1-aim', fireaura: 'story-1-aim',
    particles: 'story-2-hit', critfx: 'story-2-hit', damagenumbers: 'story-2-hit', hitmarker: 'story-2-hit',
    killfx: 'story-3-kill', hitwave: 'story-3-kill', wings: 'story-4-after', aura: 'story-4-after', hat: 'story-4-after', backpack: 'story-4-after',
    invstyle: 'film-inventory', blockoutline: 'film-outline', worldparticles: 'film-cubes', sky: 'hero', seasons: 'hero', nosky: 'hero',
    hotbar: 'compare-wv', statusbars: 'compare-wv', armorhud: 'compare-wv', keystrokes: 'compare-wv', island: 'compare-wv', debuginfo: 'compare-wv',
    scoreboard: 'compare-wv', potions: 'compare-wv', paperdoll: 'compare-wv', swords: 'compare-wv', outline: 'compare-wv', viewmodel: 'compare-wv',
  };
  const mine = new Set(ON);
  let cat = 'hud', query = '', open = null;

  const icon = (m, cls = 'mod-ico') => {
    const x = (m.icon % DATA.cols) * 100 / (DATA.cols - 1), y = Math.floor(m.icon / DATA.cols) * 100 / Math.max(1, DATA.rows - 1);
    return `<span class="${cls}" style="--ix:${x}%;--iy:${y}%;--icols:${DATA.cols};--irows:${DATA.rows}" aria-hidden="true"></span>`;
  };

  function list() {
    const root = $('#modList');
    if (!root) return;
    const q = query.trim().toLowerCase(), L = lang();
    const items = DATA.modules.filter((m) => q ? (m.name[L] + ' ' + m.desc[L] + ' ' + m.id).toLowerCase().includes(q) : m.cat === cat);
    root.innerHTML = items.length ? items.map((m) => `<li><button type="button" class="mod" data-mod="${m.id}"${mine.has(m.id) ? ' data-on' : ''}>
      ${icon(m)}<b>${esc(m.name[L])}</b>${q ? `<small>${esc(DATA.catNames[m.cat][L])}</small>` : ''}<i class="mod-switch" aria-hidden="true"></i></button></li>`).join('')
      : `<li class="mods-empty">${esc(t('mods.none'))}</li>`;
  }

  function tabs() {
    const root = $('#modTabs');
    if (!root) return;
    const L = lang();
    root.innerHTML = DATA.cats.map((c) => {
      const n = DATA.modules.filter((m) => m.cat === c).length;
      return `<button type="button" data-cat="${c}" aria-pressed="${c === cat && !query}">${esc(DATA.catNames[c][L])} <span>${n}</span></button>`;
    }).join('');
  }

  function show(id) {
    const m = DATA.modules.find((x) => x.id === id), L = lang(), win = $('#modWin');
    open = id;
    $('#modWinIco').outerHTML = icon(m, 'mod-ico mod-ico-lg').replace('aria-hidden="true"', 'id="modWinIco" aria-hidden="true"');
    $('#modWinCat').textContent = DATA.catNames[m.cat][L];
    $('#modWinName').textContent = m.name[L];
    $('#modWinText').textContent = m.desc[L];
    $('#modWinOpts').textContent = t('mods.options', { n: m.options });
    $('#modWinOn').checked = mine.has(id);
    const shot = SHOT[id];
    $('#modWinView').innerHTML = shot
      ? `<img src="assets/shots/${shot}-960.jpg" alt="${esc(t('shot'))}: ${esc(m.name[L])}" width="960" height="540"><figcaption>${esc(t('mods.real'))}</figcaption>`
      : `<div class="mod-win-art">${icon(m, 'mod-ico mod-ico-xl')}</div>`;
    if (!win.open) win.showModal();
  }

  function bars() {
    const root = $('#bars');
    if (!root) return;
    const L = lang(), total = DATA.modules.length, max = Math.max(...DATA.cats.map((c) => DATA.modules.filter((m) => m.cat === c).length));
    const row = (name, text, n, of, big) => `<div class="cbar${big ? ' cbar-big' : ''}" style="--v:${(n / of * 100).toFixed(1)}%">
      <div class="cbar-head"><b>${esc(name)}</b><span>${n}</span></div><p>${esc(text)}</p><i></i></div>`;
    root.innerHTML = row('WhiteVisuals', t('bars.total'), total, total, true)
      + DATA.cats.map((c) => row(DATA.catNames[c][L], t(`bars.${c}`), DATA.modules.filter((m) => m.cat === c).length, max)).join('');
  }

  function compare() {
    const box = $('#compare');
    if (!box || box.dataset.ready) return;
    box.dataset.ready = '1';
    const range = $('.compare-range', box);
    range.addEventListener('input', () => box.style.setProperty('--at', `${range.value}%`));
  }

  function build() {
    if (!DATA) return;
    tabs();
    list();
    bars();
    compare();
    const f = $('#factModules');
    if (f) f.textContent = DATA.modules.length;
    if (open && $('#modWin')?.open) show(open);
  }

  document.addEventListener('click', (e) => {
    const tab = e.target.closest('#modTabs [data-cat]');
    if (tab) { cat = tab.dataset.cat; query = ''; $('#modSearch').value = ''; tabs(); list(); return; }
    const mod = e.target.closest('#modList [data-mod]');
    if (mod) { show(mod.dataset.mod); return; }
    const win = $('#modWin');
    if (win && (e.target === win || e.target.closest('#modWin [data-close]'))) win.close(); // Klick neben das Fenster schließt es
  });
  document.addEventListener('input', (e) => {
    if (e.target.id === 'modSearch') { query = e.target.value; tabs(); list(); }
    if (e.target.id === 'modWinOn' && open) {
      if (e.target.checked) mine.add(open); else mine.delete(open);
      document.querySelector(`#modList [data-mod="${open}"]`)?.toggleAttribute('data-on', e.target.checked);
    }
  });

  window.WModules = { build };
})();
