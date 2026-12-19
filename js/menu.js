/* Menü wie im Spiel (Design „Karten“): links Kategorien, rechts Module als Karten mit ihren echten Einstellungen.
   Daten aus dem Mod (js/modules-data.js). Alles bedienbar, nichts wird gespeichert. Auch einzelne Karten: data-amcard="<modul>". */
(function () {
  'use strict';

  const DATA = window.WV_MODULES;
  if (!DATA) return;
  const $ = (s, root = document) => root.querySelector(s);
  const LANG_INDEX = { de: 0, en: 1, uk: 2, ru: 3 };
  const lang = () => LANG_INDEX[window.I18N?.lang ?? document.documentElement.lang] ?? 1;
  const t = (key) => window.I18N?.t(key) ?? key;
  const esc = (v) => String(v).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]);
  const word = (kind, name) => DATA.labels?.[kind]?.[name]?.[lang()] ?? name;
  const byId = new Map(DATA.modules.map((m) => [m.id, m]));
  // Eingeschaltet wie in einer typischen Config, damit das Menü nicht leer wirkt
  const on = new Set(['island', 'targethud', 'armorhud', 'keystrokes', 'killcards', 'hitmarker', 'fireaura', 'sky', 'particles', 'trails', 'wings',
    'swing', 'zoom', 'freelook', 'waypoints', 'blockoverlay', 'cubefield', 'bowcharge', 'totemskin', 'realhands', 'motionblur']);
  const state = new Map(); // "modul.option" → Wert
  const SWATCHES = ['#ffffff', '#ff4d5e', '#ff9a3d', '#ffd23f', '#4dff88', '#4fe3ff', '#8f7bff', '#ff74d4'];
  let cat = 'all', query = '';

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

  function card(m) {
    const L = lang(), active = on.has(m.id);
    return `<article class="am-card${active ? ' is-on' : ''}" data-mod="${m.id}">
      <header>${icon(m)}<b>${esc(m.name[L])}</b><span class="am-key">${esc(t('am.none'))}</span>
        <button type="button" class="am-toggle" role="switch" aria-checked="${active}" data-toggle="${m.id}" aria-label="${esc(m.name[L])}"></button></header>
      ${m.opts?.length ? `<div class="am-opts">${m.opts.slice(0, 6).map((o) => option(m, o)).join('')}</div>` : `<p class="am-desc">${esc(m.desc[L])}</p>`}
    </article>`;
  }

  const CAT_ICON = { all: 'M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z', hud: 'M3 5h18v14H3zM7 9h6M7 13h10', effects: 'M12 3l2 6 6 2-6 2-2 6-2-6-6-2 6-2z',
    world: 'M12 3a9 9 0 100 18 9 9 0 000-18zM3 12h18M12 3c3 3 3 15 0 18', hand: 'M8 12V5a1.5 1.5 0 013 0v6M11 11V4a1.5 1.5 0 013 0v7M14 11V6a1.5 1.5 0 013 0v8a6 6 0 01-12 0v-3a1.5 1.5 0 013 0',
    cosmetics: 'M12 20s-7-4.5-7-10a4 4 0 017-2.5A4 4 0 0119 10c0 5.5-7 10-7 10z', extra: 'M12 8a4 4 0 100 8 4 4 0 000-8zM12 2v3M12 19v3M2 12h3M19 12h3' };
  const svg = (d) => `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="${d}"/></svg>`;

  function render(root) {
    const L = lang(), q = query.trim().toLowerCase();
    const list = DATA.modules.filter((m) => (q ? (m.name[L] + ' ' + m.id).toLowerCase().includes(q) : cat === 'all' || m.cat === cat));
    const count = (c) => DATA.modules.filter((m) => (c === 'all' || m.cat === c) && on.has(m.id)).length;
    const side = ['all', ...DATA.cats].map((c) => `<button type="button" data-cat="${c}" aria-pressed="${c === cat && !q}">${svg(CAT_ICON[c] ?? CAT_ICON.extra)}<span>${
      esc(c === 'all' ? t('am.all') : DATA.catNames[c][L])}</span>${count(c) ? `<em>${count(c)}</em>` : ''}</button>`).join('');
    root.innerHTML = `<div class="am-win">
      <aside class="am-side"><p class="am-brand"><img src="assets/wordmark-script.svg" alt="Aetheris" width="120" height="44"></p>
        <small>${esc(t('am.cats'))}</small><nav>${side}</nav>
        <small>${esc(t('am.other'))}</small><nav class="am-more"><span>${svg('M4 6h16M4 12h16M4 18h10')}Configs</span><span>${svg(CAT_ICON.cosmetics)}Design</span></nav>
      </aside>
      <div class="am-main">
        <div class="am-top"><b>${svg(CAT_ICON[cat] ?? CAT_ICON.all)}${esc(q ? t('am.results') : cat === 'all' ? t('am.all') : DATA.catNames[cat][L])}</b>
          <label class="am-search">${svg('M11 4a7 7 0 100 14 7 7 0 000-14zM16 16l5 5')}<input type="search" value="${esc(query)}" placeholder="${esc(t('mods.search'))}" aria-label="${esc(t('mods.search'))}"></label></div>
        <div class="am-grid">${list.slice(0, 36).map(card).join('') || `<p class="am-empty">${esc(t('mods.none'))}</p>`}</div>
      </div></div>`;
  }

  function wire(root, single) {
    root.addEventListener('click', (e) => {
      const c = e.target.closest('[data-cat]');
      if (c && !single) { cat = c.dataset.cat; query = ''; render(root); $('.am-grid', root).scrollTop = 0; return; }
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
      }
    });
    root.addEventListener('input', (e) => {
      const el = e.target;
      if (el.matches('.am-search input')) {
        query = el.value;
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

  /* Laufband: alle Modulnamen in der Sprache, zweimal hintereinander für eine nahtlose Schleife; Zahl der Module */
  function band() {
    const names = $('#bandNames');
    if (names) {
      const row = DATA.modules.map((m) => `<span>${esc(m.name[lang()])}</span>`).join('');
      names.innerHTML = row + row;
    }
    if ($('#bandMods')) $('#bandMods').textContent = DATA.modules.length;
  }

  /* Zeichnen (auch nach Sprachwechsel, app.js); Ereignisse nur beim ersten Mal anhängen */
  function build() {
    band();
    document.querySelectorAll('[data-amenu]').forEach((root) => {
      render(root);
      if (!root.dataset.wired) { wire(root, false); root.dataset.wired = '1'; }
    });
    document.querySelectorAll('[data-amcard]').forEach((root) => {
      const m = byId.get(root.dataset.amcard);
      if (!m) return;
      root.innerHTML = card(m);
      if (!root.dataset.wired) { wire(root, true); root.dataset.wired = '1'; }
    });
  }
  window.WMenu = { build };
})();
