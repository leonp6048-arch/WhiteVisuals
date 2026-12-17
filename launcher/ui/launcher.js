(function () {
  'use strict';
  const { COSMETICS, shopItem } = window.WV;
  const I18N = window.I18N;
  const { t, money } = I18N;
  const api = window.launcher;
  const $ = (sel, el = document) => el.querySelector(sel);
  const $$ = (sel, el = document) => [...el.querySelectorAll(sel)];
  const esc = (v) => String(v).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);

  let data; // Stand aus dem Hauptprozess
  let trial = {}; // angeprobte Shop-Stücke, werden nicht gespeichert
  let message = null; // letzte Meldung unter dem Start-Knopf
  let busy = false;

  let toastTimer;
  function toast(text) {
    const el = $('#toast');
    el.hidden = false;
    el.textContent = text;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => (el.hidden = true), 3500);
  }

  const calm = window.matchMedia('(prefers-reduced-motion: reduce)');

  async function save(patch) {
    data = await api.save(patch);
    render();
  }

  /* Die helle Fläche gleitet zum gewählten Reiter */
  function moveIndicator() {
    const tab = $('#tabs [aria-selected="true"]');
    if (!tab) return;
    $('#indicator').style.width = `${tab.offsetWidth}px`;
    $('#indicator').style.height = `${tab.offsetHeight}px`;
    $('#indicator').style.translate = `${tab.offsetLeft}px ${tab.offsetTop}px`;
  }

  function showPage(id) {
    document.body.dataset.page = id;
    $$('.page').forEach((page) => (page.hidden = page.id !== id));
    $$('#tabs [role="tab"]').forEach((tab) => {
      const on = tab.dataset.page === id;
      tab.setAttribute('aria-selected', on);
      tab.tabIndex = on ? 0 : -1;
    });
    moveIndicator();
  }

  /* Hintergrund des Start-Reiters: Saturn (gezeichnet) oder eine Landschaft aus dem Spiel; die alte blendet in die neue über */
  const SCENES = {
    saturn: '<circle cx="12" cy="12" r="4.6"/><path d="M7.6 13.6C4.4 15.4 2.4 17.1 3 18c.8 1.2 5.8-.6 11-4s8.5-7.2 7.7-8.4c-.6-.9-3.2-.2-6.6 1.5"/>',
    spring: '<circle cx="12" cy="12" r="2"/><path d="M12 10c-3-2.5-2.5-6 0-6s3 3.5 0 6M13.9 11.4c1.4-3.7 4.9-3.9 5.6-1.5s-2.4 3.9-5.6 1.5M13.2 13.6c3.9.2 5.2 3.5 3.2 5s-4.4-1.2-3.2-5M10.8 13.6c1.2 3.8-1.2 6.5-3.2 5s-.7-4.8 3.2-5M10.1 11.4c-3.2 2.4-6.3.9-5.6-1.5s4.2-2.2 5.6 1.5"/>',
    summer: '<circle cx="12" cy="12" r="4"/><path d="M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6L7 7M17 17l1.4 1.4M18.4 5.6L17 7M7 17l-1.4 1.4"/>',
    autumn: '<path d="M20 4C11 4 5 7 5 13a6 6 0 0 0 6 6c6 0 9-6 9-15zM4 21l9-10"/>',
    winter: '<path d="M12 3v18M4.2 7.5l15.6 9M19.8 7.5l-15.6 9M9.5 4.5L12 7l2.5-2.5M9.5 19.5L12 17l2.5 2.5"/>',
    aurora: '<path d="M3 17c3-3 6 2 9-1s6 2 9-1M5 12V7M9 13V4M13 11V6M17 12V4M20 10V7"/>',
  };
  let sceneShown = null;
  function showScene(scene) {
    if (scene === sceneShown) return;
    sceneShown = scene;
    const [front, back] = $('#sceneA').classList.contains('on') ? [$('#sceneA'), $('#sceneB')] : [$('#sceneB'), $('#sceneA')];
    const space = $('#space');
    space.classList.toggle('on', scene === 'saturn');
    if (scene === 'saturn') {
      if (!space.dataset.renderer) window.WSaturnGL.start(space);
      front.classList.toggle('on', false);
    } else {
      back.onload = () => { if (sceneShown === scene) { back.classList.add('on'); front.classList.toggle('on', false); } };
      back.src = `scenes/${scene}.jpg`;
    }
    window.WWeather.start($('#weather'), scene);
  }

  function renderScenes() {
    const { scene } = data.settings;
    if ($('#scenes').childElementCount === 0) $('#scenes').innerHTML = Object.entries(SCENES).map(([id, shape]) => `<button type="button" data-scene="${id}"><svg viewBox="0 0 24 24" aria-hidden="true">${shape}</svg></button>`).join('');
    $$('#scenes button').forEach((b) => { b.setAttribute('aria-pressed', b.dataset.scene === scene); b.setAttribute('aria-label', t(`l.scene.${b.dataset.scene}`)); });
    showScene(scene);
  }

  const signedIn = () => data.account.state === 'in' || data.account.state === 'checking' || data.account.state === 'offline';
  const owns = (id) => !shopItem(id) || data.account.beta || (data.account.me?.owned || []).includes(id);

  function renderHome() {
    const ready = data.launcherFound && data.modReady && data.account.mayPlay;
    const offlineName = $('#offlineUsername');
    if (document.activeElement !== offlineName) offlineName.value = data.offlineUsername || '';
    offlineName.disabled = busy;
    $('#version').textContent = t('l.edition', { v: data.modVersion });
    $('#appVersion').textContent = data.appVersion;
    $('#versions').innerHTML = data.versions.map((v) => `<button type="button" data-version="${v.id}" aria-pressed="${v.id === data.modMc}"${busy || !v.ready ? ' disabled' : ''}><b>${v.id}</b><i>${t(`l.edition.${v.edition}`)}</i><small>${t(`l.edition.${v.edition}Text`)}</small></button>`).join('');
    renderScenes();
    $('#play').disabled = busy || !ready;
    $('#play').classList.toggle('busy', busy);
    $('#playText').textContent = t(busy ? 'l.starting' : 'l.play');
    const text = message ? t(message) : data.account.state === 'checking' ? t('l.acc.checking') : !data.account.mayPlay ? t(data.account.me ? 'l.err.noPlan' : 'l.err.signedOut') : !data.launcherFound ? t('l.err.noLauncher') : !data.modReady ? t('l.err.noBundle') : t('l.ready');
    const status = $('#status');
    if (status.textContent !== text) {
      status.textContent = text;
      // Neuer Text blendet sich ein
      status.getAnimations().forEach((a) => a.cancel());
      if (!calm.matches) status.animate([{ opacity: 0, translate: '0 8px' }, { opacity: 1, translate: '0 0' }], { duration: 350, easing: 'ease-out' });
    }
    $('#folders').innerHTML = ['game', 'mods', 'resourcepacks', 'screenshots', 'logs'].map((id) => `<button type="button" class="btn btn-sm" data-folder="${id}">${t(`l.folder.${id}`)}</button>`).join('');
  }

  const look = () => ({ ...data.settings.look, ...trial });

  function renderCosmetics() {
    const current = look();
    $('#viewer').setAttribute('aria-label', t('cos.viewer'));
    $('#viewer canvas').look = { ...current };
    $('#slots').innerHTML = Object.entries(COSMETICS).filter(([slot]) => slot !== 'frame').map(([slot, ids]) => `<fieldset><legend>${t(`slot.${slot}`)}</legend><div class="options">${ids.map((id) =>
      `<button type="button" class="btn btn-sm${owns(id) ? ' owned' : ''}" data-slot="${slot}" data-id="${id}" aria-pressed="${current[slot] === id}">${t(`item.${id}`)}${shopItem(id) ? `<small>${owns(id) ? t('l.owned') : money(50)}</small>` : ''}</button>`).join('')}</div></fieldset>`).join('');
  }

  const ACCENTS = { ice: '#8fc4ff', peach: '#ffb48a', amber: '#ffc46b', ember: '#ff8a6b', sakura: '#ff9ccf', mint: '#7ee0b0', cyan: '#79dcff', violet: '#b49cff', mono: '#e6e8ee' };
  const SCENE_ACCENT = { saturn: 'violet', spring: 'sakura', summer: 'amber', autumn: 'ember', winter: 'ice', aurora: 'cyan' };

  function renderSettings() {
    const { settings, maxRam } = data;
    $('#ram').max = maxRam;
    $('#ram').value = settings.ram;
    $('#ramValue').textContent = t('l.memoryValue', { n: settings.ram });
    $('#gameDir').textContent = settings.gameDir;
    $$('#langs button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === settings.lang));
    $$('#themes button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === settings.theme));
    if ($('#accents').childElementCount === 0) $('#accents').innerHTML = ['auto', ...Object.keys(ACCENTS)].map((id) => `<button type="button" data-id="${id}" style="--swatch:${ACCENTS[id] || 'conic-gradient(#ffb48a, #ffc46b, #7ee0b0, #79dcff, #b49cff, #ff9ccf, #ffb48a)'}"></button>`).join('');
    $$('#accents button').forEach((b) => { b.setAttribute('aria-pressed', b.dataset.id === settings.accent); b.setAttribute('aria-label', t(`l.accent.${b.dataset.id}`)); b.title = t(`l.accent.${b.dataset.id}`); });
    $$('#styles button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === settings.style));
    $$('#shaders button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === (settings.shaders ? 'on' : 'off')));
    $$('#shaders button').forEach((b) => (b.disabled = settings.variant === 'noshaders'));
    $$('#variants button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === settings.variant));
    const { updates } = data;
    $('#updateText').textContent = `${t('l.versions', { app: data.appVersion, mod: data.modVersion })} · ${t(`l.update.${updates.state}`, { v: updates.launcher ?? '' })}`;
    $('#checkUpdates').disabled = updates.state === 'off' || updates.state === 'checking';
    $('#installUpdate').hidden = updates.state !== 'ready';
    $('#sendReport').disabled = !data.canSend;
  }

  let friends = null; // letzter Stand der Freundesliste
  function renderAccount() {
    const { me, beta } = data.account;
    $('#gate').hidden = signedIn() || !data.account.required; // Konten pausiert: kein Anmeldefenster
    if (!me) return;
    const status = window.WV.planStatus(me.plan, Date.now());
    $('#accName').textContent = me.name;
    $('#accMail').textContent = me.email;
    $('#accPlan').textContent = beta ? t('l.acc.beta') : status.lifetime ? t('l.acc.lifetime') : status.active ? t('l.acc.days', { n: status.days }) : t('l.acc.noPlan');
    $('#mcAccounts').innerHTML = me.players.length ? me.players.map((p) => `<li><span>${esc(p.name)}</span><button type="button" class="btn btn-sm" data-unlink="${esc(p.uuid)}">${t('l.acc.unlink')}</button></li>`).join('')
      : `<li><span>${t('l.acc.noMinecraft')}</span></li>`;
    const pending = data.ms.pending;
    $('#msCode').hidden = !pending;
    if (pending) $('#msUserCode').textContent = pending.userCode;
    $('#msLink').disabled = !data.ms.setUp || Boolean(pending);
    $('#msHint').textContent = t(data.ms.setUp ? 'l.acc.msHint' : 'l.acc.msNotSetUp');
    $('#friends').innerHTML = !friends ? `<p class="hint">${t('l.acc.friendsLoading')}</p>` : friends.error ? `<p class="hint">${t('l.acc.friendsOffline')}</p>`
      : !friends.players.length ? `<p class="hint">${t('l.acc.friendsNoPlayer')}</p>`
      : friends.players.map((p) => `<h4>${esc(p.name)}</h4>${p.friends.length ? p.friends.map((f) => `<div class="friend"><span><i class="dot${f.online ? ' on' : ''}"></i>${esc(f.name)}</span><span class="hint">${t(f.state === 'accepted' ? (f.online ? (f.server ? 'l.acc.onServer' : 'l.acc.online') : 'l.acc.offline') : `l.acc.${f.state}`, { server: esc(f.server || '') })}</span></div>`).join('') : `<p class="hint">${t('l.acc.noFriends')}</p>`}`).join('');
  }

  async function loadFriends() {
    if (data.account.state !== 'in') return;
    friends = await api.friends();
    renderAccount();
  }

  function render() {
    const { settings } = data;
    document.documentElement.lang = I18N.set(settings.lang);
    document.documentElement.dataset.theme = settings.theme;
    document.documentElement.dataset.style = settings.style;
    // Akzent: fest gewählt oder passend zum Hintergrund (Frühling warm, Winter eisblau …)
    document.documentElement.style.setProperty('--accent', ACCENTS[settings.accent === 'auto' ? SCENE_ACCENT[settings.scene] || 'ice' : settings.accent]);
    $$('[data-i18n]').forEach((el) => (el.textContent = t(el.dataset.i18n)));
    $$('[data-i18n-aria]').forEach((el) => el.setAttribute('aria-label', t(el.dataset.i18nAria)));
    // Neu zeichnen darf den Tastaturfokus nicht verlieren
    const focused = document.activeElement?.closest('button[data-slot]');
    const key = focused && Object.entries(focused.dataset).map(([k, v]) => `[data-${k}="${v}"]`).join('');
    renderHome();
    renderCosmetics();
    renderSettings();
    renderAccount();
    moveIndicator(); // Reiterbreiten ändern sich mit der Sprache
    if (key) $(`button${key}`)?.focus({ preventScroll: true });
  }

  const pause = (ms) => new Promise((resolve) => setTimeout(resolve, calm.matches ? 0 : ms));

  function showProgress(percent) {
    $('#progress').hidden = false;
    $('#progress').setAttribute('aria-valuenow', percent);
    $('#progressBar').style.width = `${percent}%`;
    $('#progressText').textContent = `${percent} %`;
  }

  async function play() {
    const username = $('#offlineUsername').value.trim();
    if (!/^[A-Za-z0-9_]{3,16}$/.test(username)) { toast(t('l.err.badName')); return; }
    data = await api.save({ offlineUsername: username });
    busy = true;
    message = null;
    $('#steps').hidden = true;
    showProgress(0);
    renderHome();
    const result = await api.play();
    if (result.ok) {
      // Alle Schritte sind erledigt; sie werden nacheinander abgehakt
      const steps = $$('#steps li');
      steps.forEach((li) => li.classList.remove('done'));
      $('#steps').hidden = false;
      for (const li of steps) { await pause(320); li.classList.add('done'); }
    }
    busy = false;
    $('#progress').hidden = true;
    message = result.ok ? 'l.started' : `l.err.${result.error}`;
    data = await api.state();
    renderHome();
  }

  document.addEventListener('click', async (e) => {
    const button = e.target.closest('button');
    if (!button || button.disabled) return;
    const { page, window: action, folder, slot, id, scene, version } = button.dataset;
    if (page) { showPage(page); if (page === 'account') loadFriends(); }
    else if (action) api.window(action);
    else if (scene) await save({ scene });
    else if (version) { message = null; await save({ version }); }
    else if (folder) { const result = await api.open(folder); if (result.error) toast(t(`l.err.${result.error}`)); }
    else if (slot) {
      delete trial[slot];
      if (['wings', 'cape', 'back'].includes(slot)) $('#viewer canvas').angle = 2.75;
      else if (['hat', 'emote', 'mood', 'item'].includes(slot)) $('#viewer canvas').angle = 0.5;
      // Tanz und Emotion schließen sich gegenseitig aus
      const other = { emote: 'mood', mood: 'emote' }[slot];
      if (other && id !== 'none') trial[other] = 'none';
      if (!owns(id)) { trial[slot] = id; render(); toast(t('l.tryOn')); }
      else await save({ look: { ...data.settings.look, [slot]: id } });
    } else if (button.id === 'play') await play();
    else if (button.id === 'gateRegister') api.website('#konto');
    else if (button.id === 'openAccount') api.website('#konto');
    else if (button.id === 'logout') { data = await api.logout(); friends = null; render(); }
    else if (button.id === 'reloadFriends') { friends = null; renderAccount(); await loadFriends(); }
    else if (button.dataset.unlink) { const r = await api.unlink(button.dataset.unlink); if (r.error) toast(t(`l.err.${r.error}`)); else { data = r; render(); } }
    else if (button.id === 'msLink') { const r = await api.msStart(); if (r.error) toast(t(`l.err.${r.error}`)); data = await api.state(); render(); }
    else if (button.id === 'msCancel') { data = await api.msCancel(); render(); }
    else if (button.id === 'msCopy') { navigator.clipboard.writeText($('#msUserCode').textContent); toast(t('l.acc.copied')); }
    else if (button.id === 'chooseDir') { data = await api.chooseDir(); message = null; render(); }
    else if (button.closest('#langs')) await save({ lang: id });
    else if (button.closest('#themes')) await save({ theme: id });
    else if (button.closest('#accents')) await save({ accent: id });
    else if (button.closest('#styles')) await save({ style: id });
    else if (button.closest('#shaders')) await save({ shaders: id === 'on' });
    else if (button.closest('#variants')) await save({ variant: id });
    else if (button.id === 'checkUpdates') { data = await api.checkUpdates(); render(); }
    else if (button.id === 'installUpdate') { const r = await api.installUpdate(); if (r.error) toast(t('l.err.update')); }
    else if (button.id === 'exportReport') { const r = await api.exportReport(); if (!r.canceled) toast(t(r.ok ? 'l.reportSaved' : 'l.err.write')); }
    else if (button.id === 'sendReport') {
      const r = await api.sendReport();
      if (!r.canceled) toast(r.id ? t('l.reportSent', { id: r.id }) : t(r.error === 'rate' ? 'l.err.reportRate' : 'l.err.report'));
    }
  });

  $('#loginForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const form = e.target;
    const login = form.elements.login.value.trim();
    const password = form.elements.password.value;
    if (!login || !password) { $('#gateError').textContent = t('l.gate.missing'); $('#gateError').hidden = false; return; }
    $('#gateSubmit').disabled = true;
    $('#gateSubmit').textContent = t('l.gate.wait');
    const result = await api.login(login, password);
    $('#gateSubmit').disabled = false;
    $('#gateSubmit').textContent = t('l.gate.submit');
    if (result.error) { $('#gateError').textContent = t(`l.err.${result.error}`); $('#gateError').hidden = false; return; }
    form.reset();
    $('#gateError').hidden = true;
    data = await api.state();
    render();
  });

  $('#ram').addEventListener('input', (e) => ($('#ramValue').textContent = t('l.memoryValue', { n: e.target.value })));
  $('#ram').addEventListener('change', (e) => save({ ram: Number(e.target.value) }));
  $('#offlineUsername').addEventListener('change', async (e) => {
    const username = e.target.value.trim();
    if (!/^[A-Za-z0-9_]{3,16}$/.test(username)) { toast(t('l.err.badName')); return; }
    data = await api.save({ offlineUsername: username });
    render();
  });

  $('#tabs').addEventListener('keydown', (e) => {
    const step = { ArrowUp: -1, ArrowDown: 1 }[e.key];
    if (!step) return;
    e.preventDefault();
    const tabs = $$('#tabs [role="tab"]');
    const next = tabs[(tabs.indexOf(document.activeElement) + step + tabs.length) % tabs.length];
    next.focus();
    showPage(next.dataset.page);
  });

  /* Figur drehen */
  const viewer = $('#viewer');
  const figure = $('canvas', viewer);
  figure.angle = 0.5;
  let from = null;
  viewer.addEventListener('pointerdown', (e) => { from = e.clientX; viewer.setPointerCapture(e.pointerId); });
  viewer.addEventListener('pointermove', (e) => { if (from !== null) { figure.angle += (e.clientX - from) * 0.012; from = e.clientX; } });
  for (const type of ['pointerup', 'pointercancel']) viewer.addEventListener(type, () => (from = null));
  viewer.addEventListener('keydown', (e) => {
    const step = { ArrowLeft: -0.26, ArrowRight: 0.26 }[e.key];
    if (step) { e.preventDefault(); figure.angle += step; }
  });

  window.addEventListener('resize', moveIndicator);

  (async () => {
    data = await api.state();
    showPage('home');
    render();
    api.onChange(async () => { data = await api.state(); render(); });
    api.onProgress(showProgress);
    api.onMsResult(async (result) => { toast(result.ok ? t('l.acc.msDone') : t(`l.err.${result.error}`)); data = await api.state(); render(); });
    window.WVoxel.start();
    await document.fonts.ready;
    moveIndicator();
    // Startanimation (A, dann der Name) zu Ende zeigen, mindestens 2,7 s nach dem Laden der Seite
    await pause(matchMedia('(prefers-reduced-motion: reduce)').matches ? 300 : Math.max(400, 2700 - performance.now()));
    $('#boot').classList.add('gone');
  })();
})();
