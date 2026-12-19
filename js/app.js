/* Oberfläche: Sprache, Navigation, Slides, Module, Cosmetics, Tarife, Login und Kabinett. */
(function () {
  'use strict';
  const { PLANS, SHOP, FREE_SHOWN, shopItem, ITEM_PRICE, CATEGORIES, MODULES, COSMETICS, DEFAULT_LOOK, DEFAULT_MODULES, DAY, HOUR, planStatus, buyPlan, newAccount, sanitize } = window.WV;
  const I18N = window.I18N;
  const { t, money, date, duration } = I18N;
  const { previews, world, rows, COLORS } = window.WVisuals;

  /* Installer des Launchers; neu bauen mit „npm run dist“ im Ordner launcher/ */
  // Adresse des Installationsprogramms: <meta name="wv-download"> (setzt tools/release.js publish), sonst downloads/
  const DOWNLOAD_URL = document.querySelector('meta[name="wv-download"]')?.content || 'downloads/AetherisClient-Setup.exe';
  // Fassung ohne Server (launcher/tools/pages.js): Zahl der Setup-Teile, Prüfsumme, Mod-Datei; Konten und Shop sind dort aus
  const STATIC = document.querySelector('meta[name="wv-static"]')?.content.split(' ');
  const BACK_VIEW = 2.75, FRONT_VIEW = 0.5; // Drehwinkel der Figur
  const STORE = 'wv-state';

  const $ = (sel, el = document) => el.querySelector(sel);
  const $$ = (sel, el = document) => [...el.querySelectorAll(sel)];
  const esc = (v) => String(v).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
  const isNarrow = () => matchMedia('(max-width: 1040px)').matches;
  const remember = (key, value) => { try { localStorage.setItem(key, value); } catch (e) { /* gilt dann nur bis zum Neuladen */ } };
  const recall = (key) => { try { return localStorage.getItem(key); } catch (e) { return null; } };
  const planName = (id) => t(`plan.${id}.name`);
  const moduleName = (id) => t(`m.${id}.name`);
  const itemPrice = () => `${money(ITEM_PRICE.cents)} / ${ITEM_PRICE.rub} ₽`;
  const itemTitle = (id) => `${t(`type.${(shopItem(id) || FREE_SHOWN.find((s) => s.id === id)).slot}`)} – ${t(`item.${id}`)}`;
  const owns = (id) => Boolean(account()?.owned.includes(id));

  /* ---------- Server (optional) ---------- */

  const { createApi, accountFrom } = window.WVApi;
  const api = createApi({ base: $('meta[name="wv-api"]')?.content || '', storage: window.localStorage });
  let server = null; // Antwort von /api/health, sobald ein Server da ist
  let serverLook = {}; // Look, wie ihn der Server kennt (auch Stücke, die nur die Mod hat)
  const ERRORS = { exists: 'auth.errExists', login: 'auth.errLogin', name: 'auth.errName', email: 'auth.errEmail', password: 'auth.errPassword', terms_required: 'auth.errTerms',
    rate_limited: 'server.rate', offline: 'server.offline', unauthorized: 'server.expired', payments_disabled: 'shop.closed', plan_required: 'cloud.locked', already_owned: 'server.owned', invalid_code: 'promo.invalid' };
  const errorText = (error) => t(ERRORS[error.code] || 'server.error');

  /* Konto vom Server übernehmen (nur im Speicher, die Demo-Daten im Browser bleiben unberührt) */
  function applyMe(me) {
    const clean = sanitize({ session: me.email, accounts: { [me.email]: accountFrom(me, state.accounts[me.email] ?? { modules: storedModules() }) } });
    clean.accounts[me.email].players = me.players;
    serverLook = me.look;
    state = clean;
  }
  const storedModules = () => { try { return JSON.parse(recall('wv-modules')) ?? undefined; } catch (e) { return undefined; } };

  /* Anfrage ausführen; Fehler als Meldung, bei abgelaufener Anmeldung abmelden */
  async function remote(work, done) {
    try {
      const me = await work();
      if (me?.email) applyMe(me);
      done?.(me);
    } catch (error) {
      if (error.code === 'unauthorized') state = sanitize(null);
      toast(errorText(error));
    }
    refresh();
  }

  /* ---------- Speicher ---------- */

  function load() {
    try { return sanitize(JSON.parse(localStorage.getItem(STORE))); } catch (e) { return sanitize(null); }
  }
  let state = load();
  function save() {
    if (server) { // Konto liegt auf dem Server; lokal bleibt nur die Modulauswahl
      if (account()) remember('wv-modules', JSON.stringify(account().modules));
      return;
    }
    try { localStorage.setItem(STORE, JSON.stringify(state)); } catch (e) { toast(t('store.fail')); }
  }
  const account = () => (state.session ? state.accounts[state.session] : null);
  const hasPlan = () => planStatus(account()?.plan, Date.now()).active;

  /* ---------- Fenster, Meldungen, Tabs ---------- */

  let toastTimer;
  function toast(message) {
    const el = $('#toast');
    el.hidden = false;
    el.textContent = message;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => (el.hidden = true), 3500);
  }

  function openInfo(title, html) {
    $('#infoTitle').textContent = title;
    $('#infoBody').innerHTML = html;
    if (!$('#info').open) $('#info').showModal();
  }
  const closeDialogs = () => $$('dialog[open]').forEach((d) => d.close());

  function selectTab(list, id) {
    $$('[data-id]', list).forEach((button) => {
      const on = button.dataset.id === String(id);
      if (button.getAttribute('role') !== 'tab') return button.setAttribute('aria-pressed', on);
      button.setAttribute('aria-selected', on);
      button.tabIndex = on ? 0 : -1;
    });
  }
  /* Mit panelId entstehen echte Tabs, ohne sind es Umschalter (Filter). */
  const tabButtons = (action, entries, panelId) => entries.map(([id, label]) =>
    `<button type="button" ${panelId ? `role="tab" aria-controls="${panelId(id)}"` : ''} data-action="${action}" data-id="${id}">${label}</button>`).join('');

  /* ---------- Animierte Schrift ---------- */

  /* Zerlegt eine Überschrift in Wörter, die nacheinander erscheinen. Der Text bleibt normal lesbar. */
  function splitWords(el, text) {
    let n = 0;
    el.replaceChildren(...text.split(/(\s+)/).map((part) => {
      if (!part.trim()) return document.createTextNode(part);
      const word = document.createElement('span');
      word.className = 'w';
      word.style.setProperty('--w', n++);
      word.textContent = part;
      return word;
    }));
  }

  function replay(el, name) {
    el.classList.remove(name);
    void el.offsetWidth; // Animation neu starten
    el.classList.add(name);
  }

  const observer = 'IntersectionObserver' in window && new IntersectionObserver((entries) => {
    for (const { target, isIntersecting } of entries) {
      if (!isIntersecting) continue;
      target.classList.add(target.matches('[data-split]') ? 'play' : 'reveal');
      observer.unobserve(target);
    }
  }, { rootMargin: '0px 0px -8% 0px' });

  /* ---------- Kampf-Geschichte: das Bild zum Abschnitt in der Mitte des Fensters, Schiene füllt sich mit dem Scrollen ---------- */

  function story() {
    const root = $('#kampf');
    if (!root) return;
    const frames = $$('.story-frame', root), beats = $$('.story-beat', root), links = $$('.story-steps a', root);
    const show = (i) => {
      frames.forEach((f, n) => f.classList.toggle('is-on', n === i));
      links.forEach((a, n) => (n === i ? a.setAttribute('aria-current', 'step') : a.removeAttribute('aria-current')));
      beats.forEach((b, n) => b.classList.toggle('is-on', n === i));
    };
    show(0);
    if ('IntersectionObserver' in window) {
      const watch = new IntersectionObserver((entries) => {
        for (const e of entries) if (e.isIntersecting) show(Number(e.target.dataset.step));
      }, { rootMargin: '-50% 0px -50% 0px' });
      beats.forEach((b) => watch.observe(b));
    }
    const rail = $('#storyRail');
    const fill = () => {
      const r = root.getBoundingClientRect(), span = Math.max(1, r.height - innerHeight);
      rail.style.transform = `scaleY(${Math.min(1, Math.max(0, -r.top / span))})`;
    };
    addEventListener('scroll', fill, { passive: true });
    fill();
  }

  /* ---------- Intro und Titel: das Zeichen wird gezeichnet, danach schärft sich der Titel Buchstabe für Buchstabe;
     das letzte Stück wechselt alle paar Sekunden (raus in Unschärfe, rein aus Unschärfe) ---------- */

  const calm = () => matchMedia('(prefers-reduced-motion: reduce)').matches;
  function letters(el, text, delay = 0) {
    el.replaceChildren(...[...text].map((ch, i) => {
      const span = document.createElement('span');
      span.className = ch === ' ' ? 'x-sp' : 'x-ch';
      span.textContent = ch === ' ' ? '\u00a0' : ch;
      span.style.setProperty('--i', delay + i);
      return span;
    }));
  }
  let swapIndex = 0, swapTimer = 0;
  function heroTitle() {
    const title = $('#heroTitle'), first = $('#heroTitle .x-line'), swap = $('#heroSwap');
    if (!first || !swap) return;
    const start = t('x.t1');
    letters(first, start);
    letters(swap, t(`x.w${swapIndex + 1}`), start.length);
    title.setAttribute('aria-label', `${start} ${t(`x.w${swapIndex + 1}`)}`);
    clearInterval(swapTimer);
    if (calm()) return;
    swapTimer = setInterval(() => {
      swap.classList.add('out');
      setTimeout(() => {
        swapIndex = (swapIndex + 1) % 3;
        swap.classList.remove('out');
        letters(swap, t(`x.w${swapIndex + 1}`));
      }, 650);
    }, 4200);
  }
  function intro() {
    const box = $('#intro');
    let seen = false;
    try { seen = sessionStorage.getItem('aetheris-intro') === '1'; sessionStorage.setItem('aetheris-intro', '1'); } catch (e) { /* ohne Speicher: Intro zeigen */ }
    const ready = () => document.documentElement.classList.add('x-ready');
    if (!box || seen || calm() || location.hash) {
      if (box) box.hidden = true;
      ready();
      return;
    }
    const done = () => {
      box.classList.add('gone');
      ready();
      setTimeout(() => { box.hidden = true; }, 900);
    };
    box.addEventListener('click', done, { once: true });
    setTimeout(done, 2900); // Wortmarke fertig geschrieben
  }

  /* ---------- Schnee im Hero: leise fallende Flocken, nur solange der Hero zu sehen ist ---------- */

  function snow() {
    const canvas = $('#snow');
    if (!canvas || matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const ctx = canvas.getContext('2d'), flakes = [];
    let w = 0, h = 0, visible = true, last = 0, mx = -1e4, my = -1e4;
    // Sterne nahe der Maus leuchten auf (Taschenlampe, siehe ghost.js)
    addEventListener('pointermove', (e) => { if (e.pointerType === 'mouse') { mx = e.clientX; my = e.clientY; } }, { passive: true });
    const size = () => {
      const r = devicePixelRatio || 1;
      w = canvas.clientWidth; h = canvas.clientHeight;
      canvas.width = w * r; canvas.height = h * r;
      ctx.setTransform(r, 0, 0, r, 0, 0);
    };
    size();
    addEventListener('resize', size, { passive: true });
    // viele feine Sterne, wenige helle; z = Tiefe für leichte Parallaxe beim Scrollen
    const count = Math.min(420, Math.round(w * h / 3200));
    for (let i = 0; i < count; i++) {
      const big = Math.random() < 0.05;
      flakes.push({ x: Math.random(), y: Math.random(), r: big ? 1.1 + Math.random() * 0.7 : 0.3 + Math.random() * 0.7, z: 0.15 + Math.random() * 0.85, s: 0.004 + Math.random() * 0.01, d: Math.random() * 6 });
    }
    if ('IntersectionObserver' in window) new IntersectionObserver(([e]) => (visible = e.isIntersecting)).observe(canvas);
    const frame = (time) => {
      requestAnimationFrame(frame);
      if (!visible || document.hidden) return;
      const dt = Math.min(0.05, (time - last) / 1000 || 0);
      last = time;
      ctx.clearRect(0, 0, w, h);
      const sy = scrollY;
      for (const f of flakes) {
        f.y -= f.s * dt; // Sterne ziehen kaum merklich nach oben und funkeln
        if (f.y < 0) { f.y += 1; f.x = Math.random(); }
        const y = ((f.y * h - sy * 0.06 * f.z) % h + h) % h;
        const dx = f.x * w - mx, dy = y - my, lit = Math.max(0, 1 - (dx * dx + dy * dy) / 48400); // 220 px
        const a = Math.min(1, (0.25 + f.r * 0.35) * (0.6 + 0.4 * Math.sin(time / 900 + f.d * 3)) + lit * 0.75);
        ctx.fillStyle = lit > 0.2 ? '#8dffd0' : '#e8f4fb'; // Eisweiß, unter der Maus Nordlicht-Grün
        ctx.globalAlpha = a;
        ctx.beginPath();
        ctx.arc(f.x * w, y, f.r * (1 + lit * 0.5), 0, Math.PI * 2);
        ctx.fill();
        if (f.r > 1.1) { // helle Sterne mit weichem Schein
          ctx.globalAlpha = a * 0.12;
          ctx.beginPath();
          ctx.arc(f.x * w, y, f.r * 4, 0, Math.PI * 2);
          ctx.fill();
        }
      }
    };
    requestAnimationFrame(frame);
  }

  /* ---------- Filmstreifen: Knöpfe und Pfeiltasten springen ein Bild weiter, Zähler folgt dem Scrollen ---------- */

  const filmFrames = () => $$('#filmTrack .film-frame');
  function filmIndex() {
    const track = $('#filmTrack'), mid = track.scrollLeft + track.clientWidth / 2;
    let best = 0, gap = Infinity;
    filmFrames().forEach((f, i) => {
      const d = Math.abs(f.offsetLeft + f.offsetWidth / 2 - mid);
      if (d < gap) { gap = d; best = i; }
    });
    return best;
  }
  function filmStep(dir) {
    const list = filmFrames(), next = list[Math.max(0, Math.min(list.length - 1, filmIndex() + dir))];
    const track = $('#filmTrack');
    track.scrollTo({ left: next.offsetLeft - (track.clientWidth - next.offsetWidth) / 2, behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' });
  }
  function film() {
    const track = $('#filmTrack');
    if (!track) return;
    const total = String(filmFrames().length).padStart(2, '0');
    let raf = 0;
    track.addEventListener('scroll', () => {
      cancelAnimationFrame(raf);
      raf = requestAnimationFrame(() => ($('#filmCount').textContent = `${String(filmIndex() + 1).padStart(2, '0')} / ${total}`));
    }, { passive: true });
    track.addEventListener('keydown', (e) => {
      if (e.key === 'ArrowRight' || e.key === 'ArrowLeft') { e.preventDefault(); filmStep(e.key === 'ArrowRight' ? 1 : -1); }
    });
  }

  /* ---------- Slides ---------- */

  const spot = (pos, html) => `<div class="spot ${pos}">${html}</div>`;
  const SLIDES = [
    { id: 'hud', tags: ['Target HUD', 'Keybinds', 'FPS & Ping'], art: () => world(3, 0.25) + spot('tl', previews.watermark()) + spot('tr', previews.fps()) + spot('bl', previews.keys()) + spot('br', previews.targethud()) },
    { id: 'light', tags: ['Custom Fog', 'Sky', 'World Time'], art: () => world(8, 0.85) + spot('bl', rows([[t('pv.fog'), '85 %'], [t('pv.worldtime'), '18:00'], [t('pv.sky'), t('pv.dusk')]])) },
    { id: 'fx', tags: ['Hit Particles', 'Damage Numbers', 'Jump Circles'], art: () => world(5, 0.35) + spot('full', previews.particles()) + spot('tr', previews.damage()) + spot('bl', previews.jump()) },
    { id: 'anim', tags: ['ViewModel', 'Swing', 'Aspect Ratio'], art: () => world(11, 0.3) + previews.viewmodel() },
    { id: 'perf', tags: ['No Render', 'FPS', 'Frametime'], art: () => world(2, 0.1) + spot('full', previews.boost()) + spot('tr', previews.fps()) },
  ];

  let slide = 0;
  function showSlide(i) {
    slide = (i + SLIDES.length) % SLIDES.length;
    $$('.slide').forEach((el, n) => {
      el.classList.toggle('active', n === slide);
      el.setAttribute('aria-hidden', n !== slide);
    });
    selectTab($('#slideTabs'), slide);
    $('#counter').textContent = `${slide + 1} / ${SLIDES.length}`;
  }

  function buildSlides() {
    if (!$('#slides')) return; // Startseite ohne Slider
    $('#slideTabs').innerHTML = tabButtons('slide', SLIDES.map((s, i) => [i, t(`slide.${s.id}.tab`)]), (i) => `slide-${i}`);
    $('#slides').innerHTML = SLIDES.map((s, i) => `
      <article class="slide" id="slide-${i}" role="tabpanel" aria-label="${t(`slide.${s.id}.tab`)}">
        <div class="slide-copy"><h3>${t(`slide.${s.id}.title`)}</h3><p>${t(`slide.${s.id}.text`)}</p><ul class="tags">${s.tags.map((tag) => `<li>${tag}</li>`).join('')}</ul></div>
        <div class="scene on-dark" aria-hidden="true">${s.art()}</div>
      </article>`).join('');
    showSlide(slide);
  }

  /* ---------- Module & Detailfenster ---------- */

  let category = 'all', selected = null, pinned = null, hoverTimer;
  const rangeValues = {};
  let guestModules = [...DEFAULT_MODULES];
  const activeModules = () => account()?.modules ?? guestModules;

  function selectModule(id) {
    const m = MODULES.find((x) => x.id === id);
    $$('.module').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === id));
    $('#unpin').hidden = !pinned;
    $('#dActive').checked = activeModules().includes(id);
    if (selected === id) return; // gleiches Modul: nichts neu zeichnen, kein Flackern
    selected = id;
    $('#dCat').textContent = t(`cat.${m.cat}`);
    $('#dName').textContent = moduleName(id);
    $('#dText').textContent = t(`m.${id}.text`);
    $('#dTags').innerHTML = m.tags.map((tag) => `<li>${t(`tag.${tag}`)}</li>`).join('');
    $('#dControl').textContent = t(`m.${id}.control`);
    $('#dRange').value = rangeValues[id] ?? 60;
    $('#dStage').style.setProperty('--i', $('#dRange').value / 100);
    $('#dStage').style.setProperty('--c', COLORS[id]);
    $('#dStage').innerHTML = previews[id]();
  }

  function showCategory(cat) {
    category = cat;
    const list = MODULES.filter((m) => cat === 'all' || m.cat === cat);
    $('#moduleGrid').innerHTML = list.map((m) =>
      `<li><button type="button" class="module" data-action="module" data-id="${m.id}" aria-pressed="false"${activeModules().includes(m.id) ? ' data-on' : ''}><b>${moduleName(m.id)}</b><span>${t(`m.${m.id}.short`)}</span><i class="module-switch" aria-hidden="true"></i></button></li>`).join('');
    selectTab($('#filters'), cat);
    $$('.module').forEach((button) => {
      button.addEventListener('pointerenter', (e) => {
        if (e.pointerType !== 'mouse' || pinned || isNarrow()) return;
        clearTimeout(hoverTimer);
        // kurze Verzögerung: Wer nur auf dem Weg zum Detailfenster ist, wechselt nichts.
        hoverTimer = setTimeout(() => selectModule(button.dataset.id), 120);
      });
      button.addEventListener('pointerleave', () => clearTimeout(hoverTimer));
      button.addEventListener('focus', () => {
        if (!pinned && !isNarrow() && button.matches(':focus-visible')) selectModule(button.dataset.id);
      });
    });
    if (!list.some((m) => m.id === selected)) pinned = null;
    $('#detail')?.classList.remove('open');
    selectModule(list.some((m) => m.id === selected) ? selected : list[0].id);
  }

  function buildModules() {
    if (!$('#filters')) return; // neue Modul-Ansicht: js/modules.js
    $('#filters').innerHTML = tabButtons('filter', CATEGORIES.map((c) => [c, t(`cat.${c}`)]));
    const keep = selected;
    selected = null; // Texte neu zeichnen
    showCategory(category);
    if (keep) selectModule(keep);
  }

  /* ---------- Cosmetics ---------- */

  let trial = {}; // Anprobe: gezeigt, aber nicht gespeichert
  const equippedLook = () => account()?.look ?? DEFAULT_LOOK;
  const shownLook = () => ({ ...equippedLook(), ...trial });

  /* Shop-Stücke muss man besitzen, Basis-Cosmetics brauchen einen Tarif; sonst bleibt es eine Anprobe */
  function wear(slot, id) {
    const allowed = shopItem(id) ? owns(id) : Boolean(account()) && (id === 'none' || hasPlan());
    delete trial[slot];
    if (allowed) {
      account().look[slot] = id;
      save();
      if (server) {
        serverLook = { ...serverLook, [slot]: id };
        api.update({ look: serverLook }).then(applyMe).catch((error) => toast(errorText(error)));
      }
    } else trial[slot] = id;
    // Tanz und Emotion schließen sich gegenseitig aus
    const other = { emote: 'mood', mood: 'emote' }[slot];
    if (other && id !== 'none') {
      delete trial[other];
      if (shownLook()[other] !== 'none') trial[other] = 'none';
    }
    updateWardrobes();
    updateShop();
    showMenu(menuTab);
  }

  /* Figur so drehen, dass man das gewählte Stück sieht */
  function face(el, slot) {
    const canvas = $('.viewer canvas', el);
    if (['wings', 'cape', 'back'].includes(slot)) canvas.angle = BACK_VIEW;
    else if (['hat', 'emote', 'mood', 'item'].includes(slot)) canvas.angle = FRONT_VIEW;
  }

  function buildWardrobe(el) {
    const angle = $('.viewer canvas', el)?.angle ?? 2.6; // schräg von hinten, damit Capes sichtbar sind
    el.innerHTML = `
      <div class="viewer on-dark" tabindex="0" role="group" aria-label="${t('cos.viewer')}"><canvas class="view fill" data-view="player" aria-hidden="true"></canvas><div class="hud"><b>Skyline_</b><div class="bar"><i style="width:72%"></i></div><small>${t('pv.frame')}</small></div></div>
      <div class="slots panel">
        ${Object.entries(COSMETICS).map(([slot, ids]) => `<fieldset><legend>${t(`slot.${slot}`)}</legend><div class="options">${
          ids.map((id) => `<button type="button" class="btn btn-sm" data-action="equip" data-slot="${slot}" data-id="${id}">${t(`item.${id}`)}</button>`).join('')}</div></fieldset>`).join('')}
        <p class="hint" data-lock></p>
        <div class="row" data-trial></div>
      </div>`;
    const viewer = $('.viewer', el);
    const canvas = $('canvas', viewer);
    canvas.angle = angle;
    let from = null;
    viewer.addEventListener('pointerdown', (e) => { from = e.clientX; viewer.setPointerCapture(e.pointerId); });
    viewer.addEventListener('pointermove', (e) => { if (from !== null) { canvas.angle += (e.clientX - from) * 0.012; from = e.clientX; } });
    for (const type of ['pointerup', 'pointercancel']) viewer.addEventListener(type, () => (from = null));
    viewer.addEventListener('keydown', (e) => {
      const step = { ArrowLeft: -0.26, ArrowRight: 0.26 }[e.key];
      if (step) { e.preventDefault(); canvas.angle += step; }
    });
  }

  function updateWardrobes() {
    const look = shownLook();
    const wanted = Object.values(trial).filter((id) => shopItem(id) && !owns(id));
    $$('[data-wardrobe]').forEach((el) => {
      $('.viewer canvas', el).look = { ...look };
      $('.viewer .hud', el).className = `hud frame-${look.frame}`;
      $$('[data-action="equip"]', el).forEach((b) => b.setAttribute('aria-pressed', look[b.dataset.slot] === b.dataset.id));
      $('[data-lock]', el).textContent = wanted.length ? t('shop.trial', { price: itemPrice() }) : t(hasPlan() ? 'cos.saved' : 'cos.preview');
      $('[data-trial]', el).innerHTML = wanted.map((id) => `<button type="button" class="btn btn-solid btn-sm" data-action="buyItem" data-id="${id}">${t('shop.buy')}: ${t(`item.${id}`)}</button>`).join('');
    });
  }

  /* ---------- Cosmetics-Shop ---------- */

  let shopFilter = 'all';
  const shopSlots = [...new Set(SHOP.map((s) => s.slot))];
  /* Hüte sieht man am Kopf, Tänze und Emotionen an der Figur, alles andere einzeln */
  function itemPreview(s) {
    const person = ['hat', 'emote', 'mood'].includes(s.slot);
    const attrs = person ? `data-view="player" data-card="1"${s.slot === 'hat' ? ' data-focus="head"' : ''}` : `data-view="item" data-item="${s.id}"`;
    return `<canvas class="view fill" ${attrs} data-look="${s.slot}:${s.id}" role="img" aria-label="${itemTitle(s.id)}"></canvas>`;
  }

  /* Suche im Shop: blendet Karten aus, deren Name nicht passt */
  function searchCosmetics() {
    const field = $('#cosSearch');
    field.placeholder = t('cos.search');
    field.setAttribute('aria-label', field.placeholder);
    const query = field.value.trim().toLocaleLowerCase();
    const cards = $$('#shopGrid [data-item-card]');
    let count = 0;
    // Erst 8 Stücke, der Rest mit „Alle zeigen“ (sonst ist der Shop auf dem Handy zigtausend Pixel lang); Suche zeigt alle Treffer
    const limit = query || shopAll ? Infinity : 8;
    for (const card of cards) {
      const match = card.querySelector('h3').textContent.toLocaleLowerCase().includes(query);
      card.hidden = !match || count >= limit;
      if (match) count++;
    }
    $('#cosCount').textContent = `${count} / ${cards.length}`;
    $('#shopMore').hidden = count <= limit;
    $('#shopMore').textContent = t('shop.more', { n: count });
  }
  let shopAll = false;
  $('#cosSearch').addEventListener('input', searchCosmetics);

  function buildShop() {
    $('#shopSub').textContent = t('shop.sub', { price: itemPrice() });
    $('#shopFilters').innerHTML = tabButtons('shopFilter', [['all', t('cat.all')], ...shopSlots.map((slot) => [slot, t(`slot.${slot}`)])]);
    selectTab($('#shopFilters'), shopFilter);
    $('#shopGrid').innerHTML = [...FREE_SHOWN, ...SHOP].filter((s) => shopFilter === 'all' || s.slot === shopFilter).map((s) => `
      <li class="item panel" data-item-card="${s.id}" style="--c:${s.color}">
        <div class="item-view on-dark">${itemPreview(s)}
          ${s.isNew || s.free ? `<span class="badge">${t('shop.new')}</span>` : ''}<span class="badge badge-owned" hidden>${t('shop.owned')}</span></div>
        <h3>${itemTitle(s.id)}</h3>
        <p class="item-meta"><span>${t(`slot.${s.slot}`)}</span><b>${s.free ? t('shop.free') : itemPrice()}</b></p>
        <div class="row"><button type="button" class="btn btn-sm" data-action="try" data-id="${s.id}">${t('shop.try')}</button>
        ${s.free ? '' : `<button type="button" class="btn btn-sm btn-solid" data-action="shopMain" data-id="${s.id}"></button>`}</div>
      </li>`).join('');
    $$('#shopGrid canvas[data-view="player"]').forEach((canvas) => {
      const [slot, id] = canvas.dataset.look.split(':');
      canvas.look = { [slot]: id };
    });
    updateShop();
    searchCosmetics();
  }

  function updateShop() {
    for (const s of SHOP) {
      const card = $(`[data-item-card="${s.id}"]`);
      if (!card) continue;
      const mine = owns(s.id);
      $('.badge-owned', card).hidden = !mine;
      $('[data-action="try"]', card).hidden = mine;
      $('[data-action="shopMain"]', card).textContent = t(!mine ? 'shop.buy' : account().look[s.slot] === s.id ? 'shop.unequip' : 'shop.equip');
    }
  }

  /* Pflichtangaben beim Kauf digitaler Inhalte: AGB und Verzicht aufs Widerrufsrecht bei sofortigem Beginn */
  const beta = () => server?.payments === 'beta';
  const consent = () => `<label class="check"><input type="checkbox" id="okTerms"><span>${t('order.terms')} <a href="agb.html" target="_blank" rel="noopener">${t('info.agb.title')}</a> · <a href="widerruf.html" target="_blank" rel="noopener">${t('legal.withdrawal')}</a></span></label>
      ${beta() ? '' : `<label class="check"><input type="checkbox" id="okWaiver"><span>${t('order.waiver')}</span></label>`}<p class="error" id="orderError" role="alert" hidden></p>`;
  function consented() {
    const ok = $('#okTerms')?.checked && (beta() || $('#okWaiver')?.checked);
    if (!ok) {
      $('#orderError').textContent = t(beta() ? 'beta.consent' : 'order.consentMissing');
      $('#orderError').hidden = false;
    }
    return ok;
  }
  const orderHint = () => t(!server ? 'order.hint' : server.payments === 'stripe' ? 'order.live' : beta() ? 'beta.note' : 'order.testmode');
  const confirmText = (demo) => t(server?.payments === 'stripe' ? 'order.pay' : beta() ? 'beta.unlock' : demo);

  /* Promo-Code im Kaufdialog (nur mit Server): prüfen, neuen Preis zeigen, beim Kauf mitschicken */
  let promoCode = '';
  const promoField = (kind, id) => (server ? `<div class="inline-form promo"><label class="field">${t('promo.label')}<input id="promoCode" maxlength="24" autocomplete="off" spellcheck="false"></label>
      <button class="btn" type="button" data-action="checkPromo" data-kind="${kind}" data-id="${id}">${t('promo.apply')}</button></div><p class="hint" id="promoInfo" role="status" hidden></p>` : '');
  async function checkPromo(kind, id) {
    const code = $('#promoCode').value.trim(), info = $('#promoInfo');
    promoCode = '';
    if (!code) return (info.hidden = true);
    try {
      const result = await api.promo({ code, kind, id });
      promoCode = result.code;
      info.textContent = t('promo.applied', { percent: result.percent, price: money(result.cents), before: money(result.original) });
    } catch (error) {
      info.textContent = errorText(error);
    }
    info.hidden = false;
  }

  /* Auf dem Server kaufen: weiter zur Zahlung oder (Testbetrieb) sofort gutschreiben */
  function serverBuy(kind, id, done) {
    remote(async () => {
      const result = await api.checkout({ kind, id, termsAccepted: true, waiverAccepted: !beta(), ...(promoCode ? { promo: promoCode } : {}) });
      if (result.url) {
        if (!/^https:\/\//.test(result.url)) throw Object.assign(new Error('url'), { code: 'error' });
        location.assign(result.url);
        return null;
      }
      const me = await api.me();
      applyMe(me);
      closeDialogs();
      done();
      return me;
    });
  }

  function buyItem(id) {
    if (!account()) return openAuth('register', () => buyItem(id));
    if (owns(id)) return wear(shopItem(id).slot, id);
    if (server?.payments === 'off') return openInfo(t('shop.confirmTitle'), `<p>${t('shop.closed')}</p>`);
    promoCode = '';
    openInfo(t(beta() ? 'beta.title' : 'shop.confirmTitle'), `<ul class="list"><li><span>${t('shop.article')}</span><b>${itemTitle(id)}</b></li><li><span>${t('order.price')}</span><b>${beta() ? money(0) : itemPrice()}</b></li></ul>
      <p class="hint">${orderHint()}</p>${promoField('item', id)}${consent()}
      <button class="btn btn-solid btn-lg" type="button" data-action="confirmItem" data-id="${id}">${confirmText('shop.confirm')}</button>`);
  }

  /* ---------- Client-Menü ---------- */

  const lookRows = () => Object.keys(COSMETICS).map((slot) => `<li><span>${t(`slot.${slot}`)}</span><b>${t(`item.${equippedLook()[slot]}`)}</b></li>`).join('');
  const link = (href, key, solid = false) => `<a class="btn${solid ? ' btn-solid' : ''}" href="${href}">${t(key)}</a>`;

  const MENU = {
    account: ['menu.account', () => `<h3>${account() ? t('menu.signedIn', { name: esc(account().name) }) : t('menu.signedOut')}</h3><p>${t('menu.accountText')}</p><button class="btn btn-solid" type="button" data-action="account">${t(account() ? 'menu.openCab' : 'menu.signIn')}</button>`],
    inventory: ['menu.inventory', () => `<h3>${t('menu.equipped')}</h3><ul class="list">${lookRows()}</ul>${link('#konto-inventar', 'menu.openInv')}`],
    cosmetics: ['menu.cosmetics', () => `<h3>${t('menu.library')}</h3><ul class="list">${Object.entries(COSMETICS).map(([slot, ids]) => `<li><span>${t(`slot.${slot}`)}</span><b>${t('menu.styles', { n: ids.filter((id) => id !== 'none').length })}</b></li>`).join('')}</ul>${link('#cosmetics', 'menu.view3d', true)}`],
    shop: ['menu.shop', () => `<h3>${t('nav.pricing')}</h3><ul class="list">${Object.values(PLANS).map((p) => `<li><span>${planName(p.id)}</span><b>${money(p.cents)}</b></li>`).join('')}</ul><div class="row">${link('#tarife', 'toPricing', true)}${link('#shop', 'shop.open')}</div>`],
    community: ['menu.community', () => `<h3>${t('info.community.title')}</h3><p>${t('menu.communityText')}</p><button class="btn" type="button" data-action="info" data-id="community">${t('menu.more')}</button>`],
    download: ['menu.download', () => `<h3>${t('menu.launcher')}</h3><p>${t('menu.launcherText')}</p>${link('#konto-download', 'menu.toDownload', true)}`],
  };
  let menuTab = 'account';
  function showMenu(id) {
    menuTab = id;
    if (!$('#menuTabs')) return; // Menü-Vorschau gibt es auf der neuen Startseite nicht mehr
    selectTab($('#menuTabs'), id);
    $('#menuBody').innerHTML = MENU[id][1]();
  }

  /* ---------- Dokumentation & Support ---------- */

  function buildAccordion(id, prefix, count) {
    const box = $(`#${id}`);
    const open = $$('details', box).map((d) => d.open);
    box.innerHTML = Array.from({ length: count }, (_, i) =>
      `<details${open[i] ? ' open' : ''}><summary><span>${t(`${prefix}.${i + 1}.q`)}</span></summary><p>${t(`${prefix}.${i + 1}.a`)}</p></details>`).join('');
  }

  /* ---------- Tarife ---------- */

  let shownPlan = null;
  function showPlan(id, force = false) {
    const p = PLANS[id];
    $$('.plan').forEach((el) => el.classList.toggle('active', el.dataset.plan === id));
    $$('.plan [data-action="details"]').forEach((b) => b.setAttribute('aria-expanded', b.dataset.id === id));
    if (shownPlan === id && !force) return;
    shownPlan = id;
    const panel = $('#proscons');
    panel.classList.remove('empty');
    panel.style.order = Object.keys(PLANS).indexOf(id) * 2 + 1; // schmal: direkt unter dem Tarif
    const sums = { save: money(3 * PLANS.d30.cents - PLANS.d90.cents), three: money(3 * PLANS.d30.cents), four: money(4 * PLANS.d30.cents), d90: money(PLANS.d90.cents) };
    const list = (prefix, keys) => keys.map((key) => `<li>${t(`${prefix}.${key}`, sums)}</li>`).join('');
    panel.innerHTML = `<h3>${planName(id)} · ${money(p.cents)}</h3><div><h4>${t('pricing.pros')}</h4><ul>${list('pro', p.pros)}</ul></div><div class="cons"><h4>${t('pricing.cons')}</h4><ul>${list('con', p.cons)}</ul></div>`;
  }

  function buildPricing() {
    const panel = $('#proscons');
    $$('.plan').forEach((el) => el.remove());
    Object.values(PLANS).forEach((p, i) => {
      const el = document.createElement('article');
      el.className = 'plan panel';
      el.dataset.plan = p.id;
      el.style.order = i * 2;
      el.innerHTML = `<div><h3>${planName(p.id)}</h3><p class="claim">${t(`plan.${p.id}.claim`)}</p></div>
        <p class="price"><b>${money(p.cents)}</b><span>${p.days ? t('pricing.perDay', { price: money(Math.round(p.cents / p.days)) }) : t('pricing.once')}</span></p>
        <div class="row"><button class="btn btn-solid" type="button" data-action="buy" data-id="${p.id}">${t('pricing.choose', { name: planName(p.id) })}</button>
        <button class="btn" type="button" data-action="details" data-id="${p.id}" aria-controls="proscons" aria-expanded="false">${t('pricing.details')}</button></div>`;
      el.addEventListener('pointerenter', (e) => { if (e.pointerType === 'mouse') showPlan(p.id); });
      el.addEventListener('focusin', (e) => { if (e.target.matches(':focus-visible')) showPlan(p.id); });
      el.addEventListener('click', () => showPlan(p.id));
      panel.before(el);
    });
    if (shownPlan) return showPlan(shownPlan, true);
    panel.classList.add('empty');
    panel.style.order = 99;
    panel.textContent = t('pricing.hint');
  }

  function choosePlan(id) {
    if (!account()) {
      openAuth('register', () => choosePlan(id));
      return;
    }
    const p = PLANS[id];
    if (!buyPlan(account().plan, id, Date.now())) {
      openInfo(t('order.lifeTitle'), `<p>${t('order.lifeText')}</p>${link('#konto', 'toCabinet', true)}`);
      return;
    }
    if (server?.payments === 'off') return openInfo(t('order.title'), `<p>${t('shop.closed')}</p>`);
    const extend = hasPlan() && p.days ? `<p>${t('order.extend')}</p>` : '';
    promoCode = '';
    openInfo(t(beta() ? 'beta.title' : 'order.title'), `<ul class="list"><li><span>${t('order.plan')}</span><b>${planName(id)}</b></li><li><span>${t('order.price')}</span><b>${money(beta() ? 0 : p.cents)}</b></li></ul>${extend}
      <p class="hint">${orderHint()}</p>${promoField('plan', id)}${consent()}
      <button class="btn btn-solid btn-lg" type="button" data-action="confirmBuy" data-id="${id}">${confirmText('order.confirm')}</button>`);
  }

  /* ---------- Login / Registrierung ---------- */

  let authMode = 'login', pending = null;

  function setAuthMode(mode) {
    authMode = mode;
    const register = mode === 'register';
    selectTab($('#auth .segment'), mode);
    $('#authTitle').textContent = t(register ? 'auth.create' : 'auth.welcome');
    $('#authSubmit').textContent = t(register ? 'auth.submitRegister' : 'auth.submitLogin');
    $('#authHint').textContent = t(server ? 'auth.hintServer' : 'auth.hint');
    $$('[data-register]').forEach((el) => (el.hidden = !register));
    // Mit Server: Anmeldung auch mit dem Benutzernamen
    const byName = server && !register;
    $('[name="email"]').type = byName ? 'text' : 'email';
    $('#authEmailLabel').textContent = t(byName ? 'auth.emailOrName' : 'auth.email');
    $('[name="password"]').autocomplete = register ? 'new-password' : 'current-password';
    clearErrors();
  }

  function clearErrors() {
    $('#authError').hidden = true;
    $$('#authForm input').forEach((i) => { i.removeAttribute('aria-invalid'); i.removeAttribute('aria-describedby'); });
  }

  function openAuth(mode, then = null) {
    if (STATIC && !server) return openInfo(t('static.title'), `<p>${t('static.text')}</p><div class="row"><button class="btn btn-solid btn-lg" type="button" data-action="download">${t('dl.button')}</button></div>`);
    closeDialogs();
    $('#authForm').reset();
    setAuthMode(mode);
    // Der close-Handler läuft asynchron; Folgeaktion erst danach merken.
    setTimeout(() => (pending = then));
    $('#auth').showModal();
  }

  function submitAuth(form) {
    const field = (n) => form.elements[n];
    const name = field('name').value.trim();
    const email = field('email').value.trim().toLowerCase();
    const password = field('password').value;
    const register = authMode === 'register';
    const fail = (input, key) => {
      clearErrors();
      input.setAttribute('aria-invalid', 'true');
      input.setAttribute('aria-describedby', 'authError');
      input.focus();
      $('#authError').textContent = t(key);
      $('#authError').hidden = false;
    };
    if (register && !/^\w{3,16}$/.test(name)) return fail(field('name'), 'auth.errName');
    if (!email || !field('email').validity.valid || (register && !email.includes('@'))) return fail(field('email'), 'auth.errEmail');
    if (password.length < 8) return fail(field('password'), 'auth.errPassword');
    if (register && password !== field('repeat').value) return fail(field('repeat'), 'auth.errRepeat');
    if (register && !field('terms').checked) return fail(field('terms'), 'auth.errTerms');
    if (server) {
      const button = $('#authSubmit');
      button.disabled = true;
      (register ? api.register({ email, name, password, termsAccepted: true }) : api.login({ login: email, password }))
        .then((me) => { applyMe(me); signedIn(form); })
        .catch((error) => fail(field(error.code === 'name' ? 'name' : error.code === 'password' || error.code === 'login' ? 'password' : 'email'), ERRORS[error.code] || 'server.error'))
        .finally(() => (button.disabled = false));
      return;
    }
    const exists = Object.hasOwn(state.accounts, email);
    if (register && exists) return fail(field('email'), 'auth.errExists');
    if (!register && !exists) return fail(field('email'), 'auth.errUnknown');

    if (register) state.accounts[email] = newAccount(name);
    state.session = email;
    save();
    signedIn(form);
  }

  function signedIn(form) {
    const then = pending;
    pending = null;
    form.reset();
    $('#auth').close();
    refresh();
    toast(t('auth.done', { name: account().name }));
    if (then) then();
    else go('#konto');
  }

  /* ---------- Kabinett ---------- */

  const locked = (key) => `<p>${t(key)}</p>${link('#tarife', 'toPricing', true)}`;

  const TABS = {
    profil: ['cab.profile', (a) => `
      <form class="inline-form" data-form="profile"><label class="field">${t('auth.name')}<input name="name" value="${esc(a.name)}" maxlength="16"></label><button class="btn btn-solid" type="submit">${t('profile.save')}</button></form>
      <ul class="list"><li><span>${t('auth.email')}</span><b>${esc(state.session)}</b></li><li><span>${t('profile.modules')}</span><b>${a.modules.length}</b></li></ul>
      ${server ? `<h3>${t('link.title')}</h3><p class="hint">${t('link.text')}</p>
      ${a.players?.length ? `<ul class="list">${a.players.map((p) => `<li><span>${esc(p.name)}</span><button class="btn btn-sm" type="button" data-action="unlink" data-id="${esc(p.uuid)}">${t('link.remove')}</button></li>`).join('')}</ul>` : ''}
      <div class="row"><button class="btn" type="button" data-action="showFriends">${t('friends.show')}</button><button class="btn" type="button" data-action="linkCode">${t('link.create')}</button><button class="btn" type="button" data-action="exportData">${t('privacy.export')}</button></div>` : ''}
      <div class="row"><button class="btn" type="button" data-action="logout">${t('profile.logout')}</button><button class="btn" type="button" data-action="askDelete">${t('profile.delete')}</button></div>`],
    inventar: ['cab.inventory', (a) => `
      <h3>${t('menu.equipped')}</h3><ul class="list">${lookRows()}</ul>${link('#konto-cosmetics', 'inv.change')}
      <h3>${t('shop.mine')}</h3>${a.owned.length ? `<ul class="list">${a.owned.map((id) => `<li><span>${itemTitle(id)}</span><button type="button" class="btn btn-sm" data-action="shopMain" data-id="${id}">${t(Object.values(a.look).includes(id) ? 'shop.unequip' : 'shop.equip')}</button></li>`).join('')}</ul>` : `<p>${t('shop.mineNone')}</p>`}
      ${link('#shop', 'shop.open')}
      <h3>${t('profile.modules')}</h3>${a.modules.length ? `<ul class="tags">${a.modules.map((id) => `<li>${moduleName(id)}</li>`).join('')}</ul>` : `<p>${t('inv.none')}</p>`}
      ${link('#funktionen', 'inv.choose')}`],
    cosmetics: ['cab.cosmetics', () => '<div class="wardrobe" data-wardrobe></div>'],
    kaeufe: ['cab.purchases', (a) => (a.purchases.length ? `
      <div class="table-scroll"><table><thead><tr><th>${t('buy.date')}</th><th>${t('shop.article')}</th><th>${t('order.price')}</th><th>${t('buy.kind')}</th></tr></thead><tbody>${
        [...a.purchases].reverse().map((p) => `<tr><td>${date(p.date)}</td><td>${p.item ? itemTitle(p.item) : planName(p.id)}</td><td>${p.item ? itemPrice() : money(PLANS[p.id].cents)}</td><td>${t(p.provider === 'stripe' ? 'buy.paid' : 'buy.demo')}</td></tr>`).join('')}</tbody></table></div>`
      : `<p>${t('buy.none')}</p>${link('#tarife', 'toPricing', true)}`)],
    cloud: ['cab.cloud', (a) => `
      <p class="hint">${t('cloud.hint')}</p>
      ${hasPlan() ? `<form class="inline-form" data-form="config"><label class="field">${t('cloud.name')}<input name="name" maxlength="32" placeholder="${t('cloud.namePh')}" required></label><button class="btn btn-solid" type="submit">${t('cloud.save')}</button></form>` : locked('cloud.locked')}
      ${a.configs.length ? `<ul class="list">${a.configs.map((c, i) => `<li><div><b>${esc(c.name)}</b><br><span>${t('cloud.count', { n: c.modules.length })}</span></div><div class="row">
        <button class="btn btn-sm" type="button" data-action="loadConfig" data-id="${i}">${t('cloud.load')}</button>
        <button class="btn btn-sm" type="button" data-action="exportConfig" data-id="${i}">${t('cloud.export')}</button>
        <button class="btn btn-sm" type="button" data-action="askRemoveConfig" data-id="${i}">${t('cloud.delete')}</button></div></li>`).join('')}</ul>` : `<p>${t('cloud.none')}</p>`}`],
    download: ['cab.download', () => (hasPlan() ? `
      <h3>${t('dl.title')}</h3><p>${t('dl.text')}</p>
      <div class="row"><button class="btn btn-solid btn-lg" type="button" data-action="download">${t('dl.button')}</button><button class="btn btn-lg" type="button" data-action="exportConfig" data-id="current">${t('dl.config')}</button></div>`
      : locked('dl.locked'))],
  };

  let cabTab = 'profil';

  function renderStatus() {
    const plan = account().plan;
    const s = planStatus(plan, Date.now());
    $('#status').innerHTML = !s.active
      ? `<div><p class="big">${t('status.none')}</p>${s.expired ? `<p>${t('status.expired', { plan: planName(plan.id), date: date(plan.end) })}</p>` : ''}<p>${t('status.noneText')}</p></div><a class="btn btn-solid btn-lg" href="#tarife">${t('toPricing')}</a>`
      : `<div><p class="big">${s.lifetime ? t('status.unlimited') : t('status.left', { time: duration(s) })}</p><p><b>${t('status.active', { plan: planName(plan.id) })}</b></p>${
          s.lifetime ? `<p>${t('status.never')}</p>` : `<div class="bar" role="progressbar" aria-label="${t('status.progress')}" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${Math.round(s.ratio * 100)}"><i style="width:${s.ratio * 100}%"></i></div><p>${t('status.until', { date: date(plan.end) })}</p>`}</div>${
          s.lifetime ? `<span class="chip">${planName('life')}</span>` : `<a class="btn btn-lg" href="#tarife">${t('status.extend')}</a>`}`;
  }

  function renderCabinet() {
    const a = account();
    splitWords($('#cabTitle'), t('cab.hello', { name: a.name }));
    $('#demoSwitch').closest('fieldset').hidden = Boolean(server);
    $$('#demoSwitch button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === (hasPlan() ? a.plan.id : 'none')));
    $$('#cabNav a').forEach((item) => {
      if (item.hash === (cabTab === 'profil' ? '#konto' : `#konto-${cabTab}`)) item.setAttribute('aria-current', 'page');
      else item.removeAttribute('aria-current');
    });
    renderStatus();
    const hadFocus = $('#cabBody').contains(document.activeElement);
    $('#cabBody').innerHTML = `<h2>${t(TABS[cabTab][0])}</h2>${TABS[cabTab][1](a)}`;
    const wardrobe = $('#cabBody [data-wardrobe]');
    if (wardrobe) buildWardrobe(wardrobe);
    updateWardrobes();
    if (hadFocus) $('#cabBody').focus({ preventScroll: true });
  }

  function refresh() {
    showMenu(menuTab);
    updateShop();
    if (selected) $('#dActive').checked = activeModules().includes(selected);
    if (!$('#cabinet').hidden && account()) renderCabinet();
    else updateWardrobes();
  }

  /* ---------- Sprache ---------- */

  function applyLanguage(code) {
    document.documentElement.lang = I18N.set(code);
    $$('[data-i18n]').forEach((el) => {
      if (el.hasAttribute('data-split')) splitWords(el, t(el.dataset.i18n));
      else el.textContent = t(el.dataset.i18n);
    });
    heroTitle();
    $$('[data-i18n-aria]').forEach((el) => el.setAttribute('aria-label', t(el.dataset.i18nAria)));
    $$('[data-i18n-ph]').forEach((el) => (el.placeholder = t(el.dataset.i18nPh)));
    $$('[data-i18n-alt]').forEach((el) => (el.alt = `${t('shot')}: ${t(el.dataset.i18nAlt)}`));
    selectTab($('.lang'), I18N.lang);
    buildSlides();
    buildModules();
    buildPricing();
    buildShop();
    if ($('#showcase')) window.WShowcase.build();
    window.WModules?.build();
    window.WMenu?.build();
    if ($('#factCosmetics')) $('#factCosmetics').textContent = SHOP.length;
    if ($('#bandCos')) $('#bandCos').textContent = FREE_SHOWN.length + SHOP.length;
    buildAccordion('docs', 'docs', 5);
    buildAccordion('faq', 'support', 4);
    if ($('#feelFaq')) buildAccordion('feelFaq', 'feel', 3);
    if ($('#menuTabs')) $('#menuTabs').innerHTML = tabButtons('menuTab', Object.entries(MENU).map(([id, [key]]) => [id, t(key)]), () => 'menuBody');
    $$('#home [data-wardrobe]').forEach(buildWardrobe);
    setAuthMode(authMode);
    refresh();
    labelTheme();
    setTitle();
  }

  const setTitle = () => (document.title = t($('#cabinet').hidden ? 'meta.title' : 'meta.cabinet'));

  /* ---------- Routing ---------- */

  function go(hash) {
    if (location.hash === hash) route();
    else location.hash = hash;
  }

  function closeIsland() {
    $('#island').classList.remove('open');
    $('.menu-btn').setAttribute('aria-expanded', 'false');
  }

  function route() {
    closeDialogs();
    closeIsland();
    $('#detail')?.classList.remove('open');
    const hash = location.hash.slice(1);
    const match = /^konto(?:-(\w+))?$/.exec(hash);
    const wasCabinet = !$('#cabinet').hidden;
    const showCabinet = Boolean(match && account());
    $('#home').hidden = showCabinet;
    $('#cabinet').hidden = !showCabinet;
    setTitle();
    if (showCabinet) {
      cabTab = Object.hasOwn(TABS, match[1] ?? '') ? match[1] : 'profil';
      renderCabinet();
      if (!wasCabinet) {
        scrollTo({ top: 0, behavior: 'instant' });
        replay($('#cabTitle'), 'play');
        $('#cabTitle').focus({ preventScroll: true });
      }
      return;
    }
    if (wasCabinet) { updateWardrobes(); showMenu(menuTab); }
    // Cosmetics: eigene Seite statt eines Abschnitts der Startseite
    const root = document.documentElement, cosPage = hash === 'cosmetics', wasCos = root.classList.contains('cos-page');
    root.classList.toggle('cos-page', cosPage);
    if (cosPage || wasCos) scrollTo({ top: 0, behavior: 'instant' });
    if (cosPage) {
      requestAnimationFrame(() => dispatchEvent(new Event('resize'))); // 3D-Figur war versteckt: Größe neu messen
      return;
    }
    if (match) {
      history.replaceState(null, '', '#start');
      if (!server && api.signedIn()) return; // Server wird noch gesucht, danach geht es weiter
      openAuth('login', () => go(`#${hash}`));
    } else if (wasCabinet || hash) {
      document.getElementById(hash)?.scrollIntoView();
    }
  }

  /* ---------- Aktionen ---------- */

  function download(filename, data) {
    const anchor = document.createElement('a');
    anchor.href = URL.createObjectURL(new Blob([data], { type: 'application/json' }));
    anchor.download = filename;
    anchor.click();
    setTimeout(() => URL.revokeObjectURL(anchor.href), 1000);
  }

  /* Ohne Server liegt das Setup in Teilen: laden, zusammensetzen, Prüfsumme vergleichen, speichern */
  let joining = false;
  // Service Worker (sw.js) fügt die Setup-Teile beim Herunterladen zusammen: der Download startet sofort
  if (STATIC && 'serviceWorker' in navigator) navigator.serviceWorker.register('sw.js').catch(() => {});

  /* Launcher je System (meta wv-files, gesetzt von launcher/tools/pages.js): Pfad|Teile|sha256|Größe */
  const FILES = (document.querySelector('meta[name="wv-files"]')?.content || '').split(' ').filter(Boolean).map((entry) => {
    const [src, parts, sha, size] = entry.split('|');
    return { src, name: src.split('/').pop(), parts: Number(parts), sha, size: Number(size) };
  });
  const fileFor = (name) => FILES.find((file) => file.name === name);
  const SETUP = { src: DOWNLOAD_URL, name: 'AetherisClient-Setup.exe', parts: Number(STATIC?.[0]), sha: STATIC?.[1], size: Number(STATIC?.[3]) };

  function userOs() {
    const p = `${navigator.userAgentData?.platform || ''} ${navigator.platform || ''} ${navigator.userAgent}`.toLowerCase();
    if (/android|iphone|ipad/.test(p)) return 'windows';
    return /mac/.test(p) ? 'mac' : /linux|x11|cros/.test(p) ? 'linux' : 'windows';
  }

  const SYSTEMS = [
    { id: 'windows', ext: '.exe', files: [['AetherisClient-Setup.exe', 'dl.os.winFile']] },
    { id: 'mac', ext: '.zip', files: [['AetherisClient-macOS-arm64.zip', 'dl.os.macArm'], ['AetherisClient-macOS-x64.zip', 'dl.os.macIntel']] },
    { id: 'linux', ext: '.tar.gz', files: [['AetherisClient-Linux-x64.tar.gz', 'dl.os.linuxFile']] },
  ];

  /* Auswahl im Download-Fenster: dein System zuerst und hervorgehoben, je System Dateityp, Größe und Hinweis */
  function osPicker() {
    const mine = userOs();
    const list = [...SYSTEMS].sort((a, b) => (b.id === mine) - (a.id === mine));
    return `<p class="os-lead">${t('dl.os.lead')}</p><div class="os-pick">${list.map((sys, i) => `
      <section class="os-card${sys.id === mine ? ' is-mine' : ''}" style="--i:${i}">
        <div class="os-ext" aria-hidden="true"><span>${sys.ext}</span></div>
        <div class="os-info">
          <h3>${t(`dl.os.${sys.id}`)}${sys.id === mine ? `<span class="os-mine">${t('dl.os.mine')}</span>` : ''}</h3>
          <p>${t(`dl.os.${sys.id}Text`)}</p>
          <div class="os-files">${sys.files.map(([name, label]) => {
            const file = fileFor(name);
            if (!file) return `<span class="os-file is-off">${t(label)}</span>`;
            return `<button type="button" class="os-file" data-action="getFile" data-id="${name}"><span>${t(label)}</span><small>${name.slice(name.indexOf('.'))}${file.size ? ` · ${t('dl.os.mb', { n: Math.round(file.size / 1048576) })}` : ''}</small><i aria-hidden="true">↓</i></button>`;
          }).join('')}</div>
          ${sys.id === 'windows' ? '' : `<p class="os-note">${t(`dl.os.${sys.id}Note`)}</p>`}
        </div>
      </section>`).join('')}</div>`;
  }

  async function joinFile(file, button) {
    if (joining || !file) return;
    const done = () => openInfo(t('static.doneTitle'), `<p>${t(file.name.endsWith('.exe') ? 'static.done' : 'dl.os.done')}</p>`);
    if (!(file.parts > 0)) {
      location.assign(file.src);
      return;
    }
    if (navigator.serviceWorker?.controller && file.size) {
      button?.classList.add('is-loading');
      location.assign(`download/${file.name}?src=${encodeURIComponent(file.src)}&n=${file.parts}&size=${file.size}`);
      setTimeout(done, 800);
      return;
    }
    joining = true;
    button?.classList.add('is-loading');
    try {
      // ohne Service Worker: alle Teile gleichzeitig laden, dann zusammensetzen
      let loaded = 0;
      toast(t('static.loading', { n: 0, all: file.parts }));
      const parts = await Promise.all(Array.from({ length: file.parts }, async (_, i) => {
        const response = await fetch(`${file.src}.part${i + 1}`);
        if (!response.ok) throw new Error(String(response.status));
        const bytes = await response.arrayBuffer();
        toast(t('static.loading', { n: ++loaded, all: file.parts }));
        return bytes;
      }));
      const blob = new Blob(parts, { type: 'application/octet-stream' });
      const sum = [...new Uint8Array(await crypto.subtle.digest('SHA-256', await blob.arrayBuffer()))].map((b) => b.toString(16).padStart(2, '0')).join('');
      if (sum !== file.sha) throw new Error('sha256');
      const anchor = document.createElement('a');
      anchor.href = URL.createObjectURL(blob);
      anchor.download = file.name;
      anchor.click();
      setTimeout(() => URL.revokeObjectURL(anchor.href), 60000);
      done();
    } catch (error) {
      toast(t('static.failed'));
    }
    button?.classList.remove('is-loading');
    joining = false;
  }

  const actions = {
    skip(target, e) {
      e.preventDefault(); // Sprung zum sichtbaren Inhalt, ohne das Kabinett zu verlassen
      const main = $('#home').hidden ? $('#cabinet') : $('#home');
      main.tabIndex = -1;
      main.focus();
    },
    lang(button) {
      remember('wv-lang', button.dataset.id);
      applyLanguage(button.dataset.id);
      // Überschriften und Texte erscheinen in der neuen Sprache animiert
      $$('[data-split]').forEach((el) => replay(el, 'play'));
      replay(document.body, 'swap');
    },
    theme() {
      const next = document.documentElement.dataset.theme === 'light' ? 'dark' : 'light';
      document.documentElement.dataset.theme = next;
      remember('wv-theme', next);
      labelTheme();
    },
    menu(button) {
      button.setAttribute('aria-expanded', $('#island').classList.toggle('open'));
    },
    account() { if (account()) go('#konto'); else openAuth('login'); },
    register() { if (account()) go('#konto'); else openAuth('register'); },
    close(button) { button.closest('dialog').close(); },
    authMode(button) { setAuthMode(button.dataset.id); },
    filmPrev() { filmStep(-1); },
    filmNext() { filmStep(1); },
    prev() { showSlide(slide - 1); },
    next() { showSlide(slide + 1); },
    slide(button) { showSlide(Number(button.dataset.id)); },
    filter(button) { showCategory(button.dataset.id); },
    module(button) {
      clearTimeout(hoverTimer);
      const id = button.dataset.id;
      if (isNarrow()) {
        selectModule(id);
        $('#detail').classList.add('open');
        $('.detail-close').focus({ preventScroll: true });
        return;
      }
      pinned = pinned === id ? null : id;
      selectModule(id);
    },
    unpin() { pinned = null; $('#unpin').hidden = true; },
    closeDetail() {
      $('#detail')?.classList.remove('open');
      $(`.module[data-id="${selected}"]`)?.focus({ preventScroll: true });
    },
    equip(button) {
      wear(button.dataset.slot, button.dataset.id);
      face(button.closest('[data-wardrobe]'), button.dataset.slot);
    },
    try(button) {
      const { slot } = shopItem(button.dataset.id) || FREE_SHOWN.find((s) => s.id === button.dataset.id);
      wear(slot, button.dataset.id);
      const wardrobe = $('#home [data-wardrobe]');
      face(wardrobe, slot);
      wardrobe.scrollIntoView({ block: 'start' });
    },
    shopFilter(button) { shopFilter = button.dataset.id; buildShop(); },
    buyItem(button) { buyItem(button.dataset.id); },
    checkPromo(button) { checkPromo(button.dataset.kind, button.dataset.id); },
    shopMain(button) {
      const { id } = button.dataset;
      if (!owns(id)) return buyItem(id);
      const { slot } = shopItem(id);
      wear(slot, account().look[slot] === id ? 'none' : id);
      if (!$('#cabinet').hidden) renderCabinet();
    },
    confirmItem(button) {
      const { id } = button.dataset;
      if (!account() || owns(id) || !consented()) return;
      if (server) {
        return serverBuy('item', id, () => {
          wear(shopItem(id).slot, id);
          toast(t('shop.done', { name: t(`item.${id}`) }));
        });
      }
      account().owned.push(id);
      account().purchases.push({ item: id, date: Date.now() });
      closeDialogs();
      wear(shopItem(id).slot, id);
      refresh();
      toast(t('shop.done', { name: t(`item.${id}`) }));
    },
    menuTab(button) { showMenu(button.dataset.id); },
    details(button) { showPlan(button.dataset.id); },
    buy(button) { showPlan(button.dataset.id); choosePlan(button.dataset.id); },
    confirmBuy(button) {
      if (!account() || !consented()) return;
      if (server) {
        return serverBuy('plan', button.dataset.id, () => {
          go('#konto');
          toast(t('order.activated'));
        });
      }
      const now = Date.now();
      const plan = account() && buyPlan(account().plan, button.dataset.id, now);
      if (!plan) return;
      account().plan = plan;
      account().purchases.push({ id: button.dataset.id, date: now });
      save();
      closeDialogs();
      refresh();
      go('#konto');
      toast(t('order.done'));
    },
    demo(button) {
      const id = button.dataset.id;
      const a = account();
      a.purchases = a.purchases.filter((p) => p.item); // gekaufte Cosmetics bleiben erhalten
      if (id === 'none') {
        a.plan = null;
      } else {
        // Beispiel: Tarif läuft schon eine Weile, damit die Restlaufzeit sichtbar wird.
        const start = Date.now() - { d30: 7 * DAY + 5 * HOUR, d90: 21 * DAY + 2 * HOUR, life: 3 * DAY }[id];
        a.plan = { id, start, end: PLANS[id].days && start + PLANS[id].days * DAY };
        a.purchases.push({ id, date: start });
      }
      save();
      refresh();
    },
    linkCode() {
      remote(() => api.linkCode(), (result) => openInfo(t('link.title'), `<p class="big code">${esc(result.code)}</p><p>${t('link.howto', { n: result.minutes })}</p>`));
    },
    unlink(button) { remote(() => api.unlink(button.dataset.id)); },
    /* Freunde aus dem Spiel, für alle verknüpften Minecraft-Konten */
    showFriends() {
      remote(() => api.friends(), (result) => {
        const status = (f) => t(f.state === 'accepted' ? (f.online ? (f.server ? 'friends.onServer' : 'friends.online') : 'friends.offline') : `friends.${f.state}`, { server: esc(f.server || '') });
        openInfo(t('friends.title'), !result.players.length ? `<p>${t('friends.noPlayer')}</p>` : result.players.map((p) => `<h3>${esc(p.name)}</h3>${p.friends.length
          ? `<ul class="list">${p.friends.map((f) => `<li><span>${esc(f.name)}</span><b>${status(f)}</b></li>`).join('')}</ul>` : `<p>${t('friends.none')}</p>`}`).join(''));
      });
    },
    exportData() { remote(() => api.exportData(), (data) => download('whitevisuals-daten.json', JSON.stringify(data, null, 2))); },
    logout() {
      trial = {};
      if (server) {
        api.logout();
        state = sanitize(null);
      }
      state.session = null;
      save();
      go('#start');
      refresh();
      toast(t('profile.loggedOut'));
    },
    askDelete() {
      const password = server ? `<label class="field"><span>${t('auth.password')}</span><input type="password" id="deletePassword" autocomplete="current-password"></label>` : '';
      openInfo(t('profile.deleteTitle'), `<p>${t('profile.deleteText')}</p>${password}<button class="btn btn-solid" type="button" data-action="deleteAccount">${t('profile.deleteNow')}</button>`);
    },
    deleteAccount() {
      if (server) {
        const password = $('#deletePassword').value;
        return remote(() => api.remove(password), () => { closeDialogs(); actions.logout(); });
      }
      delete state.accounts[state.session];
      actions.logout();
    },
    loadConfig(button) {
      const config = account().configs[button.dataset.id];
      account().modules = [...config.modules];
      save();
      refresh();
      toast(t('cloud.loaded', { name: config.name }));
    },
    exportConfig(button) {
      const config = button.dataset.id === 'current' ? { name: t('cloud.current'), modules: activeModules() } : account().configs[button.dataset.id];
      const safe = config.name.replace(/[^\p{L}\p{N}_-]+/gu, '_');
      download(`aetherisclient-${safe}.json`, JSON.stringify({ client: 'WhiteVisuals', ...config, look: equippedLook() }, null, 2));
      toast(t('cloud.exported'));
    },
    askRemoveConfig(button) {
      const config = account().configs[button.dataset.id];
      openInfo(t('cloud.deleteTitle'), `<p>${t('cloud.deleteText', { name: esc(config.name) })}</p><button class="btn btn-solid" type="button" data-action="removeConfig" data-id="${Number(button.dataset.id)}">${t('cloud.deleteNow')}</button>`);
    },
    removeConfig(button) {
      if (server) {
        const { id } = account().configs[button.dataset.id];
        closeDialogs();
        return remote(() => api.removeConfig(id));
      }
      account().configs.splice(Number(button.dataset.id), 1);
      save();
      closeDialogs();
      refresh();
    },
    download() {
      if (!DOWNLOAD_URL) {
        openInfo(t('dl.missingTitle'), `<p>${t('dl.missingText')}</p>${link('#konto', 'dl.back')}`);
        return;
      }
      if (FILES.length) openInfo(t('dl.os.title'), osPicker()); // Windows, macOS, Linux zur Wahl
      else if (STATIC) joinFile(SETUP);
      else location.assign(DOWNLOAD_URL);
    },
    getFile(button) { joinFile(fileFor(button.dataset.id), button); },
    shopMore() { shopAll = true; searchCosmetics(); },
    info(button) {
      const id = button.dataset.id;
      const extra = id === 'community' ? link('#cosmetics', 'menu.view3d') : '';
      openInfo(t(`info.${id}.title`), `<p>${t(`info.${id}.text`)}</p>${extra}`);
    },
  };

  const forms = {
    profile(form) {
      const name = form.elements.name.value.trim();
      if (!/^\w{3,16}$/.test(name)) return toast(t('auth.errName'));
      if (server) return remote(() => api.update({ name }), () => toast(t('profile.saved')));
      account().name = name;
      save();
      refresh();
      toast(t('profile.saved'));
    },
    config(form) {
      const name = form.elements.name.value.trim();
      if (!name) return toast(t('cloud.needName'));
      if (server) return remote(() => api.saveConfig({ name, modules: [...account().modules] }), () => toast(t('cloud.saved', { name })));
      account().configs.push({ name, modules: [...account().modules] });
      save();
      refresh();
      toast(t('cloud.saved', { name }));
    },
  };

  function labelTheme() {
    const label = t(document.documentElement.dataset.theme === 'light' ? 'theme.toDark' : 'theme.toLight');
    $('#themeBtn').setAttribute('aria-label', label);
    $('#themeBtn').title = label;
    $('meta[name="theme-color"]').content = getComputedStyle(document.documentElement).getPropertyValue('--bg').trim();
  }

  /* ---------- Start ---------- */

  // Tipp neben das mobile Modulfenster schließt nur das Fenster und löst darunter nichts aus.
  document.addEventListener('click', (e) => {
    if (!isNarrow() || !$('#detail').classList.contains('open') || $('#detail').contains(e.target)) return;
    e.preventDefault();
    e.stopPropagation();
    actions.closeDetail();
  }, true);

  document.addEventListener('click', (e) => {
    const target = e.target.closest('[data-action]');
    if (target) actions[target.dataset.action](target, e);
    else if (e.target.matches('dialog')) e.target.close(); // Klick auf den Hintergrund
    if (!e.target.closest('#island')) closeIsland();
    // Link auf den aktuellen Hash löst kein hashchange aus.
    const anchor = e.target.closest('a[href^="#"]');
    if (anchor && !e.defaultPrevented && anchor.getAttribute('href') === location.hash) { e.preventDefault(); route(); }
  });


  document.addEventListener('submit', (e) => {
    e.preventDefault();
    if (e.target.id === 'authForm') submitAuth(e.target);
    else forms[e.target.dataset.form]?.(e.target);
  });

  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
      closeIsland();
      if ($('#detail').classList.contains('open')) actions.closeDetail();
    }
    const tab = e.target.closest('[role="tab"]');
    const step = { ArrowLeft: -1, ArrowUp: -1, ArrowRight: 1, ArrowDown: 1 }[e.key];
    if (!tab || !step) return;
    e.preventDefault();
    const tabs = $$('[role="tab"]', tab.closest('[role="tablist"]'));
    const next = tabs[(tabs.indexOf(tab) + step + tabs.length) % tabs.length];
    next.focus();
    next.click();
  });

  $('#detail')?.addEventListener('pointerenter', () => clearTimeout(hoverTimer));
  // Verlässt der Tastaturfokus das mobile Fenster, schließt es sich, statt den Fokus zu verdecken.
  $('#detail')?.addEventListener('focusout', (e) => {
    if (e.relatedTarget && !e.currentTarget.contains(e.relatedTarget)) e.currentTarget.classList.remove('open');
  });
  $('#dRange')?.addEventListener('input', (e) => {
    rangeValues[selected] = e.target.value;
    $('#dStage').style.setProperty('--i', e.target.value / 100);
  });
  $('#dActive')?.addEventListener('change', (e) => {
    const next = activeModules().filter((id) => id !== selected);
    if (e.target.checked) next.push(selected);
    if (account()) { account().modules = next; save(); } else guestModules = next;
    $(`.module[data-id="${selected}"]`)?.toggleAttribute('data-on', e.target.checked); // Schalter in der Liste wie im Spielmenü
    toast(t(e.target.checked ? 'fx.on' : 'fx.off'));
  });

  $('#auth').addEventListener('close', () => (pending = null));
  addEventListener('hashchange', route);
  addEventListener('scroll', () => $('#island').classList.toggle('compact', scrollY > 120), { passive: true });
  // Anderer Tab hat Daten geändert: neu laden, damit nichts überschrieben wird.
  addEventListener('storage', (e) => { if (e.key === STORE && !server) { state = load(); refresh(); route(); } });
  setInterval(() => { if (!$('#cabinet').hidden && account()) renderStatus(); }, 60e3);

  intro(); // zuerst: ein Fehler weiter unten darf das Intro nie stehen lassen
  const startHash = location.hash; // vor dem ersten route(): das ersetzt #konto, solange niemand angemeldet ist
  $('#year').textContent = new Date().getFullYear();
  if ($('#scCosmetics')) $('#scCosmetics').textContent = SHOP.length;
  applyLanguage(recall('wv-lang') ?? 'en');
  route();
  if (observer) {
    $$('[data-split]').forEach((el) => observer.observe(el));
    $$('.slider, #showcase, .module-grid, .wardrobe, .shop-grid, .clientmenu, .cards, .accordion, .contact, .pricing, .bento > li, .feel-shot, .band-in, .score-tiles, .score-bars, .final-in').forEach((el) => observer.observe(el));
  } else {
    $$('[data-split]').forEach((el) => el.classList.add('play'));
  }
  if ($('#space')) window.WSaturn.start($('#space'));
  story();
  film();
  snow();
  const hud = $('#featHud');
  if (hud) hud.innerHTML = ['watermark', 'fps', 'keys', 'targethud'].map((id) => `<div class="x-hud-i">${previews[id]()}</div>`).join('');
  window.WVoxel.start();

  /* Server suchen; ohne Antwort bleibt alles wie in der Demo */
  const paid = new URLSearchParams(location.search).get('paid');
  // auch auf GitHub Pages: dort steht der Server in wv-api, Konten sind dieselben wie in Launcher und Mod
  // kostenloser Server schläft und braucht bis zu einer Minute: auf Pages ein paar Mal nachfragen
  const findServer = async () => {
    for (let i = 0; i < (STATIC ? 5 : 1); i++) {
      const health = await api.detect();
      if (health) return health;
      await new Promise((done) => setTimeout(done, 12000));
    }
    return null;
  };
  findServer().then(async (health) => {
    if (!health) return;
    server = health;
    // Texte, die nur für die Demo im Browser stimmen, durch die Server-Fassung ersetzen
    for (const key of Object.keys(I18N.DICT)) {
      const plain = key.startsWith('srv.') ? key.slice(4) : null;
      if (plain && (health.payments === 'stripe' || !['support.3.a', 'pricing.note'].includes(plain))) I18N.DICT[plain] = I18N.DICT[key];
    }
    if (health.payments === 'beta') I18N.DICT['pricing.note'] = I18N.DICT['beta.note'];
    state = sanitize(null);
    applyLanguage(I18N.lang);
    if (api.signedIn()) {
      try {
        applyMe(await api.me());
        if (startHash.startsWith('#konto')) location.hash = startHash;
      } catch (error) {
        toast(errorText(error));
      }
    }
    refresh();
    route();
    if (paid === '1') {
      toast(t('order.processing'));
      setTimeout(() => remote(() => api.me()), 4000); // die Gutschrift kommt kurz nach der Zahlung
    }
  });
})();
