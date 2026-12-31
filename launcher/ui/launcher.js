(function () {
  'use strict';
  const { COSMETICS, shopItem } = window.WV;
  const I18N = window.I18N;
  const { t, money } = I18N;
  const api = window.launcher;
  const $ = (sel, el = document) => el.querySelector(sel);
  const $$ = (sel, el = document) => [...el.querySelectorAll(sel)];
  const esc = (v) => String(v).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);

  // Startbild gleich in der zuletzt gewählten Farbe; die Einstellungen kommen erst danach aus dem Hauptprozess
  document.documentElement.dataset.theme = localStorage.getItem('theme') === 'dark' ? 'dark' : 'light';

  let data; // Stand aus dem Hauptprozess
  let trial = {}; // angeprobte Shop-Stücke, werden nicht gespeichert
  let message = null; // letzte Meldung unter dem Start-Knopf
  let busy = false;

  const figure = $('#viewer canvas'), FRONT = 0.45;
  figure.angle = FRONT;
  /* Die Figur trägt den Skin aus dem Profil, ohne eigenen Steve aus dem installierten Minecraft, davor einen selbst gemalten */
  let dressed = null;
  async function dress({ skin, slim }) {
    if (!skin) [skin, slim] = [data.steve, false];
    const key = `${slim}${skin}`;
    if (key === dressed) return;
    dressed = key;
    const image = new Image();
    if (skin) {
      image.src = skin;
      try { await image.decode(); } catch { skin = null; }
      if (key !== dressed) return; // inzwischen ein anderer Skin gewählt
    }
    window.WVoxel.setSkin(skin ? image : window.WVoxel.core.paintSkin('steve'), Boolean(skin && slim));
  }

  // Dieselbe Grafik wie im Startbild, mit eigenen ids; das Schreiben beginnt mit jedem Öffnen des Start-Reiters neu
  $('#homeMark').innerHTML = $('.boot-mark').innerHTML.replace(/wm-(m\d|letters)/g, 'home-wm-$1');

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

  function showPage(id) {
    document.body.dataset.page = id;
    if (id !== 'cosmetics') figure.angle = FRONT;
    $$('.page').forEach((page) => (page.hidden = page.id !== id));
    $$('#tabs [role="tab"]').forEach((tab) => {
      const on = tab.dataset.page === id;
      tab.setAttribute('aria-selected', on);
      tab.tabIndex = on ? 0 : -1;
    });
  }

  const signedIn = () => data.account.state === 'in' || data.account.state === 'checking' || data.account.state === 'offline';
  const owns = (id) => !shopItem(id) || data.account.beta || (data.account.me?.owned || []).includes(id);

  function renderHome() {
    const ready = data.launcherFound && data.modReady && data.account.mayPlay;
    const offlineName = $('#offlineUsername');
    if (document.activeElement !== offlineName) offlineName.value = data.offlineUsername || '';
    offlineName.disabled = busy;
    $('#versions').innerHTML = data.versions.map((v) => `<button type="button" data-version="${v.id}" title="${t(`l.edition.${v.edition}Text`)}" aria-pressed="${v.id === data.modMc}"${busy || !v.ready ? ' disabled' : ''}>${v.id}</button>`).join('');
    $('#play').disabled = busy || !ready;
    $('#playText').textContent = t(busy ? 'l.starting' : 'l.play');
    const text = busy ? t('l.starting') : message ? t(message) : data.account.state === 'checking' ? t('l.acc.checking') : !data.account.mayPlay ? t(data.account.me ? 'l.err.noPlan' : 'l.err.signedOut') : !data.launcherFound ? t('l.err.noLauncher') : !data.modReady ? t('l.err.noBundle') : t('l.ready');
    $('#activeVersion').textContent = 'Minecraft ' + data.modMc;
    $('#edition').title = t(`l.edition.${data.versions.find((v) => v.id === data.modMc)?.edition || 'lite'}Text`);
    $('#appBuild').textContent = 'Client ' + data.appVersion;
    const status = $('#status');
    status.dataset.state = busy ? 'working' : message && message !== 'l.started' ? 'error' : ready ? 'ready' : 'idle';
    if (status.textContent !== text) {
      status.textContent = status.title = text;
      status.classList.toggle('long', text.length > 60);
      // Neuer Text blendet sich ein
      status.getAnimations().forEach((a) => a.cancel());
      if (!calm.matches) status.animate([{ opacity: 0, translate: '0 8px' }, { opacity: 1, translate: '0 0' }], { duration: 350, easing: 'ease-out' });
    }
    $('#folders').innerHTML = ['game', 'mods', 'resourcepacks', 'screenshots', 'logs'].map((id) => `<button type="button" class="link" data-folder="${id}">${t(`l.folder.${id}`)}</button>`).join('');
  }

  const look = () => ({ ...data.settings.look, ...trial });
  let cat = 'wings'; // gezeigte Abteilung unter „Aussehen“

  function renderCosmetics() {
    const current = look();
    $('#viewer').setAttribute('aria-label', t('cos.viewer'));
    figure.look = { ...current };
    $('#cats').innerHTML = Object.keys(COSMETICS).filter((slot) => slot !== 'frame').map((slot) => `<button type="button" data-cat="${slot}" aria-pressed="${slot === cat}"><b>${t(`slot.${slot}`)}</b><small>${t(`item.${current[slot]}`)}</small></button>`).join('');
    $('#slots').setAttribute('aria-label', t(`slot.${cat}`));
    $('#slots').innerHTML = COSMETICS[cat].map((id) => `<button type="button" data-slot="${cat}" data-id="${id}" aria-pressed="${current[cat] === id}"><span>${t(`item.${id}`)}</span>${owns(id) ? '' : `<small>${money(50)}</small>`}</button>`).join('');
  }

  /* Rückenstücke von hinten zeigen, alles andere von vorn */
  function turnTo(slot) { figure.angle = ['wings', 'cape', 'elytra', 'back'].includes(slot) ? 2.75 : FRONT; }

  function renderSettings() {
    const { settings, maxRam } = data;
    $('#ram').max = maxRam;
    $('#ram').value = settings.ram;
    $('#ramValue').textContent = t('l.memoryValue', { n: settings.ram });
    $('#memory').title = t('l.memoryHint');
    $('#ramMin').textContent = t('l.memoryValue', { n: $('#ram').min });
    $('#ramMax').textContent = t('l.memoryValue', { n: maxRam });
    $('#ramMin').nextElementSibling.hidden = maxRam < 4;
    $('#gameDir').textContent = settings.gameDir;
    $$('#langs button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === settings.lang));
    $$('#themes button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === settings.theme));
    $('#themeSwap').title = `${t('l.theme')}: ${t(settings.theme === 'light' ? 'l.dark' : 'l.light')}`; // wohin der Knopf wechselt
    $('#themeSwap').setAttribute('aria-label', $('#themeSwap').title);
    $$('#shaders button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === (settings.shaders ? 'on' : 'off')));
    $$('#shaders button').forEach((b) => (b.disabled = settings.variant === 'noshaders'));
    $$('#variants button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === settings.variant));
    const { updates } = data;
    $('#updateText').textContent = `${t('l.versions', { app: data.appVersion, mod: data.modVersion })} · ${t(`l.update.${updates.state}`, { v: updates.launcher ?? '' })}`;
    $('#checkUpdates').disabled = updates.state === 'off' || updates.state === 'checking';
    $('#installUpdate').hidden = updates.state !== 'ready';
    $('#sendReport').disabled = !data.canSend;
  }

  /* Rundes Bild: eigenes, sonst der Kopf des Skins, sonst der erste Buchstabe */
  function drawFace(canvas, src, head) {
    const g = canvas.getContext('2d');
    if (!src) {
      const css = getComputedStyle(document.documentElement);
      g.fillStyle = css.getPropertyValue('--aurora');
      g.fillRect(0, 0, 256, 256);
      g.fillStyle = css.getPropertyValue('--ink');
      g.font = '700 132px Manrope, sans-serif';
      g.textAlign = 'center';
      g.textBaseline = 'middle';
      g.fillText((data.account.me?.name || data.offlineUsername || 'A')[0].toUpperCase(), 128, 138);
      return;
    }
    const image = new Image();
    image.onload = () => {
      if (canvas.dataset.src !== src) return; // inzwischen ein anderes Bild gewählt
      g.clearRect(0, 0, 256, 256);
      g.imageSmoothingEnabled = !head;
      if (head) { g.drawImage(image, 8, 8, 8, 8, 0, 0, 256, 256); g.drawImage(image, 40, 8, 8, 8, 0, 0, 256, 256); } else g.drawImage(image, 0, 0, 256, 256);
    };
    image.src = src;
  }

  function renderProfile() {
    dress(data.profile);
    const { avatar, banner, skin, slim } = data.profile, face = $('#profileFace');
    face.dataset.src = avatar || skin || '';
    drawFace(face, avatar || skin, !avatar);
    $('#profileBanner').style.backgroundImage = banner ? `url("${banner}")` : '';
    $$('[data-profile="remove"]').forEach((b) => (b.hidden = !data.profile[b.dataset.what]));
    $('#skinModel').hidden = !skin;
    $$('#skinModel button').forEach((b) => b.setAttribute('aria-pressed', (b.dataset.what === 'slim') === slim));
  }

  function renderAccount() {
    const { me, beta } = data.account;
    renderProfile();
    $('#accRows').hidden = $('#accMail').hidden = $('#accPlan').hidden = !me; // Bild, Banner und Skin gehen auch ohne Konto
    $('#accName').textContent = me ? me.name : data.offlineUsername;
    if (!me) return;
    const status = window.WV.planStatus(me.plan, Date.now());
    $('#accMail').textContent = me.email || '';
    $('#accPlan').textContent = beta ? t('l.acc.beta') : status.lifetime ? t('l.acc.lifetime') : status.active ? t('l.acc.days', { n: status.days }) : t('l.acc.noPlan');
    $('#msPanel').hidden = !data.ms.setUp;
    $('#mcAccounts').innerHTML = me.players.map((p) => `<li><span>${esc(p.name)}</span><button type="button" class="link" data-unlink="${esc(p.uuid)}">${t('l.acc.unlink')}</button></li>`).join('');
    const pending = data.ms.pending;
    $('#msCode').hidden = !pending;
    if (pending) $('#msUserCode').textContent = pending.userCode;
    $('#msLink').disabled = Boolean(pending);
  }

  /* ---------- Freunde ---------- */
  let friends = null; // Liste vom Server, null = noch nicht geladen
  let local = []; // Liste des Spiels, geht auch ohne Konto
  let friendsError = null;
  let signMode = 'register';
  let armed = null; // „Entfernen“ fragt mit dem zweiten Klick nach
  const ICON = { yes: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12.5l4.5 4.5L19 7.5"/></svg>', no: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6.5 6.5l11 11M17.5 6.5l-11 11"/></svg>' };

  function renderSign() {
    const register = signMode === 'register', form = $('#loginForm');
    $$('#signModes button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.mode === signMode));
    $('#signText').textContent = t(register ? 'l.sign.registerText' : 'l.sign.loginText');
    $('#signName').textContent = t(register ? 'l.sign.nick' : 'l.gate.login');
    $('#signTerms').hidden = !register;
    form.elements.password.autocomplete = register ? 'new-password' : 'current-password';
    $('#gateSubmit').textContent = t(register ? 'l.sign.create' : 'l.gate.submit');
    if (register && !form.elements.login.value && data.offlineUsername !== 'WhitePlayer') form.elements.login.value = data.offlineUsername || '';
  }

  const friendRow = (f, detail, actions) => `<li class="friend" data-state="${f.state}"><span class="who${f.online ? ' on' : ''}"><b>${esc(f.name)}</b><small>${detail}</small></span><span class="acts">${actions}</span></li>`;
  const friendAct = (f, act, kind, icon, label) => `<button type="button" class="btn ${kind}" data-friend="${act}" data-uuid="${esc(f.uuid)}" data-name="${esc(f.name)}" aria-label="${esc(`${label}: ${f.name}`)}">${icon}${label}</button>`;

  function renderFriends() {
    const inside = signedIn();
    $('#loginForm').hidden = inside;
    $('#friendSend').textContent = t(inside ? 'l.fr.send' : 'l.fr.add');
    const waiting = inside ? (friends || []).filter((f) => f.state === 'incoming') : [];
    $('#friendBadge').hidden = !waiting.length;
    $('#friendBadge').textContent = waiting.length;
    if (!inside) renderSign();
    const mine = (friends || []).filter((f) => f.state === 'accepted').sort((a, b) => b.online - a.online || a.name.localeCompare(b.name));
    const own = local.filter((l) => !(inside && friends || []).some((f) => f.name.toLowerCase() === l.name.toLowerCase())).map((l) => ({ ...l, uuid: `local:${l.name}`, state: 'local' }));
    const sent = (friends || []).filter((f) => f.state === 'outgoing');
    const block = (key, list, row) => (list.length ? `<section><h3>${t(key)}<i>${list.length}</i></h3><ul>${list.map(row).join('')}</ul></section>` : '');
    const removal = (f) => friendAct(f, armed === f.uuid ? 'remove' : 'arm', armed === f.uuid ? 'btn-no' : 'btn-quiet', '', t(armed === f.uuid ? 'l.fr.sure' : 'l.fr.remove'));
    const empty = !inside ? (own.length ? '' : `<p class="friend-empty"><b>${t('l.fr.empty')}</b>${t('l.fr.emptyLocal')}</p>`) : !friends ? `<p class="friend-empty">${t(friendsError ? `l.err.${friendsError}` : 'l.acc.friendsLoading')}</p>`
      : !friends.length && !own.length ? `<p class="friend-empty"><b>${t('l.fr.empty')}</b>${t('l.fr.emptyText', { name: esc(data.account.me?.name || '') })}</p>` : '';
    const html = empty
      + block('l.fr.incoming', waiting, (f) => friendRow(f, t('l.fr.wants'), friendAct(f, 'accept', 'btn-yes', ICON.yes, t('l.fr.accept')) + friendAct(f, 'remove', 'btn-no', ICON.no, t('l.fr.decline'))))
      + block('l.fr.mine', mine, (f) => friendRow(f, !f.online ? t('l.acc.offline') : f.server ? t('l.acc.onServer', { server: esc(f.server) }) : t('l.fr.inGame'), removal(f)))
      + block('l.fr.sent', sent, (f) => friendRow(f, t('l.fr.waiting'), friendAct(f, 'remove', 'btn-quiet', '', t('l.fr.withdraw'))))
      + block('l.fr.local', own, (f) => friendRow(f, f.nick ? esc(f.nick) : t('l.fr.localText'), removal(f)));
    if ($('#friendLists').innerHTML !== html) {
      const { friend, uuid } = document.activeElement?.dataset || {};
      $('#friendLists').innerHTML = html;
      if (friend) $(`[data-friend][data-uuid="${uuid}"]`)?.focus({ preventScroll: true });
    }
  }

  async function loadFriends(action = 'list', value) {
    const result = await api.friends(action, value);
    if (result.local) local = result.local;
    if (!signedIn()) { renderFriends(); return result; }
    friendsError = result.friends ? null : result.error || null;
    if (result.friends) {
      // Neue Anfrage auch melden, wenn gerade eine andere Seite offen ist
      const known = friends;
      friends = result.friends;
      const fresh = known && friends.find((f) => f.state === 'incoming' && !known.some((k) => k.uuid === f.uuid));
      if (fresh) toast(t('l.fr.new', { name: fresh.name }));
    }
    renderFriends();
    return result;
  }

  /* ---------- Werkstatt ---------- */
  const shop = { source: 'modrinth', key: null, hits: null, more: false, error: null, mods: [], pick: null }; // pick: offene Versionsauswahl { id, files }
  const loading = new Set(); // laufende Installationen „Version:Quelle:id“
  const shopKey = () => [shop.source, data.modMc, $('#wsText').value.trim()].join('|');
  const modJob = (id) => `${data.modMc}:${shop.source}:${id}`;

  function modRow(mod) {
    const here = mod.file ? mod : shop.mods.find((m) => m.source === shop.source && m.id === mod.id);
    const name = esc(mod.title), wait = loading.has(modJob(mod.id)), open = !mod.file && shop.pick?.id === mod.id;
    const title = mod.page ? `<button type="button" class="link" data-mod="page" data-value="${esc(mod.page)}">${name}</button>` : `<b>${name}</b>`;
    const facts = mod.file ? esc(mod.file) : `${mod.author ? `${esc(mod.author)} · ` : ''}${t('l.ws.downloads', { n: new Intl.NumberFormat(I18N.lang, { notation: 'compact' }).format(mod.downloads) })}`;
    const act = (kind, value, look, label) => `<button type="button" class="btn ${look}" data-mod="${kind}"${kind === 'versions' ? ` aria-expanded="${open}"` : ''} data-value="${esc(value)}" aria-label="${esc(`${label}: ${mod.title}`)}"${wait ? ' disabled' : ''}>${label}</button>`;
    const pick = !open ? '' : `<div class="mod-pick" role="group" aria-label="${t('l.ws.versions')}">${!shop.pick.files ? `<p>${t('l.acc.friendsLoading')}</p>` : shop.pick.files.map((f, i) => `<button type="button" data-mod="install" data-value="${i}" title="${esc(f.name)}"><b>${f.mc}</b><span>${esc(f.label)}</span></button>`).join('')}</div>`;
    const action = mod.managed ? `<small>${t('l.ws.managed')}</small>` : here ? act('remove', here.file, 'btn-quiet', t('l.ws.remove')) : act('versions', mod.id, 'btn-solid', t(wait ? 'l.ws.installing' : 'l.ws.install'));
    return `<li class="mod"><span class="mod-icon" aria-hidden="true">${esc([...mod.title][0] || '?')}${mod.icon ? `<img src="${esc(mod.icon)}" alt="" loading="lazy">` : ''}</span><div class="mod-text">${title}<span>${facts}</span>${mod.text ? `<p>${esc(mod.text)}</p>` : ''}</div>${action}${pick}</li>`;
  }

  function renderShop() {
    if (document.body.dataset.page !== 'workshop') return;
    if (shop.key !== shopKey()) { loadShop(); return; }
    const local = shop.source === 'installed', rows = local ? shop.mods : shop.hits;
    $$('#wsSources button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.source === shop.source));
    $('#wsSearch').hidden = local;
    $('#wsFolder').hidden = !local;
    $('#wsMore').hidden = local || !shop.more;
    const note = shop.error ? t(`l.err.${shop.error}`) : !rows ? t('l.acc.friendsLoading') : rows.length ? '' : t(local ? 'l.ws.empty' : 'l.ws.none');
    $('#wsNote').hidden = !note;
    $('#wsNote').textContent = note;
    $('#wsList').hidden = !rows?.length;
    const html = (rows || []).map(modRow).join('');
    if (shop.html === html) return;
    const focused = document.activeElement?.closest('#wsList button');
    const at = focused && [...$$('#wsList .mod')].indexOf(focused.closest('.mod'));
    shop.html = html;
    $('#wsList').innerHTML = html;
    // Ein fehlendes Bild lässt den Anfangsbuchstaben stehen
    $$('#wsList img').forEach((img) => img.addEventListener('error', () => img.remove()));
    if (focused) $(`#wsList .mod:nth-child(${at + 1}) > button`)?.focus({ preventScroll: true });
  }

  /* Neue Quelle, Version oder Suche: von vorn; append hängt die nächste Seite an. Veraltete Antworten zählen nicht. */
  async function loadShop(append = false) {
    const key = shopKey();
    if (!append) Object.assign(shop, { key, hits: null, more: false, error: null, pick: null });
    renderShop();
    const [local, found] = await Promise.all([api.mods('installed'),
      shop.source === 'installed' ? {} : api.mods('search', { source: shop.source, text: $('#wsText').value, offset: append ? shop.hits.length : 0 })]);
    if (shop.key !== key || key !== shopKey()) return renderShop();
    shop.mods = local.mods || [];
    if (found.error && append) toast(t(`l.err.${found.error}`));
    else if (found.error) Object.assign(shop, { error: found.error, hits: [] });
    else if (found.hits) {
      const old = append ? shop.hits : [];
      Object.assign(shop, { hits: [...old, ...found.hits.filter((h) => !old.some((o) => o.id === h.id))], more: found.more });
    }
    renderShop();
  }

  /* Auswahl der Fassung: jede Zeile = Minecraft-Version und Mod-Version; nochmal klicken schließt */
  async function pickVersion(id) {
    if (shop.pick?.id === id) { shop.pick = null; renderShop(); return; }
    const pick = shop.pick = { id, files: null };
    renderShop();
    const result = await api.mods('versions', { source: shop.source, id });
    if (shop.pick !== pick) return;
    if (result.files?.length) pick.files = result.files;
    else { shop.pick = null; toast(t(`l.err.${result.error || 'noModFile'}`)); }
    renderShop();
    $('.mod-pick')?.scrollIntoView({ block: 'nearest' });
  }

  async function modAction(action, value) {
    if (action === 'versions') { await pickVersion(value); return; }
    const chosen = action === 'install' ? { source: shop.source, id: shop.pick.id, mc: shop.pick.files[value].mc, file: shop.pick.files[value].name } : value;
    const job = modJob(chosen?.id);
    if (action === 'install') { shop.pick = null; loading.add(job); renderShop(); }
    const result = await api.mods(action, chosen);
    loading.delete(job);
    if (result.error) toast(t(`l.err.${result.error}`));
    else if (action === 'install') toast(t('l.ws.done', { names: `${result.titles.join(', ')} (${chosen.mc})` }));
    else if (action === 'remove') toast(t('l.ws.removed'));
    if (action === 'install' || action === 'remove') shop.mods = (await api.mods('installed')).mods || [];
    renderShop();
  }

  let typing;
  $('#wsText').addEventListener('input', () => { clearTimeout(typing); typing = setTimeout(renderShop, 350); });

  /* Geöffnet alle 5 s (Änderungen aus dem Spiel), sonst jede Minute; im Hintergrund (Spiel läuft) gar nicht */
  let lastPoll = 0;
  setInterval(() => {
    const open = document.body.dataset.page === 'friends';
    if (document.hidden || !data || !open && !signedIn()) return;
    if (Date.now() - lastPoll < (open ? 5e3 : 60e3)) return;
    lastPoll = Date.now();
    loadFriends();
  }, 1000);

  function render() {
    const { settings } = data;
    document.documentElement.lang = I18N.set(settings.lang);
    document.documentElement.dataset.theme = settings.theme;
    localStorage.setItem('theme', settings.theme);
    $$('[data-i18n]').forEach((el) => (el.textContent = t(el.dataset.i18n)));
    $$('[data-i18n-ph]').forEach((el) => (el.placeholder = t(el.dataset.i18nPh)));
    $$('[data-i18n-aria]').forEach((el) => el.setAttribute('aria-label', t(el.dataset.i18nAria)));
    // Neu zeichnen darf den Tastaturfokus nicht verlieren
    const focused = document.activeElement?.closest('button[data-slot], button[data-cat]');
    const key = focused && Object.entries(focused.dataset).map(([k, v]) => `[data-${k}="${v}"]`).join('');
    renderHome();
    renderCosmetics();
    renderSettings();
    renderAccount();
    renderFriends();
    renderShop();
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
    if (busy || $('#play').disabled) return;
    const username = $('#offlineUsername').value.trim();
    if (!/^[A-Za-z0-9_]{3,16}$/.test(username)) { toast(t('l.err.badName')); return; }
    busy = true;
    message = null;
    showProgress(0);
    renderHome();
    try {
      data = await api.save({ offlineUsername: username });
      const result = await api.play();
      message = result.ok ? 'l.started' : 'l.err.' + result.error;
      data = await api.state();
    } catch (error) {
      console.error('Launch failed', error);
      message = 'l.err.actionFailed';
    } finally {
      busy = false;
      $('#progress').hidden = true;
      renderHome();
    }
  }

  async function handleClick(e) {
    const button = e.target.closest('button');
    if (shop.pick && !e.target.closest('.mod-pick, [data-mod="versions"]')) { shop.pick = null; renderShop(); }
    if (!button || button.disabled) return;
    const { page, window: action, folder, slot, cat: chosen, id, version, site, mode, friend, uuid, source, mod, value } = button.dataset;
    if (friend !== 'arm' && armed) { armed = null; renderFriends(); }
    if (page) { showPage(page); if (page === 'friends') lastPoll = 0; if (page === 'workshop') { shop.key = null; renderShop(); } }
    else if (source) { shop.source = source; $('#workshop').scrollTop = 0; renderShop(); }
    else if (mod) await modAction(mod, value);
    else if (button.id === 'wsMore') {
      button.disabled = true;
      try { await loadShop(true); } finally { button.disabled = false; }
    }
    else if (button.id === 'wsFolder') await modAction('folder');
    else if (site) api.website(site);
    else if (mode) { signMode = mode; $('#gateError').hidden = true; renderSign(); }
    else if (friend === 'arm') { armed = uuid; renderFriends(); }
    else if (friend) { button.disabled = true; const r = await loadFriends(friend, friend === 'remove' ? { uuid: uuid.startsWith('local:') ? '' : uuid, name: button.dataset.name } : uuid); if (r.error) { button.disabled = false; toast(t(`l.err.${r.error}`)); } }
    else if (action) api.window(action);
    else if (chosen) { cat = chosen; turnTo(cat); renderCosmetics(); $('#slots').scrollTop = 0; $(`[data-cat="${cat}"]`).focus({ preventScroll: true }); }
    else if (version) { message = null; await save({ version }); }
    else if (folder) { const result = await api.open(folder); if (result.error) toast(t(`l.err.${result.error}`)); }
    else if (slot) {
      delete trial[slot];
      turnTo(slot);
      // Tanz und Emotion schließen sich gegenseitig aus
      const other = { emote: 'mood', mood: 'emote' }[slot];
      if (other && id !== 'none') trial[other] = 'none';
      if (!owns(id)) { trial[slot] = id; render(); toast(t('l.tryOn')); }
      else await save({ look: { ...data.settings.look, [slot]: id } });
    } else if (button.dataset.profile) { const r = await api.profile(button.dataset.profile, button.dataset.what); if (r.error) toast(t(`l.err.${r.error}`)); else { data = r; render(); } }
    else if (button.id === 'play') await play();
    else if (button.id === 'logout') { data = await api.logout(); friends = null; render(); }
    else if (button.dataset.unlink) { const r = await api.unlink(button.dataset.unlink); if (r.error) toast(t(`l.err.${r.error}`)); else { data = r; render(); } }
    else if (button.id === 'msLink') { const r = await api.msStart(); if (r.error) toast(t(`l.err.${r.error}`)); data = await api.state(); render(); }
    else if (button.id === 'msCancel') { data = await api.msCancel(); render(); }
    else if (button.id === 'msCopy') { await navigator.clipboard.writeText($('#msUserCode').textContent); toast(t('l.acc.copied')); }
    else if (button.id === 'chooseDir') { data = await api.chooseDir(); message = null; render(); }
    else if (button.closest('#langs')) await save({ lang: id });
    else if (button.closest('#themes')) await save({ theme: id });
    else if (button.id === 'themeSwap') await save({ theme: data.settings.theme === 'light' ? 'dark' : 'light' });
    else if (button.closest('#shaders')) await save({ shaders: id === 'on' });
    else if (button.closest('#variants')) await save({ variant: id });
    else if (button.id === 'checkUpdates') { data = await api.checkUpdates(); render(); }
    else if (button.id === 'installUpdate') { const r = await api.installUpdate(); if (r.error) toast(t('l.err.update')); }
    else if (button.id === 'exportReport') { const r = await api.exportReport(); if (!r.canceled) toast(t(r.ok ? 'l.reportSaved' : 'l.err.write')); }
    else if (button.id === 'sendReport') {
      const r = await api.sendReport();
      if (!r.canceled) toast(r.id ? t('l.reportSent', { id: r.id }) : t(r.error === 'rate' ? 'l.err.reportRate' : 'l.err.report'));
    }
  }

  document.addEventListener('click', (e) => {
    if (!data) return;
    handleClick(e).catch((error) => {
      console.error('Launcher action failed', error);
      toast(t('l.err.actionFailed'));
    });
  });

  $('#loginForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const form = e.target;
    const login = form.elements.login.value.trim();
    const password = form.elements.password.value;
    const register = signMode === 'register';
    const wrong = !login || !password ? 'l.gate.missing' : !register ? null : !/^[A-Za-z0-9_]{3,16}$/.test(login) ? 'l.err.badName' : password.length < 8 ? 'l.err.password' : !form.elements.terms.checked ? 'l.err.terms_required' : null;
    if (wrong) { $('#gateError').textContent = t(wrong); $('#gateError').hidden = false; return; }
    $('#gateSubmit').disabled = true;
    $('#gateSubmit').textContent = t('l.gate.wait');
    const result = register ? await api.register(login, password, true) : await api.login(login, password);
    $('#gateSubmit').disabled = false;
    renderSign();
    if (result.error) { $('#gateError').textContent = t(`l.err.${result.error}`); $('#gateError').hidden = false; return; }
    form.reset();
    $('#gateError').hidden = true;
    data = await api.state();
    friends = null;
    render();
    lastPoll = Date.now();
    await loadFriends();
  });

  $('#friendForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const input = e.target.elements.name, name = input.value.trim(), note = $('#friendNote');
    const tell = (key, bad) => { note.textContent = t(key, { name }); note.classList.toggle('bad', bad); };
    if (!/^[A-Za-z0-9_]{3,16}$/.test(name)) return tell('l.err.badName', true);
    const result = await loadFriends('add', name);
    const kept = result.local?.some((f) => f.name.toLowerCase() === name.toLowerCase()); // in der Liste des Spiels
    if (result.error && !(kept && ['unknown_player', 'offline'].includes(result.error))) return tell(`l.err.${result.error === 'limit' ? 'friendLimit' : result.error}`, true);
    input.value = '';
    if (!result.friends) return tell(result.error === 'unknown_player' ? 'l.fr.noAccount' : 'l.fr.added', false);
    tell(result.friends.find((f) => f.name.toLowerCase() === name.toLowerCase())?.state === 'accepted' ? 'l.fr.already' : 'l.fr.sentTo', false);
  });

  $('#deleteForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const result = await api.deleteAccount(e.target.elements.password.value);
    if (result.error) return toast(t(`l.err.${result.error === 'password' ? 'wrongPassword' : result.error}`));
    e.target.reset();
    friends = null;
    data = await api.state();
    render();
    toast(t('l.acc.deleted'));
  });

  $('#ram').addEventListener('input', (e) => ($('#ramValue').textContent = t('l.memoryValue', { n: e.target.value })));
  $('#ram').addEventListener('change', (e) => save({ ram: Number(e.target.value) }).catch(() => {
    renderSettings();
    toast(t('l.err.actionFailed'));
  }));
  $('#offlineUsername').addEventListener('change', async (e) => {
    const username = e.target.value.trim();
    if (!/^[A-Za-z0-9_]{3,16}$/.test(username)) { toast(t('l.err.badName')); return; }
    try {
      data = await api.save({ offlineUsername: username });
      render();
    } catch {
      toast(t('l.err.actionFailed'));
    }
  });

  document.addEventListener('keydown', (e) => {
    if (e.key !== 'Enter' || e.repeat || !data || document.body.dataset.page !== 'home') return;
    if (e.target.closest('button, input, select, textarea, [tabindex], [contenteditable]')) return;
    e.preventDefault();
    void play();
  });

  $('#tabs').addEventListener('keydown', (e) => {
    const step = { ArrowUp: -1, ArrowDown: 1, ArrowLeft: -1, ArrowRight: 1 }[e.key];
    if (!step) return;
    e.preventDefault();
    const tabs = $$('#tabs [role="tab"]:not([hidden])');
    const next = tabs[(tabs.indexOf(document.activeElement) + step + tabs.length) % tabs.length];
    next.focus();
    showPage(next.dataset.page);
    renderShop();
  });

  /* Figur drehen */
  const viewer = $('#viewer');
  let from = null;
  viewer.addEventListener('pointerdown', (e) => { from = e.clientX; viewer.setPointerCapture(e.pointerId); });
  viewer.addEventListener('pointermove', (e) => { if (from !== null) { figure.angle += (e.clientX - from) * 0.012; from = e.clientX; } });
  for (const type of ['pointerup', 'pointercancel']) viewer.addEventListener(type, () => (from = null));
  viewer.addEventListener('keydown', (e) => {
    const step = { ArrowLeft: -0.26, ArrowRight: 0.26 }[e.key];
    if (step) { e.preventDefault(); figure.angle += step; }
  });

  // Läuft das Spiel, steht die Bühne still und lässt ihm die Grafikkarte
  const rest = (on) => { window.WINTER.paused = on; if (on) delete figure.dataset.view; else figure.dataset.view = 'stage'; };
  window.addEventListener('blur', () => { if (message === 'l.started') rest(true); });
  window.addEventListener('focus', () => rest(false));

  (async () => {
    data = await api.state();
    showPage('home');
    render();
    api.onChange(async () => { data = await api.state(); render(); });
    api.onProgress(showProgress);
    api.onMsResult(async (result) => { toast(result.ok ? t('l.acc.msDone') : t(`l.err.${result.error}`)); data = await api.state(); render(); });
    window.WVoxel.start();
    await document.fonts.ready;
    // Startanimation (A, dann der Name) zu Ende zeigen, mindestens 2,7 s nach dem Laden der Seite
    await pause(matchMedia('(prefers-reduced-motion: reduce)').matches ? 300 : Math.max(400, 2700 - performance.now()));
    $('#boot').classList.add('gone');
  })();
})();
