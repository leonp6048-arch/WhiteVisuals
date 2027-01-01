/* Bedienung der Shader-Szene: Einstellungen und frei verschiebbares HUD. */
(function () {
  'use strict';
  const { t } = window.I18N;
  const STORE = 'wv-hud';
  const $ = (sel, el = document) => el.querySelector(sel);
  const $$ = (sel, el = document) => [...el.querySelectorAll(sel)];
  const now = () => performance.now() / 1000;

  /* Startpositionen in Prozent der Szene */
  const HOME = { bar: [34, 2], coords: [38, 10], stats: [1.5, 2], target: [58, 57], score: [83, 18], potions: [1.5, 18], keys: [1.5, 66], hotbar: [31, 82], totem: [47.5, 73], tnt: [24, 28], armor: [42, 19] };
  let positions = { ...HOME };
  try {
    const saved = JSON.parse(localStorage.getItem(STORE));
    for (const id of Object.keys(HOME)) if (Array.isArray(saved?.[id]) && saved[id].every((v) => Number.isFinite(v) && v >= 0 && v <= 100)) positions[id] = saved[id];
  } catch (e) { /* Standardpositionen */ }
  const remember = () => { try { localStorage.setItem(STORE, JSON.stringify(positions)); } catch (e) { /* gilt dann nur bis zum Neuladen */ } };

  let game = null;
  let crosshair = 'cross';

  const icon = (d, color) => `<svg viewBox="0 0 12 12" aria-hidden="true"><path d="${d}" fill="${color}"/></svg>`;
  const HEART = 'M1 2h3v1h1v1h2V3h1V2h3v1h1v3h-1v1h-1v1H9v1H8v1H7v1H5v-1H4V9H3V8H2V7H1V6H0V3h1z';
  const ARMOR = 'M1 1h3v1h4V1h3v4h-2v6H3V5H1z';
  const FOOD = 'M6 1h4v1h1v4H9v1H7v2H5v2H1V8h2V6h1V3h1V2h1z';
  const ITEMS = [
    ['M9 0h3v3L6 9l1 1-1 1-2-2-2 3-2-2 3-2-2-2 1-1 1 1z', '#3fe0d8'], ['M4 2h2V0h2v2h1v1h2v6h-2v2H7v-1H5v1H3V9H1V3h2V2z', '#ffd23f'],
    ['M4 0h4v1H7v3h2v1h1v5H9v1H3v-1H2V5h1V4h2V1H4z', '#ff5d8f'], ['M4 1h4v1h2v2h1v4h-1v2H8v1H4v-1H2V8H1V4h1V2h2z', '#35c9a0'],
    ['M4 0h4v4h3v2H8v6H4V6H1V4h3z', '#ffcf4a'], ['M1 3h10v6H1z', '#b98a55'], ['M2 2h8v8H2z', '#8d929c'], ['M5 1h2v10H5zM1 5h10v2H1z', '#9a4dff'], ['M2 4h8v6H2zM4 2h4v2H4z', '#ff6a2a'],
  ];
  const pips = (path, color, n, full) => Array.from({ length: n }, (_, i) => icon(path, i < full ? color : '#3a3a3a')).join('');
  const list = (rows) => rows.map(([a, b, cls = '']) => `<li><span>${a}</span><b class="${cls}">${b}</b></li>`).join('');

  const WIDGETS = () => ({
    bar: '<div class="g-row"><b class="g-violet">Skyline_</b><span><b data-live="fps">60</b> FPS</span><span><b>29</b> ms</span><span data-live="clock">00:00</span></div>',
    coords: '<div class="g-row"><span data-live="xyz">x 0 y 0 z 0</span><span><b>20.0</b> TPS</span><span><b>0.0</b> BPS</span></div>',
    stats: `<ul>${list([[t('sh.sat'), '18.4'], [t('sh.cooldown'), '2.1 s'], [t('sh.deathpoint'), '142 m']])}</ul>`,
    target: `<div class="g-target"><canvas class="avatar" data-view="face"></canvas><div><b>Dummy</b><div class="bar"><i data-live="healthbar"></i></div><small><span data-live="health">20.0</span> ${t('pv.health')} · ${t('pv.armor')} 16 · 6,0 m</small></div></div>`,
    score: `<strong>Aetheris</strong><ul>${list([[t('sh.rank'), 'Elite', 'g-violet'], [t('sh.coins'), '3 374', 'g-gold'], [t('sh.hits'), '<span data-live="hits">0</span>', 'g-green'], [t('sh.kills'), '<span data-live="kills">0</span>', 'g-red']])}</ul>`,
    potions: `<ul>${list([[t('pv.speed'), '1:24', 'g-cyan'], [t('pv.night'), '4:02', 'g-violet'], [t('pv.strength'), '0:37', 'g-red']])}</ul>`,
    keys: `<div class="g-keys">${['W', 'A', 'S', 'D'].map((k) => `<kbd data-key="${k.toLowerCase()}" style="grid-area:${k.toLowerCase()}">${k}</kbd>`).join('')}<kbd data-key="lmb" style="grid-area:l">LMB</kbd><kbd data-key="rmb" style="grid-area:r">RMB</kbd><kbd data-key=" " style="grid-area:j" aria-label="Space">␣</kbd></div>`,
    hotbar: `<div class="g-pips"><span>${pips(ARMOR, '#d7dde8', 10, 8)}</span><span></span><span>${pips(HEART, '#ff3b4e', 10, 9)}</span><span>${pips(FOOD, '#e8a23c', 10, 9)}</span></div><div class="g-slots">${ITEMS.map(([d, c], i) => `<i class="${i ? '' : 'on'}">${icon(d, c)}${i > 0 && i < 4 ? `<small>${[16, 8, 8][i - 1]}</small>` : ''}</i>`).join('')}</div>`,
    totem: `<div class="g-row">${icon(ITEMS[4][0], '#ffcf4a')}<b class="g-gold">× 2</b></div>`,
    tnt: '<div class="g-row"><b class="g-red">TNT</b><b data-live="tnt">4.0 s</b></div>',
    armor: `<div class="g-row"><b class="g-gold">⚠</b><span>${t('sh.lowArmor')}</span></div>`,
  });

  function hit() {
    const time = now();
    if (time - game.killedAt < 1.4) return;
    game.hitAt = time;
    game.hits++;
    game.health = Math.max(0, game.health - 3.5);
    const kill = game.health === 0;
    game.bursts.push({ at: time, kill });
    if (kill) { game.killedAt = time; game.kills++; game.health = 20; }
    update();
  }
  const jump = () => { game.jumpAt = now(); };

  function update() {
    const root = $('#showcase');
    if (!root || !game) return;
    const set = (key, value) => { const el = $(`[data-live="${key}"]`, root); if (el) el.textContent = value; };
    const date = new Date();
    set('fps', Math.round(game.fps));
    set('clock', date.toLocaleTimeString('de-DE'));
    set('xyz', `x ${Math.round(13 + game.yaw * 4)} y 86 z 50`);
    set('hits', game.hits);
    set('kills', game.kills);
    set('health', game.health.toFixed(1));
    set('tnt', `${(4 - (date.getTime() / 1000) % 4).toFixed(1)} s`);
    const bar = $('[data-live="healthbar"]', root);
    if (bar) bar.style.width = `${game.health * 5}%`;
  }

  const press = (key, on) => $(`#showcase [data-key="${key}"]`)?.classList.toggle('on', on);

  /* HUD-Elemente per Maus, Finger oder Pfeiltasten verschieben */
  function movable(el, stage) {
    const id = el.dataset.hud;
    const place = (x, y) => {
      const box = stage.getBoundingClientRect(), own = el.getBoundingClientRect();
      positions[id] = [Math.min(Math.max(0, x), Math.max(0, 100 - (own.width / box.width) * 100)), Math.min(Math.max(0, y), Math.max(0, 100 - (own.height / box.height) * 100))];
      [el.style.left, el.style.top] = positions[id].map((v) => `${v}%`);
    };
    let grip = null;
    el.addEventListener('pointerdown', (e) => {
      e.stopPropagation();
      const own = el.getBoundingClientRect();
      grip = [e.clientX - own.left, e.clientY - own.top];
      el.setPointerCapture(e.pointerId);
    });
    el.addEventListener('pointermove', (e) => {
      if (!grip) return;
      const box = stage.getBoundingClientRect();
      place(((e.clientX - box.left - grip[0]) / box.width) * 100, ((e.clientY - box.top - grip[1]) / box.height) * 100);
    });
    for (const type of ['pointerup', 'pointercancel']) el.addEventListener(type, () => { if (grip) { grip = null; remember(); } });
    el.addEventListener('keydown', (e) => {
      const step = { ArrowLeft: [-2, 0], ArrowRight: [2, 0], ArrowUp: [0, -2], ArrowDown: [0, 2] }[e.key];
      if (!step) return;
      e.preventDefault();
      e.stopPropagation();
      place(positions[id][0] + step[0], positions[id][1] + step[1]);
      remember();
    });
  }

  const choice = (group, ids, active, label) => ids.map((id) => `<button type="button" class="btn btn-sm" data-set="${group}" data-value="${id}" aria-pressed="${id === active}">${label(id)}</button>`).join('');

  function build() {
    const root = $('#showcase');
    game ??= window.WScene.defaults();
    root.innerHTML = `
      <div class="game on-dark" tabindex="0" role="application" aria-label="${t('sh.aria')}">
        <canvas class="view fill" data-view="game" aria-hidden="true"></canvas>
        <div class="crosshair" data-style="${crosshair}" aria-hidden="true"></div>
        ${Object.entries(WIDGETS()).map(([id, html]) => `<div class="ghud ghud-${id}" data-hud="${id}" tabindex="0" style="left:${positions[id][0]}%;top:${positions[id][1]}%">${html}</div>`).join('')}
      </div>
      <p class="hint game-hint">${t('sh.hint')}</p>
      <div class="game-controls panel">
        <fieldset><legend>${t('sh.sky')}</legend><div class="options">${choice('sky', window.WScene.SKY_IDS, game.sky, (id) => id[0].toUpperCase() + id.slice(1))}</div></fieldset>
        <fieldset><legend>${t('sh.weather')}</legend><div class="options">${choice('weather', ['clear', 'rain', 'snow'], game.weather, (id) => t(`sh.${id}`))}</div></fieldset>
        <fieldset><legend>${t('sh.crosshair')}</legend><div class="options">${choice('crosshair', ['cross', 'dot', 'ring'], crosshair, (id) => t(`sh.${id}`))}</div></fieldset>
        <fieldset class="wide"><legend>${t('sh.effects')}</legend><div class="options">${Object.entries(game.fx).map(([id, on]) => `<button type="button" class="btn btn-sm" data-fx="${id}" aria-pressed="${on}">${t(`sh.fx.${id}`)}</button>`).join('')}</div></fieldset>
        <label class="range"><span>${t('sh.time')}</span><input type="range" min="0" max="100" value="${Math.round(game.day * 100)}" data-day></label>
        <div class="row"><button type="button" class="btn btn-solid btn-sm" data-do="hit">${t('sh.hit')}</button><button type="button" class="btn btn-sm" data-do="jump">${t('sh.jump')}</button><button type="button" class="btn btn-sm" data-do="reset">${t('sh.reset')}</button></div>
      </div>`;
    const stage = $('.game', root);
    const canvas = $('canvas[data-view="game"]', root);
    canvas.game = game;
    $$('.ghud', root).forEach((el) => movable(el, stage));

    let drag = null;
    stage.addEventListener('contextmenu', (e) => e.preventDefault());
    stage.addEventListener('pointerdown', (e) => {
      if (e.button === 2) { press('rmb', true); return; }
      drag = { x: e.clientX, y: e.clientY, moved: false };
      press('lmb', true);
      stage.setPointerCapture(e.pointerId);
    });
    stage.addEventListener('pointermove', (e) => {
      if (!drag) return;
      const dx = e.clientX - drag.x, dy = e.clientY - drag.y;
      if (!drag.moved && Math.hypot(dx, dy) < 5) return;
      game.yaw = Math.min(0.9, Math.max(-0.9, game.yaw - dx * 0.004));
      game.pitch = Math.min(0.7, Math.max(-0.45, game.pitch + dy * 0.004));
      drag = { x: e.clientX, y: e.clientY, moved: true };
    });
    for (const type of ['pointerup', 'pointercancel']) stage.addEventListener(type, () => {
      if (drag && !drag.moved && type === 'pointerup') hit();
      drag = null;
      press('lmb', false);
      press('rmb', false);
    });
    stage.addEventListener('keydown', (e) => {
      const key = e.key.toLowerCase();
      if (key === ' ') { e.preventDefault(); jump(); }
      if (key === 'enter' && e.target === stage) hit();
      const turn = { arrowleft: [-0.1, 0], arrowright: [0.1, 0], arrowup: [0, 0.08], arrowdown: [0, -0.08] }[key];
      if (turn) { e.preventDefault(); game.yaw = Math.min(0.9, Math.max(-0.9, game.yaw + turn[0])); game.pitch = Math.min(0.7, Math.max(-0.45, game.pitch + turn[1])); }
      press(key, true);
    });
    stage.addEventListener('keyup', (e) => press(e.key.toLowerCase(), false));

    $('.game-controls', root).addEventListener('click', (e) => {
      const button = e.target.closest('button');
      if (!button) return;
      const { set, value, fx, do: action } = button.dataset;
      if (set) {
        if (set === 'crosshair') { crosshair = value; $('.crosshair', root).dataset.style = value; } else game[set] = value;
        $$(`[data-set="${set}"]`, root).forEach((b) => b.setAttribute('aria-pressed', b === button));
      } else if (fx) {
        game.fx[fx] = !game.fx[fx];
        button.setAttribute('aria-pressed', game.fx[fx]);
      } else if (action === 'hit') hit();
      else if (action === 'jump') jump();
      else if (action === 'reset') {
        positions = { ...HOME };
        remember();
        $$('.ghud', root).forEach((el) => ([el.style.left, el.style.top] = HOME[el.dataset.hud].map((v) => `${v}%`)));
      }
    });
    $('[data-day]', root).addEventListener('input', (e) => (game.day = e.target.value / 100));
    update();
  }

  if ($('#showcase')) setInterval(update, 100);
  window.WShowcase = { build };
})();
