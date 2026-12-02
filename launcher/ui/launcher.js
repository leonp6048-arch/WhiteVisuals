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

  /* Die weiße Pille gleitet zum gewählten Reiter */
  function moveIndicator() {
    const tab = $('#tabs [aria-selected="true"]');
    if (!tab) return;
    $('#indicator').style.width = `${tab.offsetWidth}px`;
    $('#indicator').style.translate = `${tab.offsetLeft}px 0`;
  }

  function showPage(id) {
    $$('.page').forEach((page) => (page.hidden = page.id !== id));
    $$('#tabs [role="tab"]').forEach((tab) => {
      const on = tab.dataset.page === id;
      tab.setAttribute('aria-selected', on);
      tab.tabIndex = on ? 0 : -1;
    });
    moveIndicator();
  }

  function renderHome() {
    const ready = data.gameDirExists && data.launcherFound && data.modReady;
    $('#version').textContent = `Minecraft ${data.modMc} · Fabric`;
    $('#play').disabled = busy || !ready;
    $('#play').classList.toggle('busy', busy);
    $('#playText').textContent = t(busy ? 'l.starting' : 'l.play');
    const text = message ? t(message) : !data.gameDirExists ? t('l.noDir') : !data.launcherFound ? t('l.err.noLauncher') : !data.modReady ? t('l.err.noBundle') : t('l.ready');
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
      `<button type="button" class="btn btn-sm" data-slot="${slot}" data-id="${id}" aria-pressed="${current[slot] === id}">${t(`item.${id}`)}${shopItem(id) ? `<small>${money(50)}</small>` : ''}</button>`).join('')}</div></fieldset>`).join('');
  }

  function renderSettings() {
    const { settings, maxRam } = data;
    $('#ram').max = maxRam;
    $('#ram').value = settings.ram;
    $('#ramValue').textContent = t('l.memoryValue', { n: settings.ram });
    $('#gameDir').textContent = settings.gameDir;
    $$('#langs button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === settings.lang));
    $$('#themes button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === settings.theme));
    $$('#shaders button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === (settings.shaders ? 'on' : 'off')));
    $$('#shaders button').forEach((b) => (b.disabled = settings.variant === 'noshaders'));
    $$('#variants button').forEach((b) => b.setAttribute('aria-pressed', b.dataset.id === settings.variant));
    const { updates } = data;
    $('#updateText').textContent = `${t('l.versions', { app: data.appVersion, mod: data.modVersion })} · ${t(`l.update.${updates.state}`, { v: updates.launcher ?? '' })}`;
    $('#checkUpdates').disabled = updates.state === 'off' || updates.state === 'checking';
    $('#installUpdate').hidden = updates.state !== 'ready';
    $('#sendReport').disabled = !data.canSend;
  }

  function renderAccounts() {
    const { accounts, currentAccount } = data;
    $('#accountTotal').textContent = t('l.accountTotal', { n: accounts.length });
    $('#accountCurrent').textContent = t('l.accountCurrent', { name: currentAccount ?? '—' });
    const list = $('#accountList');
    list.innerHTML = accounts.map((acc) => {
      const isCurrent = acc.name === currentAccount;
      return `<div class="account-row" data-account="${esc(acc.name)}">
        <div class="account-avatar" style="--seed: ${acc.seed ?? 0}">${acc.name[0]?.toUpperCase() ?? '?'}</div>
        <div class="account-info">
          <div class="account-name">${esc(acc.name)}</div>
          <div class="account-date">${acc.lastLogin ?? ''}</div>
        </div>
        <button type="button" class="btn btn-sm account-switch" data-account="${esc(acc.name)}" aria-label="${t('l.accountSwitch')} ${esc(acc.name)}">${isCurrent ? '✓' : '↻'}</button>
        <button type="button" class="btn btn-sm btn-danger account-delete" data-account="${esc(acc.name)}" aria-label="${t('l.accountDelete')} ${esc(acc.name)}">🗑</button>
      </div>`;
    }).join('');
  }

  function render() {
    const { settings } = data;
    document.documentElement.lang = I18N.set(settings.lang);
    document.documentElement.dataset.theme = settings.theme;
    $$('[data-i18n]').forEach((el) => (el.textContent = t(el.dataset.i18n)));
    $$('[data-i18n-aria]').forEach((el) => el.setAttribute('aria-label', t(el.dataset.i18nAria)));
    renderAccounts();
    const focused = document.activeElement?.closest('button[data-slot]');
    const key = focused && Object.entries(focused.dataset).map(([k, v]) => `[data-${k}="${v}"]`).join('');
    renderHome();
    renderCosmetics();
    renderSettings();
    moveIndicator();
    if (key) $(`button${key}`)?.focus({ preventScroll: true });
  }

  const pause = (ms) => new Promise((resolve) => setTimeout(resolve, calm.matches ? 0 : ms));

  /* Fortschritt der Vorbereitung: 10 % Vorbereitung, 40 % Mod, 70 % Shader, 90 % Start, 100 % fertig */
  function setProgress(percent, statusKey) {
    const p = Math.max(0, Math.min(100, Math.round(percent)));
    const bar = $('#progressBar');
    bar.style.setProperty('--p', `${p}%`);
    bar.setAttribute('aria-valuenow', String(p));
    $('#progressPercent').textContent = `${p}%`;
    if (statusKey) $('#progressStatus').textContent = t(`l.${statusKey}`);
  }

  async function play() {
    busy = true;
    message = null;
    // Progress view shown during launch preparation
    $('#progressView').hidden = false;
    $('#home').hidden = true;
    renderHome();
    setProgress(0, 'preparing');
    const onProgress = (payload) => setProgress(payload.percent, payload.step);
    api.onProgress?.(onProgress);
    const result = await api.play();
    api.offProgress?.(onProgress);
    busy = false;
    message = result.ok ? 'l.started' : `l.err.${result.error}`;
    data = await api.state();
    renderHome();
    // Nach dem Start kurz „100 %“ stehen lassen, dann zurück zur Startseite
    if (result.ok) {
      setProgress(100, 'started');
      await pause(600);
      try { await api.splash(); } catch { /* Splash nicht verfügbar */ }
    }
    $('#progressView').hidden = true;
    $('#home').hidden = false;
  }

  document.addEventListener('click', async (e) => {
    const button = e.target.closest('button');
    if (!button || button.disabled) return;
    const { page, window: action, folder, slot, id } = button.dataset;
    if (page) showPage(page);
    else if (action) api.window(action);
    else if (folder) { const result = await api.open(folder); if (result.error) toast(t(`l.err.${result.error}`)); }
    else if (slot) {
      delete trial[slot];
      if (['wings', 'cape', 'back'].includes(slot)) $('#viewer canvas').angle = 2.75;
      else if (['hat', 'emote', 'mood', 'item'].includes(slot)) $('#viewer canvas').angle = 0.5;
      // Tanz und Emotion schließen sich gegenseitig aus
      const other = { emote: 'mood', mood: 'emote' }[slot];
      if (other && id !== 'none') trial[other] = 'none';
      if (shopItem(id)) { trial[slot] = id; render(); }
      else await save({ look: { ...data.settings.look, [slot]: id } });
    } else if (button.id === 'play') await play();
    else if (button.id === 'chooseDir') { data = await api.chooseDir(); message = null; render(); }
    else if (button.closest('#langs')) await save({ lang: id });
    else if (button.closest('#themes')) await save({ theme: id });
    else if (button.closest('#shaders')) await save({ shaders: id === 'on' });
    else if (button.closest('#variants')) await save({ variant: id });
    else if (button.id === 'checkUpdates') { data = await api.checkUpdates(); render(); }
    else if (button.id === 'installUpdate') { const r = await api.installUpdate(); if (r.error) toast(t('l.err.update')); }
    else if (button.id === 'exportReport') { const r = await api.exportReport(); if (!r.canceled) toast(t(r.ok ? 'l.reportSaved' : 'l.err.write')); }
    else if (button.id === 'sendReport') {
      const r = await api.sendReport();
      if (!r.canceled) toast(r.id ? t('l.reportSent', { id: r.id }) : t(r.error === 'rate' ? 'l.err.reportRate' : 'l.err.report'));
    } else if (button.id === 'addAccount') {
      const name = $('#accountName').value.trim();
      if (!name) return;
      const seed = Math.floor(Math.random() * 1000);
      await api.accounts.add({ name, seed, lastLogin: new Date().toLocaleDateString() });
      $('#accountName').value = '';
      data = await api.state();
      render();
    } else if (button.id === 'deleteAllAccounts') {
      if (!confirm(t('l.accountDeleteAll') + '?')) return;
      await api.accounts.set([]);
      data = await api.state();
      render();
    } else if (button.classList.contains('account-switch')) {
      const name = button.dataset.account;
      const accounts = data.accounts || [];
      const acc = accounts.find((a) => a.name === name);
      if (acc) {
        await api.accounts.set(accounts.map((a) => a.name === name ? { ...a, lastLogin: new Date().toLocaleDateString() } : a));
        data = await api.state();
        render();
      }
    } else if (button.classList.contains('account-delete')) {
      const name = button.dataset.account;
      await api.accounts.delete(name);
      data = await api.state();
      render();
    }
  });

  $('#ram').addEventListener('input', (e) => ($('#ramValue').textContent = t('l.memoryValue', { n: e.target.value })));
  $('#ram').addEventListener('change', (e) => save({ ram: Number(e.target.value) }));

  $('#tabs').addEventListener('keydown', (e) => {
    const step = { ArrowLeft: -1, ArrowRight: 1 }[e.key];
    if (!step) return;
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
    window.WSaturnGL.start($('#space'));
    window.WVoxel.start();
    await document.fonts.ready;
    moveIndicator();
    await pause(900);
    $('#boot').classList.add('gone');
  })();
})();
