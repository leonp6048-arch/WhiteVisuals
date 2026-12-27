/* HUD-Elemente aus dem Client als HTML (window.WHud): im Hintergrund der Startseite zum Anfassen (ziehen, Rechtsklick = Einstellungen, Rahmen
   mit Hilfslinien wie im Spiel) und in den vier Feldern unter dem Menü. Namen und Icons kommen aus dem Mod (js/modules-data.js). */
(function () {
  'use strict';
  const DATA = window.WV_MODULES, home = document.getElementById('home');
  if (!DATA || !home) return;
  const page = document.documentElement;
  const t = (key, vars) => window.I18N.t(key, vars);
  const L = () => ({ de: 0, en: 1, uk: 2, ru: 3 })[window.I18N.lang] ?? 1;
  const byId = new Map(DATA.modules.map((m) => [m.id, m]));
  const name = (id) => byId.get(id).name[L()];
  const ico = (id) => {
    const i = byId.get(id).icon;
    return `<i class="w-ic"><span class="mod-ico" style="--ix:${(i % DATA.cols) * 100 / (DATA.cols - 1)}%;--iy:${Math.floor(i / DATA.cols) * 100 / Math.max(1, DATA.rows - 1)}%;--icols:${DATA.cols};--irows:${DATA.rows}"></span></i>`;
  };
  const line = (d) => `<i class="w-ic"><svg viewBox="0 0 24 24"><path d="${d}"/></svg></i>`;
  const GLOBE = 'M12 3a9 9 0 100 18 9 9 0 000-18zM3 12h18M12 3c3.500 3 3.500 15 0 18M12 3c-3.500 3-3.500 15 0 18', BOLT = 'M13 3L5 14h6l-1 7 8-11h-6z', SERVER = 'M4 5h16v6H4zM4 13h16v6H4zM8 8v.01M8 16v.01';
  const MOUSE = '<svg class="w-mouse" viewBox="0 0 24 24"><rect x="6" y="2.500" width="12" height="19" rx="6"/><path d="M12 2.500v7M6 9.500h12"/><path class="w-fill" d="M12 2.500a6 6 0 016 6v1h-6z"/></svg>';

  const pill = (icon, body) => `<div class="w-pill">${icon}${body}</div>`;
  const panel = (id, rows) => `<div class="w-panel">${pill(ico(id), `<b>${name(id)}</b>`)}<ul class="w-card">${rows.join('')}</ul></div>`;
  const row = (icon, label, end) => `<li>${icon}<b>${label}</b>${end}</li>`;
  /* Restzeit als kleiner Ring: share = Anteil, der noch übrig ist */
  const timer = (text, share) => `<span>${text}</span><svg class="w-ring" viewBox="0 0 12 12"><circle cx="6" cy="6" r="4.500"/><circle cx="6" cy="6" r="4.500" pathLength="1" style="stroke-dasharray:${share} 1"/></svg>`;
  const key = (...k) => k.map((x) => `<kbd>${x}</kbd>`).join('');
  const gem = (c) => `<i class="w-gem" style="--g:${c}"></i>`;

  const BUILD = {
    fps: () => pill(line(BOLT), '<b data-live="fps">144</b><span>FPS</span>'),
    ping: () => pill(line(GLOBE), '<b>14</b><span>MS</span>'),
    tps: () => pill(line(SERVER), '<b>19.8</b><span>TPS</span>'),
    coords: () => pill(ico('coords'), '<span>X</span><b data-live="x">-146</b><span>Y</span><b data-live="y">80</b><span>Z</span><b data-live="z">812</b>'),
    speed: () => pill(ico('speed'), '<b>5.61</b><span>BPS</span>'),
    cps: () => pill(ico('cps'), '<b data-live="cps">0</b><span>CPS</span>'),
    date: () => pill(ico('date'), '<b data-live="clock">18:00</b>'),
    itemcounter: () => pill(ico('itemcounter'), '<b>48</b><span>×</span>'),
    compass: () => `<div class="w-compass"><span>SE</span><i></i><i></i><b>S</b><i></i><i></i><span>SW</span></div>`,
    potions: () => panel('potions', [row(gem('#58c7ff'), t('pv.speed'), timer('1:24', 0.7)), row(gem('#ff6b6b'), t('pv.strength'), timer('0:37', 0.35)), row(gem('#8f8cff'), t('pv.night'), timer('4:02', 0.9))]),
    cooldowns: () => panel('cooldowns', [row(gem('#2fb58c'), 'Ender Pearl', timer('0:05', 0.5)), row(gem('#ffc53d'), 'Golden Apple', timer('0:03', 0.3)), row(gem('#b07cff'), 'Chorus', timer('0:05', 0.8))]),
    hotkeys: () => panel('hotkeys', [row(ico('zoom'), name('zoom'), key('C')), row(ico('bright'), name('bright'), key('^', 'B')), row(ico('freelook'), name('freelook'), key('V'))]),
    waypoints: () => panel('waypoints', [row(gem('#4dffb5'), t('pv.home'), '<span>124 m</span>'), row(gem('#ffb13d'), t('pv.farm'), '<span>512 m</span>'), row(gem('#ff6b6b'), t('sh.deathpoint'), '<span>38 m</span>')]),
    friends: () => panel('friends', [['Alex', 1], ['Steve', 1], ['Noor', 0]].map(([n, on]) => row(`<i class="w-av">${n[0]}</i>`, n, `<em class="${on ? 'is-on' : ''}">${t(on ? 'more.online' : 'more.offline')}</em>`))),
    keystrokes: () => `<div class="w-keys">${['w', 'a', 's', 'd'].map((k) => `<kbd data-k="${k}" style="grid-area:${k}">${k.toUpperCase()}</kbd>`).join('')}<kbd data-k="0" style="grid-area:l">LMB</kbd><kbd data-k="2" style="grid-area:r">RMB</kbd></div>`,
    targethud: () => '<div class="w-card w-target"><canvas data-view="face" width="64" height="64"></canvas><div><p><b>Steve</b><span>18</span></p><small>3.2 m</small></div><i style="--v:.9"></i></div>',
  };
  const MODULE = { fps: 'island', ping: 'island', tps: 'island' }; // Teile der Island-Leiste; sonst heißt das Element wie sein Modul

  /* ---------- Vier Felder unter dem Menü ---------- */
  const loop = (cls, items, i) => `<div class="${cls}" style="--n:${i}"><div>${items.join('')}</div><div>${items.join('')}</div></div>`;
  function board() {
    const root = document.getElementById('board');
    if (!root) return;
    const WALL = [['potions', 'friends', 'cooldowns'], ['waypoints', 'hotkeys', 'potions'], ['hotkeys', 'potions', 'friends'], ['cooldowns', 'waypoints', 'hotkeys'], ['friends', 'cooldowns', 'potions']];
    root.querySelector('[data-board="hud"]').innerHTML = WALL.map((ids, i) => loop('b-col', ids.map((id) => BUILD[id]()), i)).join('');
    const say = (id, text) => pill(ico(id), `<b>${name(id)}</b><span>${text}</span>`), on = t('w.on'), off = t('w.off');
    const LINES = [
      [say('zoom', on), BUILD.tps(), say('itemcounter', '× 48'), say('sky', on), BUILD.ping(), say('waypoints', '812 m')],
      [BUILD.coords(), say('fireaura', on), BUILD.fps(), say('friends', 'Alex'), say('trails', off)],
      [say('potions', '1:24'), BUILD.ping(), say('keystrokes', on), BUILD.speed(), say('totems', '× 3')],
      [say('armorhud', '92 %'), BUILD.tps(), say('blockoverlay', off), BUILD.date(), say('hotkeys', 'V')],
      [BUILD.fps(), say('wings', on), say('cooldowns', '0:05'), BUILD.coords(), say('swing', on)],
      [say('compass', 'S'), BUILD.speed(), say('chestview', on), BUILD.ping(), say('particles', on)],
    ];
    root.querySelector('[data-board="lines"]').innerHTML = LINES.map((items, i) => loop('b-line', items, i)).join('');
    root.querySelector('[data-board="gui"]').innerHTML = `<div class="b-sheet b-back">${window.WMenu.sheet('sky')}</div><div class="b-sheet b-front">${window.WMenu.sheet('targethud')}</div>`;
    root.querySelector('[data-board="configs"]').innerHTML = `<div class="b-sheet b-front">${window.WMenu.config('Nebula', true)}</div><div class="b-sheet b-side">${window.WMenu.config('Kristall', false)}</div>`;
    for (const el of home.querySelectorAll('[data-w]')) el.innerHTML = BUILD[el.dataset.w]();
    root.querySelectorAll('[data-shade]').forEach((b) => b.setAttribute('aria-label', t(`w.${b.dataset.shade}`)));
    if (root.dataset.wired) return;
    root.dataset.wired = '1';
    root.addEventListener('click', (e) => {
      const shade = e.target.closest('[data-shade]')?.dataset.shade;
      if (!shade) return;
      root.classList.toggle('w-light', shade === 'light');
      root.querySelectorAll('[data-shade]').forEach((b) => b.setAttribute('aria-pressed', b.dataset.shade === shade));
    });
    new IntersectionObserver(([e]) => root.classList.toggle('is-seen', e.isIntersecting)).observe(root); // Laufbänder nur, solange man sie sieht
  }

  /* ---------- Hintergrund: Elemente links und rechts neben dem Inhalt ---------- */
  // Abschnitt, Element, Seite, Abstand zum Inhalt in px, Höhe im Abschnitt in %
  const FIELD = [
    ['start', 'ping', 'l', 60, 12], ['start', 'potions', 'l', 24, 27], ['start', 'fps', 'l', 34, 52], ['start', 'targethud', 'l', 26, 78],
    ['start', 'keystrokes', 'r', 34, 11], ['start', 'coords', 'r', 24, 33], ['start', 'hotkeys', 'r', 30, 50], ['start', 'cps', 'r', 60, 80],
    ['film', 'tps', 'l', 50, 14], ['film', 'waypoints', 'l', 24, 48], ['film', 'date', 'r', 44, 22], ['film', 'cooldowns', 'r', 24, 60],
    ['more', 'friends', 'l', 26, 30], ['more', 'speed', 'r', 40, 44], ['tarife', 'compass', 'r', 20, 30], ['tarife', 'itemcounter', 'l', 50, 60], ['support', 'fps', 'l', 40, 40], ['support', 'potions', 'r', 26, 34],
  ];
  const items = [];
  const box = document.createElement('div'), tip = document.createElement('div'), menu = document.createElement('div');
  const wide = matchMedia('(min-width: 1340px) and (pointer: fine)');

  function field() {
    for (const [section, id, side, gap, top] of FIELD) {
      const el = document.createElement('div');
      el.className = `w-item w-${side}`;
      el.dataset.rc = '';
      el.setAttribute('aria-hidden', 'true');
      el.style.cssText = `--gap:${gap}px;top:${top}%`;
      document.getElementById(section).append(el);
      const item = { el, id, x: 0, y: 0, size: 100, opacity: 100, color: '', card: true };
      el.item = item;
      items.push(item);
    }
    box.className = 'w-box';
    box.innerHTML = '<u></u><u></u><s></s><s></s><i></i><em></em>';
    tip.className = 'w-tip';
    menu.className = 'w-menu';
    menu.hidden = true;
    for (const el of [box, tip]) el.setAttribute('aria-hidden', 'true');
    document.body.append(box, tip, menu);
    wire();
  }

  function style(item) {
    const s = item.el.style;
    s.transform = `translate(${item.x}px,${item.y}px) scale(${item.size / 100})`;
    s.setProperty('--w-o', item.opacity / 100);
    item.color ? s.setProperty('--w-c', item.color) : s.removeProperty('--w-c');
    item.el.classList.toggle('no-card', !item.card);
  }

  /* Rahmen: vier Linien über das ganze Bild, Ecken, Schraffur und die Position wie beim Verschieben im Spiel */
  function outline(item) {
    box.classList.toggle('is-on', Boolean(item));
    if (!item) return;
    const r = item.el.getBoundingClientRect(), p = 7;
    box.style.cssText = `--l:${r.left - p}px;--t:${r.top - p}px;--w:${r.width + 2 * p}px;--h:${r.height + 2 * p}px`;
    box.lastChild.textContent = `X ${Math.round(r.left)}  Y ${Math.round(r.top)}`;
  }

  function openMenu(item) {
    const range = (id, min, max) => `<label><span>${t(`w.${id}`)}</span><output>${item[id]} %</output><input type="range" min="${min}" max="${max}" value="${item[id]}" data-set="${id}"></label>`;
    const id = MODULE[item.id] ?? item.id;
    menu.item = item;
    menu.innerHTML = `<header>${ico(id)}<b>${name(id)}</b><button type="button" data-close aria-label="${t('w.close')}">×</button></header>
      ${range('size', 60, 180)}${range('opacity', 20, 100)}
      <label class="w-check"><span>${t('w.card')}</span><input type="checkbox" data-set="card"${item.card ? ' checked' : ''}><i></i></label>
      <div class="w-colors">${['', '#4dffb5', '#58c7ff', '#8f7bff', '#ff74d4', '#ff6b6b', '#ffc53d'].map((c) => `<button type="button" data-color="${c}" style="--c:${c || '#e8f4fb'}" aria-pressed="${c === item.color}" aria-label="${c || t('w.reset')}"></button>`).join('')}</div>
      <button type="button" class="w-reset" data-reset>${t('w.reset')}</button>`;
    menu.hidden = false;
    const r = item.el.getBoundingClientRect(), m = menu.getBoundingClientRect();
    menu.style.left = `${Math.max(12, Math.min(innerWidth - m.width - 12, r.left))}px`;
    menu.style.top = `${r.bottom + 14 + m.height > innerHeight ? Math.max(12, r.top - m.height - 14) : r.bottom + 14}px`;
    menu.querySelector('input').focus({ preventScroll: true });
  }

  function wire() {
    let drag = null;
    const closeMenu = () => { menu.hidden = true; outline(null); };
    const hide = () => tip.classList.remove('is-on');
    document.addEventListener('pointerover', (e) => {
      const target = e.target.closest?.('[data-rc]');
      if (drag) return;
      if (target?.item) outline(target.item);
      else if (menu.hidden) outline(null);
      tip.classList.toggle('is-on', Boolean(target) && e.pointerType === 'mouse' && !e.target.closest('.gm-opts'));
    });
    document.addEventListener('pointermove', (e) => {
      if (tip.classList.contains('is-on')) tip.style.transform = `translate(${Math.min(e.clientX + 16, innerWidth - tip.offsetWidth - 8)}px,${e.clientY + 18}px)`;
      if (!drag) return;
      const { item } = drag, r = drag.rect, dx = e.clientX - drag.x, dy = e.clientY - drag.y;
      item.x = drag.ox + Math.max(4 - r.left, Math.min(innerWidth - 4 - r.right, dx));
      item.y = drag.oy + Math.max(4 - r.top, Math.min(innerHeight - 4 - r.bottom, dy));
      style(item);
      outline(item);
    }, { passive: true });
    document.addEventListener('pointerdown', (e) => {
      if (!menu.hidden && !e.target.closest('.w-menu')) closeMenu();
      const el = e.target.closest?.('.w-item');
      if (!el || e.button) return;
      e.preventDefault();
      drag = { item: el.item, x: e.clientX, y: e.clientY, ox: el.item.x, oy: el.item.y, rect: el.getBoundingClientRect() };
      page.classList.add('w-drag');
      hide();
    });
    for (const type of ['pointerup', 'pointercancel', 'blur']) addEventListener(type, () => { drag = null; page.classList.remove('w-drag'); });
    document.addEventListener('contextmenu', (e) => {
      const el = e.target.closest?.('.w-item');
      if (!el) return;
      e.preventDefault();
      hide();
      openMenu(el.item);
      outline(el.item);
    });
    addEventListener('scroll', () => { hide(); if (box.classList.contains('is-on')) closeMenu(); }, { passive: true });
    addEventListener('keydown', (e) => { if (e.key === 'Escape' && !menu.hidden) closeMenu(); });
    menu.addEventListener('input', (e) => {
      const { set } = e.target.dataset;
      menu.item[set] = e.target.type === 'checkbox' ? e.target.checked : Number(e.target.value);
      if (set !== 'card') e.target.previousElementSibling.textContent = `${e.target.value} %`;
      style(menu.item);
      outline(menu.item);
    });
    menu.addEventListener('click', (e) => {
      const button = e.target.closest('button');
      if (!button) return;
      if ('close' in button.dataset) return closeMenu();
      if ('reset' in button.dataset) Object.assign(menu.item, { x: 0, y: 0, size: 100, opacity: 100, color: '', card: true });
      else menu.item.color = button.dataset.color;
      style(menu.item);
      openMenu(menu.item);
      outline(menu.item);
    });
    addEventListener('wv-module', sync);

    /* Echte Werte: Bildrate, Uhr, Mausposition, Tasten, Klicks */
    const live = (k, value) => home.querySelectorAll(`.w-item [data-live="${k}"]`).forEach((el) => { if (el.textContent !== value) el.textContent = value; });
    const press = (k, on) => home.querySelectorAll(`.w-item [data-k="${k}"]`).forEach((el) => el.classList.toggle('is-down', on));
    addEventListener('keydown', (e) => press(e.code.replace('Key', '').toLowerCase(), true)); // Lage der Taste, nicht Schriftzeichen: geht auch kyrillisch
    addEventListener('keyup', (e) => press(e.code.replace('Key', '').toLowerCase(), false));
    let clicks = [], frames = 0, mouse = null;
    addEventListener('pointerdown', (e) => { press(e.button, true); clicks.push(performance.now()); });
    addEventListener('pointerup', (e) => press(e.button, false));
    addEventListener('pointermove', (e) => { mouse = e; }, { passive: true });
    const tick = () => { frames++; requestAnimationFrame(tick); };
    requestAnimationFrame(tick);
    let since = performance.now();
    setInterval(() => {
      const now = performance.now();
      clicks = clicks.filter((at) => now - at < 1000);
      if (!document.hidden && wide.matches) {
        live('cps', String(clicks.length));
        live('fps', String(Math.round(frames * 1000 / (now - since))));
        live('clock', new Date().toTimeString().slice(0, 5));
        if (mouse) { live('x', String(Math.round(mouse.clientX - innerWidth / 2))); live('z', String(Math.round(mouse.clientY + scrollY))); }
      }
      frames = 0;
      since = now;
    }, 500);
  }

  /* Im Menü ausgeschaltet = hier auch weg */
  const sync = () => items.forEach((item) => { item.el.hidden = !window.WMenu.isOn(MODULE[item.id] ?? item.id); });

  function build() {
    if (!items.length) field();
    tip.innerHTML = `${MOUSE}<b>${t('w.right')}</b><span>${t('w.settings')}</span>`;
    for (const item of items) item.el.innerHTML = BUILD[item.id]();
    sync();
    board();
  }
  window.WHud = { build };
})();
