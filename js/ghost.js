/* Hero: blasse Zeilen aus echten Modulen (Namen aus dem Mod, Tasten, Tränke, Wegpunkte) rund um den Titel.
   Die Maus ist eine Taschenlampe: nahe Zeilen leuchten auf, dazu ein weicher Lichtfleck über der ganzen Seite. */
(() => {
  'use strict';
  const DATA = window.WV_MODULES;
  const LANG_INDEX = { de: 0, en: 1, uk: 2, ru: 3 };
  const lang = () => LANG_INDEX[window.I18N?.lang ?? document.documentElement.lang] ?? 1;
  const esc = (s) => String(s).replace(/[&<>"]/g, (c) => `&#${c.charCodeAt(0)};`);
  const name = (id) => DATA?.modules.find((m) => m.id === id)?.name?.[lang()] ?? id;

  // Gruppen: Position (in % des Hero), Zeilen [links, rechts]; rechts leer = Schalter-Punkt
  const groups = () => {
    const byCat = (cat, n) => (DATA?.modules ?? []).filter((m) => m.cat === cat).slice(0, n).map((m) => [m.name[lang()], '']);
    return [
      { x: 3, y: 16, rows: [[name('zoom'), 'C'], [name('freelook'), 'V'], [name('hotkeys'), 'H']] },
      { x: 5, y: 40, rows: byCat('effects', 4) },
      { x: 2, y: 64, rows: [['Strength II', '0:45'], ['Speed I', '1:20'], ['Fire Resistance', '3:00']] },
      { x: 14, y: 84, rows: [['X -144', 'Y 80 · Z 812']] },
      { x: 79, y: 14, rows: [['Spawn', '410 m'], ['Base', '124 m'], ['Portal', '38 m']] },
      { x: 83, y: 37, rows: byCat('world', 4) },
      { x: 78, y: 60, rows: byCat('hand', 3) },
      { x: 86, y: 82, rows: [['144 FPS', '23 ms']] },
      { x: 22, y: 8, rows: byCat('hud', 2) },
      { x: 66, y: 6, rows: byCat('extra', 2) },
    ];
  };

  function lines() {
    return groups().map((g) => `<div class="gh-g" style="left:${g.x}%;top:${g.y}%">${g.rows.map(([a, b]) =>
      `<div class="gh-r"><span>${esc(a)}</span>${b ? `<b>${esc(b)}</b>` : '<i></i>'}</div>`).join('')}</div>`).join('');
  }

  function build() {
    const box = document.getElementById('heroFloat');
    if (!box) return;
    const html = lines();
    box.innerHTML = `<div class="gh gh-dim">${html}</div><div class="gh gh-lit">${html}</div>`;
  }

  function torch() {
    const hero = document.getElementById('start'), light = document.createElement('div');
    light.className = 'x-torch';
    light.setAttribute('aria-hidden', 'true');
    document.body.prepend(light);
    let raf = 0, x = 0, y = 0;
    addEventListener('pointermove', (e) => {
      if (e.pointerType !== 'mouse') return;
      x = e.clientX; y = e.clientY;
      cancelAnimationFrame(raf);
      raf = requestAnimationFrame(() => {
        light.style.setProperty('--mx', `${x}px`);
        light.style.setProperty('--my', `${y}px`);
        light.classList.add('on');
        if (hero) {
          const r = hero.getBoundingClientRect();
          hero.style.setProperty('--mx', `${x - r.left}px`);
          hero.style.setProperty('--my', `${y - r.top}px`);
        }
      });
    }, { passive: true });
    document.addEventListener('pointerleave', () => light.classList.remove('on'));
  }

  build();
  torch();
  // Sprache gewechselt: Modulnamen neu
  new MutationObserver(build).observe(document.documentElement, { attributes: true, attributeFilter: ['lang'] });
})();
