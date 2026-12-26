/* Menü wie im Spiel (Design „Karten“): links Kategorien, rechts alle Module als Karten mit ihren echten Einstellungen; Klick auf eine Karte
   öffnet die Seite des Moduls. Dazu Configs mit Schloss und Design. Daten aus dem Mod (js/modules-data.js). Alles bedienbar, nichts wird gespeichert. Auch einzelne Karten: data-amcard="<modul>". */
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
  const on = new Set(['island', 'targethud', 'armorhud', 'keystrokes', 'hitmarker', 'fireaura', 'sky', 'particles', 'trails', 'wings',
    'swing', 'zoom', 'freelook', 'waypoints', 'blockoverlay', 'cubefield', 'bowcharge', 'totemskin', 'motionblur', 'invstyle']);
  const state = new Map(); // "modul.option" → Wert
  const SWATCHES = ['#ffffff', '#ff4d5e', '#ff9a3d', '#ffd23f', '#4dff88', '#4fe3ff', '#8f7bff', '#ff74d4'];
  let cat = 'all', query = '';
  let page = '', open = null, back = 0; // page: '' = Karten, 'configs', 'design'; open: Modul-Seite; back: Scrollstand der Karten
  const keys = new Map(); // Modul → Taste
  let binding = null; // Modul, das gerade auf eine Taste wartet
  // Echte Spielbilder, auf denen das Modul zu sehen ist
  const SHOT = {
    hitboxes: 'story-1-aim', targetfx: 'story-1-aim', playerglow: 'story-1-aim', targethud: 'story-1-aim', fireaura: 'story-1-aim',
    particles: 'story-2-hit', critfx: 'story-2-hit', damagenumbers: 'story-2-hit', hitmarker: 'story-2-hit',
    killfx: 'story-3-kill', hitwave: 'story-3-kill', wings: 'story-4-after', aura: 'story-4-after', hat: 'story-4-after', backpack: 'story-4-after',
    invstyle: 'film-inventory', blockoutline: 'film-outline', worldparticles: 'film-cubes', sky: 'hero', nosky: 'hero',
    hotbar: 'compare-wv', statusbars: 'compare-wv', armorhud: 'compare-wv', keystrokes: 'compare-wv', island: 'compare-wv', debuginfo: 'compare-wv',
    scoreboard: 'compare-wv', potions: 'compare-wv', paperdoll: 'compare-wv', swords: 'compare-wv', outline: 'compare-wv', viewmodel: 'compare-wv',
  };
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
  const ROOM = 6; // so viele Einstellungen passen auf eine Karte, alle stehen auf der Seite des Moduls

  function card(m, single) {
    const L = lang(), more = (m.opts?.length ?? 0) - ROOM, name = `${icon(m)}<b>${esc(m.name[L])}</b>`;
    return `<article class="am-card${on.has(m.id) ? ' is-on' : ''}" data-mod="${m.id}">
      <header>${single ? name : `<button type="button" class="am-open" data-open="${m.id}">${name}</button>`}${keyChip(m)}${toggle(m)}</header>
      ${m.opts?.length ? `<div class="am-opts">${m.opts.slice(0, ROOM).map((o) => option(m, o)).join('')}</div>` : `<p class="am-desc">${esc(m.desc[L])}</p>`}
      ${more > 0 && !single ? `<button type="button" class="am-moreopts" data-open="${m.id}">${esc(t('am.more', { n: more }))}</button>` : ''}
    </article>`;
  }

  /* Seite eines Moduls: Beschreibung, Bild aus dem Spiel, alle Einstellungen */
  function detail(m) {
    const L = lang(), shot = SHOT[m.id];
    return `<article class="am-detail am-card${on.has(m.id) ? ' is-on' : ''}" data-mod="${m.id}">
      <header>${icon(m)}<div><small>${esc(DATA.catNames[m.cat][L])}</small><h3 tabindex="-1">${esc(m.name[L])}</h3></div>${keyChip(m)}${toggle(m)}</header>
      <p class="am-text">${esc(m.desc[L])}</p>
      ${shot ? `<figure><img src="assets/shots/${shot}-960.jpg" width="960" height="540" loading="lazy" alt="${esc(m.name[L])}"><figcaption>${esc(t('mods.real'))}</figcaption></figure>` : ''}
      ${m.opts?.length ? `<div class="am-opts">${m.opts.map((o) => option(m, o)).join('')}</div>` : ''}
    </article>`;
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
      <div class="am-pair">${DATA.modules.filter((m) => m.cat === 'design').map((m) => card(m)).join('')}</div></div>`;
  }

  /* Akzent und Glas gelten sofort für das ganze Menü, wie im Spiel */
  function paint() {
    const accent = state.get('design.accent'), glass = state.get('design.glasscolor');
    document.querySelectorAll('[data-amenu]').forEach((root) => {
      if (accent) root.style.setProperty('--am', accent);
      if (glass) root.style.setProperty('--am-glass', glass);
    });
  }

  const CAT_ICON = { all: 'M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z', hud: 'M3 5h18v14H3zM7 9h6M7 13h10', effects: 'M12 3l2 6 6 2-6 2-2 6-2-6-6-2 6-2z',
    world: 'M12 3a9 9 0 100 18 9 9 0 000-18zM3 12h18M12 3c3 3 3 15 0 18', hand: 'M8 12V5a1.5 1.5 0 013 0v6M11 11V4a1.5 1.5 0 013 0v7M14 11V6a1.5 1.5 0 013 0v8a6 6 0 01-12 0v-3a1.5 1.5 0 013 0',
    cosmetics: 'M12 20s-7-4.5-7-10a4 4 0 017-2.5A4 4 0 0119 10c0 5.5-7 10-7 10z', extra: 'M12 8a4 4 0 100 8 4 4 0 000-8zM12 2v3M12 19v3M2 12h3M19 12h3' };
  const PAGE_ICON = { configs: 'M4 6h16M4 12h16M4 18h10', design: 'M12 3a9 9 0 100 18c2 0 2-1.500 1.300-2.500-.8-1.200 0-2.500 1.700-2.500h2a4 4 0 004-4c0-5-4-9-9-9zM7.500 11v.01M11 7.500v.01M15.500 8.500v.01' };
  const svg = (d) => `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="${d}"/></svg>`;

  const matches = () => {
    const L = lang(), q = query.trim().toLowerCase();
    return DATA.modules.filter((m) => (q ? `${m.name[L]} ${m.name[1]} ${m.id} ${m.desc[L]}`.toLowerCase().includes(q) : cat === 'all' || m.cat === cat));
  };

  function render(root) {
    const L = lang(), q = query.trim().toLowerCase();
    const m = byId.get(open), list = matches();
    const count = (c) => DATA.modules.filter((m) => (c === 'all' || m.cat === c) && on.has(m.id)).length;
    const side = ['all', ...DATA.cats].map((c) => `<button type="button" data-cat="${c}" aria-pressed="${c === cat && !q && !page}">${svg(CAT_ICON[c] ?? CAT_ICON.extra)}<span>${
      esc(c === 'all' ? t('am.all') : DATA.catNames[c][L])}</span>${count(c) ? `<em>${count(c)}</em>` : ''}</button>`).join('');
    root.innerHTML = `<div class="am-win">
      <aside class="am-side"><p class="am-brand"><img src="assets/wordmark-script.svg" alt="Aetheris" width="120" height="44"></p>
        <small>${esc(t('am.cats'))}</small><nav>${side}</nav>
        <small>${esc(t('am.other'))}</small><nav class="am-more"><button type="button" data-page="configs" aria-pressed="${page === 'configs'}">${svg(PAGE_ICON.configs)}<span>Configs</span></button><button type="button" data-page="design" aria-pressed="${page === 'design'}">${svg(PAGE_ICON.design)}<span>Design</span></button></nav>
      </aside>
      <div class="am-main">
        <div class="am-top">${m ? `<button type="button" class="am-act" data-back>${svg('M15 5l-7 7 7 7')}${esc(t('am.back'))}</button><span class="am-step"><button type="button" class="am-act" data-step="-1" aria-label="${esc(t('am.prev'))}">${svg('M15 5l-7 7 7 7')}</button><button type="button" class="am-act" data-step="1" aria-label="${esc(t('am.next'))}">${svg('M9 5l7 7-7 7')}</button></span>`
          : `<b>${svg(PAGE_ICON[page] ?? CAT_ICON[cat] ?? CAT_ICON.all)}${esc(q ? t('am.results') : page ? page[0].toUpperCase() + page.slice(1) : cat === 'all' ? t('am.all') : DATA.catNames[cat][L])}${page && !q ? '' : `<em>${list.length}</em>`}</b>`}
          <label class="am-search">${svg('M11 4a7 7 0 100 14 7 7 0 000-14zM16 16l5 5')}<input type="search" value="${esc(query)}" placeholder="${esc(t('mods.search'))}" aria-label="${esc(t('mods.search'))}"></label></div>
        <div class="${m || page ? 'am-page' : 'am-grid'}" tabindex="-1">${m ? detail(m) : page === 'configs' ? configPage() : page === 'design' ? designPage()
          : list.length ? `<div class="am-cols">${list.map((x) => card(x)).join('')}</div>` : `<p class="am-empty">${esc(t('mods.none'))}</p>`}</div>
      </div></div>`;
  }

  /* Modul-Seite öffnen; id null = zurück zu den Karten an dieselbe Stelle */
  function go(root, id) {
    const from = open;
    if (!open) back = $('.am-grid', root)?.scrollTop ?? 0;
    open = id;
    render(root);
    if (id) $('.am-detail h3', root).focus({ preventScroll: true });
    else {
      $('.am-grid', root).scrollTop = back;
      $(`[data-open="${from}"]`, root)?.focus({ preventScroll: true });
    }
  }

  const LETTERS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const newKey = () => [...crypto.getRandomValues(new Uint8Array(16))].map((n, i) => (i && i % 4 === 0 ? '-' : '') + LETTERS[n % 32]).join('');
  const plain = (key) => key.toUpperCase().replace(/[\s-]/g, '');

  function configAction(root, id) {
    const c = configs[picked], text = (key) => DATA.labels.config[key][lang()];
    note = '';
    if (id === 'load') {
      on.clear();
      c.mods.forEach((m) => on.add(m));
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

  function wire(root, single) {
    root.addEventListener('click', (e) => {
      const c = e.target.closest('[data-cat]');
      if (c && !single) { cat = c.dataset.cat; query = page = ''; open = null; render(root); $('.am-grid', root).scrollTop = 0; $(`[data-cat="${cat}"]`, root).focus({ preventScroll: true }); return; }
      const to = e.target.closest('[data-page]');
      if (to) { page = to.dataset.page; query = note = ''; open = null; render(root); $(`[data-page="${page}"]`, root).focus({ preventScroll: true }); return; }
      const opener = e.target.closest('[data-open]');
      if (opener) { go(root, opener.dataset.open); return; }
      if (e.target.closest('[data-back]')) { go(root, null); return; }
      const step = e.target.closest('[data-step]');
      if (step) {
        const list = matches(), at = list.findIndex((m) => m.id === open);
        go(root, list[(at + Number(step.dataset.step) + list.length) % list.length].id);
        $(`[data-step="${step.dataset.step}"]`, root).focus({ preventScroll: true });
        return;
      }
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
        const id = sw.dataset.toggle, active = !on.has(id);
        active ? on.add(id) : on.delete(id);
        sw.setAttribute('aria-checked', active);
        sw.closest('.am-card').classList.toggle('is-on', active);
        if (!single) $$counts(root);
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
      if (!e.target.matches('[data-unlock]')) return;
      e.preventDefault();
      const c = configs[picked], fits = plain(e.target.elements.key.value) === plain(c.key);
      if (fits) c.lock = 'known';
      note = DATA.labels.config[fits ? 'opened' : 'wrongkey'][lang()];
      render(root);
      $('[data-unlock] input, [data-cfg]', root).focus({ preventScroll: true });
    });
    root.addEventListener('input', (e) => {
      const el = e.target;
      if (el.matches('.am-search input')) {
        query = el.value;
        open = null;
        page = '';
        const at = el.selectionStart;
        render(root);
        const input = $('.am-search input', root);
        input.focus();
        input.setSelectionRange(at, at);
        return;
      }
      if (!el.dataset.key) return;
      state.set(el.dataset.key, el.type === 'checkbox' ? el.checked : el.type === 'range' ? Number(el.value) : el.value);
      if (el.type === 'range') el.previousElementSibling.textContent = fmt(Number(el.value));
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

  // Zähler in der Seitenleiste nach dem Umschalten, ohne die Karten neu zu bauen (Fokus und Scroll bleiben)
  function $$counts(root) {
    root.querySelectorAll('.am-side [data-cat]').forEach((b) => {
      const c = b.dataset.cat, n = DATA.modules.filter((m) => (c === 'all' || m.cat === c) && on.has(m.id)).length;
      let em = b.querySelector('em');
      if (!n) { em?.remove(); return; }
      if (!em) { em = document.createElement('em'); b.append(em); }
      em.textContent = n;
    });
  }

  /* Zeichnen (auch nach Sprachwechsel, app.js); Ereignisse nur beim ersten Mal anhängen */
  function build() {
    if ($('#bandMods')) $('#bandMods').textContent = DATA.modules.length;
    document.querySelectorAll('[data-amenu]').forEach((root) => {
      render(root);
      if (!root.dataset.wired) { wire(root, false); root.dataset.wired = '1'; }
    });
    document.querySelectorAll('[data-amcard]').forEach((root) => {
      const m = byId.get(root.dataset.amcard);
      if (!m) return;
      root.innerHTML = card(m, true);
      if (!root.dataset.wired) { wire(root, true); root.dataset.wired = '1'; }
    });
  }
  window.WMenu = { build };
})();
