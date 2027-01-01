/* Menü wie im Spiel: sechs Spalten mit allen Modulen des Mods, Klick schaltet ein und aus, Rechtsklick oder Pfeil klappt die Einstellungen auf.
   Unten Configs, Design, Wegpunkte und Freunde, die Suche und die Farbthemen. Daten aus dem Mod (js/modules-data.js). Nichts wird gespeichert. */
(function () {
  'use strict';

  const DATA = window.WV_MODULES;
  if (!DATA) return;
  const $ = (s, root = document) => root.querySelector(s);
  const LANG_INDEX = { de: 0, en: 1, uk: 2, ru: 3 };
  const lang = () => LANG_INDEX[window.I18N?.lang ?? document.documentElement.lang] ?? 1;
  const t = (key, vars) => window.I18N?.t(key, vars) ?? key;
  const esc = (v) => String(v).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]);
  const word = (kind, name) => DATA.labels?.[kind]?.[name]?.[lang()] ?? name;
  const byId = new Map(DATA.modules.map((m) => [m.id, m]));
  // Eingeschaltet wie in einer typischen Config, damit das Menü nicht leer wirkt
  const on = new Set(['island', 'targethud', 'armorhud', 'keystrokes', 'potions', 'hotkeys', 'cooldowns', 'coords', 'speed', 'cps', 'compass', 'date', 'itemcounter',
    'hitmarker', 'fireaura', 'sky', 'particles', 'trails', 'wings', 'swing', 'zoom', 'freelook', 'waypoints', 'friends', 'blockoverlay', 'cubefield']);
  const state = new Map(); // "modul.option" → Wert
  const SWATCHES = ['#ffffff', '#ff4d5e', '#ff9a3d', '#ffd23f', '#4dff88', '#4fe3ff', '#8f7bff', '#ff74d4'];
  let query = '', page = ''; // page: '' = Spalten, sonst 'configs', 'design', 'waypoints', 'friends'
  const bundleOf = new Map(DATA.bundles.flatMap((b) => b.mods.map((id) => [id, b])));
  const unfolded = new Set(['hits']); // aufgeklappte Sammel-Einträge
  const opened = new Set(); // Module mit aufgeklappten Einstellungen
  const keys = new Map(); // Modul → Taste
  let binding = null; // Modul, das gerade auf eine Taste wartet
  const DESIGN = { id: 'design', opts: DATA.design };
  // Configs: open = offen, known = verschlossen mit bekanntem Schlüssel, shut = Schlüssel fehlt. Nur zum Ausprobieren, ohne Verschlüsselung
  const configs = Object.entries(DATA.configs).map(([name, mods]) => ({ name, mods, lock: 'open', key: '' }));
  let picked = 0, note = '';

  const icon = (m) => {
    const x = (m.icon % DATA.cols) * 100 / (DATA.cols - 1), y = Math.floor(m.icon / DATA.cols) * 100 / Math.max(1, DATA.rows - 1);
    return `<span class="mod-ico" style="--ix:${x}%;--iy:${y}%;--icols:${DATA.cols};--irows:${DATA.rows}" aria-hidden="true"></span>`;
  };
  const value = (m, o) => state.get(`${m.id}.${o[1]}`) ?? o[2];
  const fmt = (n) => (Math.round(n * 10) / 10).toString();

  /* Eine Einstellung als Zeile in der Karte */
  function option(m, o) {
    const key = `${m.id}.${o[1]}`, name = esc(word('option', o[1])), v = value(m, o);
    if (o[0] === 't') return `<label class="am-row am-check"><span>${name}</span><input type="checkbox" data-key="${key}"${v ? ' checked' : ''}><i aria-hidden="true"></i></label>`;
    if (o[0] === 's') return `<div class="am-row am-slide"><span>${name}</span><output>${fmt(v)}</output>
      <input type="range" min="${o[3]}" max="${o[4]}" step="${o[4] - o[3] > 20 ? 1 : 0.1}" value="${v}" data-key="${key}" aria-label="${name}"></div>`;
    if (o[0] === 'c') return `<label class="am-row am-pick"><span>${name}</span><select data-key="${key}">${
      o[3].map((c) => `<option value="${c}"${c === v ? ' selected' : ''}>${esc(word('choice', c))}</option>`).join('')}</select></label>`;
    const hex = v === 'accent' ? '#ffffff' : v;
    return `<div class="am-row am-color"><span>${name}</span><b>${esc(hex.toUpperCase())}</b><div class="am-sw">${
      SWATCHES.map((c) => `<button type="button" data-key="${key}" data-color="${c}" style="--c:${c}"${c === hex.toLowerCase() ? ' aria-pressed="true"' : ''} aria-label="${c}"></button>`).join('')}</div></div>`;
  }

  const keyChip = (m) => `<button type="button" class="am-key" data-bind="${m.id}" title="${esc(t('am.bind'))}" aria-label="${esc(t('am.bind'))}: ${esc(keys.get(m.id) ?? t('am.none'))}">${
    esc(binding === m.id ? '…' : keys.get(m.id) ?? t('am.none'))}</button>`;
  const toggle = (m) => `<button type="button" class="am-toggle" role="switch" aria-checked="${on.has(m.id)}" data-toggle="${m.id}" aria-label="${esc(m.name[lang()])}"></button>`;

  /* Eine Zeile in der Spalte; aufgeklappt mit Beschreibung, Einstellungen, Taste und Zurücksetzen */
  function row(m) {
    const L = lang(), open = opened.has(m.id), name = esc(m.name[L]);
    return `<li class="gm-row${on.has(m.id) ? ' is-on' : ''}${bundleOf.has(m.id) ? ' is-kid' : ''}${open ? ' is-open' : ''}" data-mod="${m.id}" data-rc>
      <button type="button" class="gm-name" data-toggle="${m.id}" aria-pressed="${on.has(m.id)}">${name}</button>
      <button type="button" class="gm-more" data-more="${m.id}" aria-expanded="${open}" aria-label="${name}: ${esc(t('w.settings'))}">${svg('M7 10l5 5 5-5')}</button>
      ${open ? `<div class="gm-opts"><p>${esc(m.desc[L])}</p>${(m.opts ?? []).map((o) => option(m, o)).join('')}
        <div class="am-row"><span>${esc(t('am.bind'))}</span>${keyChip(m)}</div><button type="button" class="am-act" data-reset="${m.id}">${esc(t('w.reset'))}</button></div>` : ''}</li>`;
  }

  /* Sammel-Eintrag: ähnliche Module in einer Zeile, aufgeklappt stehen sie darunter */
  function setRow(b) {
    const open = unfolded.has(b.id), active = b.mods.filter((id) => on.has(id)).length;
    return `<li class="gm-row gm-set${active ? ' is-on' : ''}${open ? ' is-unfolded' : ''}"><button type="button" class="gm-name" data-set="${b.id}" aria-expanded="${open}">
      <span>${esc(b.name[lang()])}</span>${active ? `<em>${active}</em>` : ''}${svg('M7 10l5 5 5-5')}</button></li>`;
  }
  const bundle = (b) => setRow(b) + (unfolded.has(b.id) ? b.mods.map((id) => row(byId.get(id))).join('') : '');

  /* Einzelnes Einstellungsblatt und Config-Blatt für die Felder unter dem Menü (js/hud.js) */
  function sheet(id) {
    const m = byId.get(id);
    return `<header>${icon(m)}<b>${esc(m.name[lang()])}</b>${toggle(m)}</header><p>${esc(m.desc[lang()])}</p>${m.opts.slice(0, 5).map((o) => option(m, o)).join('')}`;
  }
  function config(name, locked) {
    const mods = DATA.configs[name];
    return `<header>${svg(PAGE_ICON.configs)}<b>${esc(name)}</b>${locked ? svg(LOCK) : ''}<em>${cfg('count').replace('%s', mods.length)}</em></header>
      ${locked ? `<h4>${cfg('key')}</h4><code>K7PM-X4QD-9RTB-W2HN</code><p>${esc(t('am.lockinfo'))}</p>` : ''}
      <ul>${mods.slice(1, locked ? 5 : 4).map((id) => byId.get(id)).filter(Boolean).map((m) => `<li>${icon(m)}${esc(m.name[lang()])}</li>`).join('')}</ul>`;
  }

  const cfg = (key) => esc(DATA.labels.config[key][lang()]);
  const LOCK = 'M8 11V8a4 4 0 018 0v3M6 11h12v9H6zM12 14v3';

  function configPage() {
    const c = configs[picked], L = lang(), shut = c.lock === 'shut';
    const names = c.mods.map((id) => byId.get(id)?.name[L]).filter(Boolean).sort((a, b) => a.localeCompare(b));
    const action = (id, label, strong) => `<button type="button" class="am-act${strong ? ' is-strong' : ''}" data-cfg="${id}">${cfg(label)}</button>`;
    return `<div class="am-cfg"><ul>${configs.map((x, i) => `<li><button type="button" data-pick="${i}" aria-pressed="${i === picked}">${esc(x.name)}${x.lock === 'open' ? '' : svg(LOCK)}</button></li>`).join('')}</ul>
      <div><h3>${esc(c.name)}</h3>
        ${shut ? `<p>${cfg('lockhint')}</p><form data-unlock><input name="key" maxlength="24" autocomplete="off" spellcheck="false" placeholder="${cfg('key')}" aria-label="${cfg('key')}"><button class="am-act is-strong">${cfg('open')}</button></form>`
        : `<p><b>${cfg('count').replace('%s', c.mods.length)}</b></p><p>${esc(names.join(', '))}</p><div class="am-acts">${action('load', 'load', true)}${
          c.lock === 'known' ? action('copykey', 'lockcopy') + action('unlock', 'unlock') : action('lock', 'lock')}</div>`}
        <p class="am-note" role="status">${esc(note)}</p>
        ${c.key && c.lock !== 'open' ? `<p class="am-code"><code>${c.key}</code></p>` : ''}
        <p class="am-hint">${esc(t('am.lockinfo'))}</p>
      </div></div>`;
  }

  function designPage() {
    const theme = state.get('design.theme') ?? 'midnight';
    return `<div class="am-design"><h3>${esc(word('option', 'theme'))}</h3><div class="am-themes">${Object.entries(DATA.themes).map(([id, [accent, glass]]) =>
      `<button type="button" data-theme-id="${id}" aria-pressed="${id === theme}" style="--c:${accent};--g:${glass}"><i aria-hidden="true"></i>${esc(word('choice', id))}</button>`).join('')}</div>
      <div class="am-opts">${DESIGN.opts.map((o) => option(DESIGN, o)).join('')}</div>
      <ul class="am-pair">${DATA.modules.filter((m) => m.cat === 'design').map(row).join('')}</ul></div>`;
  }

  /* Akzent und Glas gelten sofort für das ganze Menü, wie im Spiel */
  function paint() {
    const accent = state.get('design.accent'), glass = state.get('design.glasscolor');
    document.querySelectorAll('[data-amenu]').forEach((root) => {
      if (accent) root.style.setProperty('--am', accent);
      if (glass) root.style.setProperty('--am-glass', glass);
    });
  }

  const CAT_ICON = { hud: 'M4 4h7v16H4zM14 4h6v7h-6zM14 14h6v6h-6z', effects: 'M12 3l2 6 6 2-6 2-2 6-2-6-6-2 6-2z', world: 'M12 8a4 4 0 100 8 4 4 0 000-8zM12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M5 19l2-2M17 7l2-2',
    hand: 'M12 4a4 4 0 100 8 4 4 0 000-8zM5 20c.6-4 3-6 7-6s6.400 2 7 6', cosmetics: 'M12 20s-7-4.500-7-10a4 4 0 017-2.500A4 4 0 0119 10c0 5.500-7 10-7 10z', extra: 'M4 7h9M17 7h3M4 17h3M11 17h9M15 5v4M9 15v4' };
  const PAGE_ICON = { configs: 'M4 6h16M4 12h16M4 18h10', design: 'M12 3a9 9 0 100 18c2 0 2-1.500 1.300-2.500-.8-1.200 0-2.500 1.700-2.500h2a4 4 0 004-4c0-5-4-9-9-9zM7.500 11v.01M11 7.500v.01M15.500 8.500v.01',
    waypoints: 'M12 21s7-6 7-11.500a7 7 0 00-14 0C5 15 12 21 12 21zM12 7a2.500 2.500 0 100 5 2.500 2.500 0 000-5z', friends: CAT_ICON.hand };
  const svg = (d) => `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="${d}"/></svg>`;
  const THEMES = ['mono', 'midnight', 'ocean', 'violet', 'sakura', 'ruby', 'sunset', 'emerald']; // Schnellwahl unten, wie im Spiel
  const lists = { friends: [['Alex', 'online'], ['Steve', 'online'], ['Noor', 'offline']], waypoints: [['Base', '-146 / 80 / 812'], ['Portal', '38 / 64 / -210']] };

  const pageName = (id) => (id === 'configs' ? 'Configs' : id === 'design' ? 'Design' : byId.get(id).name[lang()]);
  function listPage(id) {
    const friends = id === 'friends';
    return `<div class="gm-list"><form data-add><input name="name" maxlength="16" required autocomplete="off" spellcheck="false"${friends ? ' pattern="[A-Za-z0-9_]{3,16}"' : ''} placeholder="${esc(t('w.name'))}" aria-label="${esc(t('w.name'))}">
      ${friends ? '' : `<input name="at" maxlength="24" required pattern="-?\\d+[ /]+-?\\d+[ /]+-?\\d+" autocomplete="off" placeholder="X / Y / Z" aria-label="X / Y / Z">`}<button class="am-act is-strong">${esc(t('w.add'))}</button></form>
      <ul>${lists[id].map(([name, info], i) => `<li><i>${esc(name[0].toUpperCase())}</i><b>${esc(name)}</b><span${info === 'online' ? ' class="is-on"' : ''}>${esc(friends ? t(`more.${info}`) : info)}</span><button type="button" data-drop="${i}" aria-label="${esc(t('w.remove'))}: ${esc(name)}">×</button></li>`).join('')}</ul></div>`;
  }

  const columns = () => DATA.cats.map((c) => {
    const list = [...new Set(DATA.modules.map((m) => bundleOf.get(m.id) ?? m))].filter((x) => x.cat === c);
    return `<section class="gm-col" aria-label="${esc(DATA.catNames[c][lang()])}"><h3>${svg(CAT_ICON[c])}${esc(DATA.catNames[c][lang()])}</h3><ul tabindex="-1">${list.map((x) => (x.mods ? bundle(x) : row(x))).join('')}</ul></section>`;
  }).join('');

  function render(root) {
    const theme = state.get('design.theme') ?? 'mono';
    const scroll = [...root.querySelectorAll('.gm-col ul')].map((el) => el.scrollTop), side = $('.gm-cols', root)?.scrollLeft ?? 0;
    root.innerHTML = `<div class="gm">
      ${page ? `<div class="gm-page"><header><button type="button" class="am-act" data-page="">${svg('M15 5l-7 7 7 7')}${esc(t('am.back'))}</button><b>${esc(pageName(page))}</b></header><div>${
        page === 'configs' ? configPage() : page === 'design' ? designPage() : listPage(page)}</div></div>` : `<div class="gm-tabs">${DATA.cats.map((c, i) => `<button type="button" data-col="${i}">${svg(CAT_ICON[c])}${esc(DATA.catNames[c][lang()])}</button>`).join('')}</div><div class="gm-cols">${columns()}</div>`}
      <div class="gm-bar">
        <div class="gm-rail">${Object.keys(PAGE_ICON).map((id) => `<button type="button" data-page="${id}" aria-pressed="${page === id}" title="${esc(pageName(id))}" aria-label="${esc(pageName(id))}">${svg(PAGE_ICON[id])}</button>`).join('')}</div>
        <div class="gm-search"><label>${svg('M11 4a7 7 0 100 14 7 7 0 000-14zM16 16l5 5')}<input type="search" value="${esc(query)}" placeholder="${esc(t('mods.search'))}" aria-label="${esc(t('mods.search'))}"></label><div class="gm-find" hidden></div></div>
        <div class="gm-dots" role="group" aria-label="${esc(word('option', 'theme'))}">${THEMES.map((id) => `<button type="button" data-theme-id="${id}" aria-pressed="${id === theme}" style="--c:${DATA.themes[id][0]}" title="${esc(word('choice', id))}" aria-label="${esc(word('choice', id))}"></button>`).join('')}</div>
      </div><p class="gm-hint">${esc(t(matchMedia('(pointer: coarse)').matches ? 'w.touch' : 'w.hint'))}</p></div>`;
    if (!page) {
      root.querySelectorAll('.gm-col ul').forEach((el, i) => { el.scrollTop = scroll[i] ?? 0; });
      const cols = $('.gm-cols', root);
      cols.scrollTo({ left: side, behavior: 'instant' });
      cols.addEventListener('scroll', () => tab(root), { passive: true });
      tab(root);
    }
    find(root);
  }

  /* Handy: eine Spalte je Seite, die Reiter darüber zeigen die sichtbare */
  function tab(root) {
    const cols = $('.gm-cols', root), bar = $('.gm-tabs', root), at = Math.round(cols.scrollLeft / (cols.scrollWidth / cols.children.length));
    const old = $('[aria-current]', bar), now = bar.children[at];
    if (old === now) return;
    old?.removeAttribute('aria-current');
    now.setAttribute('aria-current', 'true');
    bar.scrollLeft = now.offsetLeft - (bar.clientWidth - now.offsetWidth) / 2;
  }

  /* Trefferliste über der Suche: Name und Spalte */
  function find(root) {
    const L = lang(), q = query.trim().toLowerCase(), list = $('.gm-find', root);
    list.hidden = !q;
    if (!q) return;
    const score = (m) => { const n = m.name[L].toLowerCase(); return n.startsWith(q) ? 0 : n.includes(q) ? 1 : `${m.name[1]} ${m.id}`.toLowerCase().includes(q) ? 2 : m.desc[L].toLowerCase().includes(q) ? 3 : 9; };
    const hits = DATA.modules.map((m) => [score(m), m]).filter(([s]) => s < 9).sort((a, b) => a[0] - b[0]).slice(0, 8);
    list.innerHTML = hits.length ? hits.map(([, m]) => `<button type="button" data-hit="${m.id}"><b>${esc(m.name[L])}</b><span>${esc(DATA.catNames[(bundleOf.get(m.id) ?? m).cat][L])}</span></button>`).join('') : `<p>${esc(t('mods.none'))}</p>`;
  }

  /* Treffer: zur Zeile springen, Einstellungen aufklappen, kurz aufleuchten */
  function jump(root, id) {
    query = '';
    page = byId.get(id).cat === 'design' ? 'design' : '';
    opened.add(id);
    if (bundleOf.has(id)) unfolded.add(bundleOf.get(id).id);
    render(root);
    const el = $(`.gm-row[data-mod="${id}"]`, root), list = el.closest('.gm-col ul, .gm-page > div'), cols = $('.gm-cols', root);
    list.scrollTop += el.getBoundingClientRect().top - list.getBoundingClientRect().top - 40;
    if (cols) cols.scrollLeft += el.getBoundingClientRect().left - cols.getBoundingClientRect().left - 8;
    el.classList.add('is-found');
    $('.gm-name', el).focus({ preventScroll: true });
  }

  function redraw(id) {
    document.querySelectorAll(`.gm-row[data-mod="${id}"]`).forEach((el) => {
      const focus = el.contains(document.activeElement) ? document.activeElement.className : '';
      el.insertAdjacentHTML('afterend', row(byId.get(id)));
      const next = el.nextElementSibling;
      el.remove();
      if (focus) next.getElementsByClassName(focus)[0]?.focus({ preventScroll: true });
    });
    const set = bundleOf.get(id); // Zahl der eingeschalteten im Sammel-Eintrag
    if (set) document.querySelectorAll(`[data-set="${set.id}"]`).forEach((el) => { el.parentElement.outerHTML = setRow(set); });
    document.querySelectorAll(`.am-toggle[data-toggle="${id}"]`).forEach((el) => el.setAttribute('aria-checked', on.has(id)));
  }
  const changed = () => dispatchEvent(new Event('wv-module')); // die HUD-Elemente im Hintergrund ziehen mit
  const expand = (id) => { opened.has(id) ? opened.delete(id) : opened.add(id); redraw(id); };

  const LETTERS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const newKey = () => [...crypto.getRandomValues(new Uint8Array(16))].map((n, i) => (i && i % 4 === 0 ? '-' : '') + LETTERS[n % 32]).join('');
  const plain = (key) => key.toUpperCase().replace(/[\s-]/g, '');

  function configAction(root, id) {
    const c = configs[picked], text = (key) => DATA.labels.config[key][lang()];
    note = '';
    if (id === 'load') {
      on.clear();
      c.mods.forEach((m) => on.add(m));
      changed();
      note = `${c.name}: ${text('count').replace('%s', c.mods.length)} ✓`;
    } else if (id === 'lock') {
      c.key = newKey();
      c.lock = 'shut';
      note = t('am.locked');
    } else if (id === 'unlock') {
      c.lock = 'open';
      note = text('unlocked');
    } else if (id === 'copykey') navigator.clipboard?.writeText(c.key).then(() => { note = text('keycopied'); render(root); }, () => {});
    render(root);
  }

  function wire(root) {
    root.addEventListener('contextmenu', (e) => {
      const el = e.target.closest('.gm-row');
      if (!el || e.target.closest('.gm-opts')) return;
      e.preventDefault();
      expand(el.dataset.mod);
    });
    root.addEventListener('click', (e) => {
      const to = e.target.closest('[data-page]');
      if (to) { page = to.dataset.page === page ? '' : to.dataset.page; note = ''; render(root); $(`.gm-rail [data-page="${to.dataset.page}"], .gm-rail button`, root).focus({ preventScroll: true }); return; }
      const col = e.target.closest('[data-col]');
      if (col) { const cols = $('.gm-cols', root); cols.scrollLeft = cols.children[col.dataset.col].offsetLeft - cols.children[0].offsetLeft; return; }
      const hit = e.target.closest('[data-hit]');
      if (hit) { jump(root, hit.dataset.hit); return; }
      const set = e.target.closest('[data-set]');
      if (set) {
        const id = set.dataset.set;
        unfolded.has(id) ? unfolded.delete(id) : unfolded.add(id);
        render(root);
        $(`[data-set="${id}"]`, root).focus({ preventScroll: true });
        return;
      }
      const more = e.target.closest('[data-more]');
      if (more) { expand(more.dataset.more); return; }
      const reset = e.target.closest('[data-reset]');
      if (reset) {
        const m = byId.get(reset.dataset.reset);
        m.opts?.forEach((o) => state.delete(`${m.id}.${o[1]}`));
        keys.delete(m.id);
        redraw(m.id);
        return;
      }
      const drop = e.target.closest('[data-drop]');
      if (drop) { lists[page].splice(Number(drop.dataset.drop), 1); render(root); $('[data-add] input', root).focus({ preventScroll: true }); return; }
      const pick = e.target.closest('[data-pick]');
      if (pick) { picked = Number(pick.dataset.pick); note = ''; render(root); $(`[data-pick="${picked}"]`, root).focus({ preventScroll: true }); return; }
      const act = e.target.closest('[data-cfg]');
      if (act) { configAction(root, act.dataset.cfg); return; }
      const theme = e.target.closest('[data-theme-id]');
      if (theme) {
        const id = theme.dataset.themeId, [accent, glass] = DATA.themes[id];
        state.set('design.theme', id).set('design.accent', accent).set('design.glasscolor', glass);
        paint();
        render(root);
        $(`[data-theme-id="${id}"]`, root).focus({ preventScroll: true });
        return;
      }
      const bind = e.target.closest('[data-bind]');
      if (bind) {
        const old = binding;
        binding = old === bind.dataset.bind ? null : bind.dataset.bind;
        for (const id of [old, bind.dataset.bind]) if (id) chip(id);
        return;
      }
      const sw = e.target.closest('[data-toggle]');
      if (sw) {
        const id = sw.dataset.toggle;
        on.has(id) ? on.delete(id) : on.add(id);
        redraw(id);
        changed();
        return;
      }
      const color = e.target.closest('[data-color]');
      if (color) {
        state.set(color.dataset.key, color.dataset.color);
        color.parentElement.querySelectorAll('button').forEach((b) => b.setAttribute('aria-pressed', b === color));
        color.closest('.am-color').querySelector('b').textContent = color.dataset.color.toUpperCase();
        paint();
      }
    });
    root.addEventListener('submit', (e) => {
      e.preventDefault();
      if (e.target.matches('[data-add]')) {
        const { name, at } = e.target.elements;
        lists[page].unshift([name.value.trim(), at ? at.value.trim().split(/[ /]+/).join(' / ') : 'offline']);
        render(root);
        $('[data-add] input', root).focus({ preventScroll: true });
        return;
      }
      if (!e.target.matches('[data-unlock]')) return;
      const c = configs[picked], fits = plain(e.target.elements.key.value) === plain(c.key);
      if (fits) c.lock = 'known';
      note = DATA.labels.config[fits ? 'opened' : 'wrongkey'][lang()];
      render(root);
      $('[data-unlock] input, [data-cfg]', root).focus({ preventScroll: true });
    });
    root.addEventListener('input', (e) => {
      const el = e.target;
      if (el.matches('.gm-search input')) { query = el.value; find(root); return; }
      if (!el.dataset.key) return;
      state.set(el.dataset.key, el.type === 'checkbox' ? el.checked : el.type === 'range' ? Number(el.value) : el.value);
      if (el.type === 'range') el.previousElementSibling.textContent = fmt(Number(el.value));
    });
    root.addEventListener('keydown', (e) => {
      if (!e.target.matches('.gm-search input')) return;
      const first = $('[data-hit]', root);
      if (e.key === 'Enter' && query.trim() && first) { e.preventDefault(); jump(root, first.dataset.hit); } // sonst schaltet dasselbe Enter das Modul gleich um
      else if (e.key === 'Escape') { query = e.target.value = ''; find(root); }
    });
  }

  /* Taste eines Moduls neu zeichnen, ohne die Karten neu zu bauen */
  function chip(id) {
    document.querySelectorAll(`[data-bind="${id}"]`).forEach((old) => {
      const focus = document.activeElement === old;
      old.insertAdjacentHTML('afterend', keyChip(byId.get(id)));
      const next = old.nextElementSibling;
      old.remove();
      next.toggleAttribute('data-wait', binding === id);
      if (focus) next.focus({ preventScroll: true });
    });
  }

  // Wartende Taste: nächster Druck belegt sie, Esc oder Entf leert sie (wie im Spiel)
  addEventListener('keydown', (e) => {
    if (!binding || ['Shift', 'Control', 'Alt', 'Meta', 'Tab'].includes(e.key)) return;
    e.preventDefault();
    e.stopPropagation();
    const id = binding;
    binding = null;
    if (['Escape', 'Backspace', 'Delete'].includes(e.key)) keys.delete(id);
    else keys.set(id, e.key === ' ' ? 'Space' : e.key.length === 1 ? e.key.toUpperCase() : e.key.replace('Arrow', ''));
    chip(id);
  }, true);
  addEventListener('pointerdown', (e) => {
    if (!binding || e.target.closest('[data-bind]')) return;
    const id = binding;
    binding = null;
    chip(id);
  }, true);

  /* Zeichnen (auch nach Sprachwechsel, app.js); Ereignisse nur beim ersten Mal anhängen */
  function build() {
    if ($('#bandMods')) $('#bandMods').textContent = DATA.modules.length;
    document.querySelectorAll('[data-amenu]').forEach((root) => {
      render(root);
      if (!root.dataset.wired) { wire(root); root.dataset.wired = '1'; }
    });
    // Blätter unter dem Menü: dieselben Schalter und Regler
    document.querySelectorAll('[data-board="gui"]').forEach((root) => { if (!root.dataset.wired) { wire(root); root.dataset.wired = '1'; } });
  }
  window.WMenu = { build, sheet, config, isOn: (id) => on.has(id) };
})();
