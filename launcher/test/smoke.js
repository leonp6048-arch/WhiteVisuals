/* Startet die echte App mit Wegwerf-Ordnern, klickt durch alle Seiten und speichert Bildschirmfotos:  npm run smoke
   Der Minecraft Launcher wird dabei nie geöffnet und das echte .minecraft nie berührt. */
'use strict';
const { app, shell } = require('electron');
const assert = require('node:assert');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const temp = fs.mkdtempSync(path.join(os.tmpdir(), 'wv-smoke-'));
const user = path.join(temp, 'user');
const game = path.join(temp, '.minecraft');
const shots = process.env.WV_SHOTS || path.join(temp, 'shots');
fs.mkdirSync(game, { recursive: true }); // ohne Profildatei: „Spielen“ darf nichts anlegen
fs.mkdirSync(user, { recursive: true });
fs.mkdirSync(shots, { recursive: true });
fs.writeFileSync(path.join(user, 'settings.json'), JSON.stringify({ gameDir: game, lang: 'de' }));
process.env.WV_USER_DATA = user;
process.env.WV_RELEASE = path.join(temp, 'release.json'); // eigener Testserver: der Test spricht nie den echten an
// Auch zeichnen, wenn das Testfenster verdeckt ist, sonst liefern Bildschirmfotos alte Bilder
app.commandLine.appendSwitch('disable-features', 'CalculateNativeWinOcclusion');
app.commandLine.appendSwitch('disable-backgrounding-occluded-windows');
app.commandLine.appendSwitch('disable-renderer-backgrounding');

/* Modrinth nachgestellt: der Test lädt nichts aus dem Netz; gelöschte Testdateien landen nicht im Papierkorb */
const jar = Buffer.from('smoke-jar'), realFetch = globalThis.fetch;
globalThis.fetch = async (url, options) => {
  const { hostname, pathname, searchParams } = new URL(url);
  if (hostname === 'cdn.modrinth.com') return new Response(jar);
  if (hostname !== 'api.modrinth.com') return realFetch(url, options);
  const names = ['Mod Menu', 'Sodium', 'Zoomify', 'AppleSkin', 'Lithium', 'Ferrite Core'].filter((n) => n.toLowerCase().includes((searchParams.get('query') || '').toLowerCase()));
  if (pathname.endsWith('/search')) return Response.json({ offset: 0, total_hits: names.length, hits: names.map((title) => ({ project_id: title.replace(' ', ''), slug: title.toLowerCase(), title, author: 'Autor', downloads: 12345678, description: 'Beschreibung des Mods, die auch etwas länger sein darf und dann auf zwei Zeilen umbricht, damit man sieht, wie der Rest abgeschnitten wird.' })) });
  const id = pathname.split('/')[3];
  if (pathname.endsWith('/version')) return Response.json([{ version_type: 'release', version_number: '3.2.1', dependencies: [], files: [{ primary: true, filename: `${id}.jar`, url: `https://cdn.modrinth.com/${id}.jar`, size: jar.length, hashes: { sha512: require('node:crypto').createHash('sha512').update(jar).digest('hex') } }] }]);
  return Response.json({ id, slug: id, title: id });
};
shell.trashItem = async (file) => fs.rmSync(file);
const opened = [];
shell.openPath = async (file) => { opened.push(file); return ''; };
const minecraft = require('../lib/minecraft.js');
let launchAttempts = 0;
minecraft.installJava = async () => {
  launchAttempts++;
  throw Object.assign(new Error('Simulated launch failure'), { code: 'javaDownload' });
};

/* Echter Server im selben Prozess (Beta, Wegwerf-Datenbank) mit einem Testkonto */
const ready = (async () => {
  const makeConfig = require('../../server/src/config.js');
  const { createApp } = require('../../server/src/app.js');
  const server = await createApp(makeConfig({ DB_FILE: path.join(temp, 'server.db'), PAYMENTS: 'beta', SITE_DIR: path.join(__dirname, '..', '..') }));
  await new Promise((resolve) => server.server.listen(0, '127.0.0.1', resolve));
  const base = `http://127.0.0.1:${server.server.address().port}`;
  const created = await fetch(`${base}/api/auth/register`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email: 'smoke@example.org', name: 'SmokeTest', password: 'geheim-12345', termsAccepted: true }) });
  if (created.status !== 201) throw new Error(`Testkonto: ${created.status}`);
  // Zwei Freunde: einer fragt an, einer wird gefragt
  global.call = async (method, route, token, body) => (await fetch(base + route, { method, headers: { 'Content-Type': 'application/json', ...(token && { Authorization: `Bearer ${token}` }) }, body: body && JSON.stringify(body) })).json();
  global.friend = async (name) => {
    const { token } = await global.call('POST', '/api/auth/register', null, { name, password: 'geheim-12345', termsAccepted: true });
    return global.call('POST', '/api/me/player', token);
  };
  fs.writeFileSync(process.env.WV_RELEASE, JSON.stringify({ server: base }));
  require('../main.js');
})();
ready.catch((error) => { console.error(error); app.exit(1); });

const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
// Fragt bis zu 8 s nach, bis ok(Wert) stimmt (Suche, Animation): feste Pausen reichen auf einem ausgelasteten Rechner nicht
const until = async (get, ok) => { let value; for (let i = 0; i < 27 && !ok(value = await get()); i++) await wait(300); return value; };
const finish = (code) => { try { fs.rmSync(temp, { recursive: true, force: true }); } catch { /* Windows hält Dateien noch offen */ } app.exit(code); };
setTimeout(() => { console.error('Zeitüberschreitung'); finish(1); }, 160000);

app.on('browser-window-created', (_, win) => {
  const problems = [];
  win.webContents.on('console-message', (event) => { if (['warning', 'error'].includes(event.level)) problems.push(event.message); });
  win.webContents.once('did-finish-load', async () => {
    try {
      const run = (code) => win.webContents.executeJavaScript(code);
      const click = async (selector) => { await run(`document.querySelector(${JSON.stringify(selector)}).click()`); await wait(700); };
      const shot = async (name) => { await wait(1500); fs.writeFileSync(path.join(shots, `${name}.png`), (await win.webContents.capturePage()).toPNG()); };
      const saved = () => JSON.parse(fs.readFileSync(path.join(user, 'settings.json'), 'utf8'));
      await wait(1500);
      assert.deepStrictEqual(await run('[typeof require, typeof process, Object.keys(window.launcher).length]'), ['undefined', 'undefined', 25], 'Oberfläche läuft abgeschottet');
      // Ohne Anmeldung: solange Konten pausiert sind (account.ACCOUNT_REQUIRED), kein Anmeldefenster und Spielen frei; sonst umgekehrt
      const required = require('../lib/account.js').ACCOUNT_REQUIRED;
      assert.strictEqual(await run('document.querySelector("#play").disabled'), required, 'Spielen ohne Konto nur ohne Kontopflicht');
      assert.deepStrictEqual(await run('[document.querySelector("[data-page=account]").hidden, document.querySelector("#accRows").hidden]'), [false, true], 'ohne Anmeldung nur Bild, Banner und Skin');
      await click('[data-page="friends"]');
      await shot('register');
      /* Freunde ohne Konto: Datei des Spiels in beide Richtungen */
      const list = path.join(require('../lib/minecraft.js').instanceDir(game), 'whitevisuals', 'friends.json');
      const names = () => run('[...document.querySelectorAll("#friendLists .friend b")].map((b) => b.textContent)');
      await run(`{ const f = document.querySelector("#friendForm"); f.elements.name.value = "Alex_1"; f.requestSubmit(); }`);
      await wait(500);
      assert.deepStrictEqual(JSON.parse(fs.readFileSync(list, 'utf8')), [{ name: 'Alex_1', nick: '' }]);
      fs.writeFileSync(list, JSON.stringify([{ name: 'alex_1', nick: '' }, { name: 'steve', nick: 'Stevie' }])); // das Spiel fügt einen hinzu
      assert.deepStrictEqual(await until(names, (n) => n.length === 2), ['alex_1', 'steve'], 'Freund aus dem Spiel erscheint');
      await shot('friends-local');
      for (const name of ['alex_1', 'steve']) { await click(`[data-friend="arm"][data-name="${name}"]`); await click(`[data-friend="remove"][data-name="${name}"]`); }
      assert.deepStrictEqual(JSON.parse(fs.readFileSync(list, 'utf8')), [], 'im Launcher entfernt');
      await run(`{ const f = document.querySelector("#loginForm"); f.elements.login.value = "Neu_1"; f.elements.password.value = "geheim-12345"; f.requestSubmit(); }`);
      await wait(300);
      assert.match(await run('document.querySelector("#gateError").textContent'), /AGB/, 'ohne Häkchen kein Konto');
      await click('[data-mode="login"]');
      await shot('login');
      await run(`{ const f = document.querySelector("#loginForm"); f.elements.login.value = "SmokeTest"; f.elements.password.value = "falsch-123"; f.requestSubmit(); }`);
      await wait(1500);
      assert.ok(await run('!document.querySelector("#gateError").hidden'), 'falsches Passwort gemeldet');
      await run(`{ const f = document.querySelector("#loginForm"); f.elements.login.value = "SmokeTest"; f.elements.password.value = "geheim-12345"; f.requestSubmit(); }`);
      await wait(2500);
      assert.ok(await run('document.querySelector("#loginForm").hidden'), 'angemeldet');
      assert.ok(fs.existsSync(path.join(user, 'session.bin')), 'Sitzung gespeichert');
      /* Freunde: eingehende Anfrage annehmen, selbst anfragen, unbekannter Name, Entfernen fragt nach */
      await shot('friends-empty');
      const [mia, leo, tom] = [await friend('Mia_Craft'), await friend('LeoNord'), await friend('Tom_77')];
      for (const who of [mia, tom]) await call('POST', '/api/mc/friends/request', who.token, { name: 'smoketest' });
      const ask = async (name) => { await run(`{ const f = document.querySelector("#friendForm"); f.elements.name.value = ${JSON.stringify(name)}; f.requestSubmit(); }`); await wait(700); };
      await ask('Gibt_es_nicht');
      assert.match(await run('document.querySelector("#friendNote").textContent'), /Aetheris-Konto/, 'ohne Konto nur in der Liste des Spiels');
      await click('[data-state="local"] [data-friend="arm"]');
      await click('[data-state="local"] [data-friend="remove"]');
      await ask('SmokeTest');
      assert.ok(await run('document.querySelector("#friendNote").classList.contains("bad")'), 'sich selbst hinzufügen geht nicht');
      await ask('leonord');
      assert.strictEqual((await call('GET', '/api/mc/friends', leo.token)).friends[0].state, 'incoming');
      assert.strictEqual(await run('document.querySelector("#friendBadge").textContent'), '2');
      await shot('friends-requests');
      await click('[data-state="incoming"] [data-friend="accept"]');
      await click('[data-state="incoming"] [data-friend="remove"]');
      assert.deepStrictEqual(await run('[...document.querySelectorAll("#friendLists .friend")].map((f) => f.dataset.state)'), ['accepted', 'outgoing']);
      await click('[data-state="accepted"] [data-friend="arm"]');
      assert.strictEqual(await run('document.querySelectorAll("#friendLists .friend").length'), 2, 'erster Klick entfernt noch nichts');
      await shot('friends');
      await click('[data-page="account"]');
      await wait(800);
      assert.strictEqual(await run('document.querySelector("#accName").textContent'), 'SmokeTest');
      assert.match(await run('document.querySelector("#accPlan").textContent'), /Beta/);
      await shot('account');
      await click('[data-page="home"]');
      assert.deepStrictEqual(await run('[...document.querySelectorAll("#tabs button")].map((b) => b.dataset.page)'), ['home', 'cosmetics', 'workshop', 'friends', 'account', 'settings']);
      assert.ok(await run('document.querySelector("#boot").classList.contains("gone")'), 'Startbild ist weg');
      await shot('home');
      await run('{ const home = document.querySelector("#tabs [data-page=home]"); home.focus(); home.dispatchEvent(new KeyboardEvent("keydown", { key: "ArrowDown", bubbles: true })); }');
      assert.strictEqual(await run('document.body.dataset.page'), 'cosmetics');
      await click('[data-page="home"]');
      await run('{ const ram = document.querySelector("#ram"); ram.value = Math.min(5, Number(ram.max)); ram.dispatchEvent(new Event("input")); ram.dispatchEvent(new Event("change")); }');
      const wantedRam = await run('Math.min(5, Number(document.querySelector("#ram").max))');
      assert.strictEqual(await until(() => saved().ram, (ram) => ram === wantedRam), wantedRam);
      await click('[data-folder="game"]');
      assert.strictEqual(opened.at(-1), minecraft.instanceDir(game));
      const logFolder = path.join(minecraft.instanceDir(game), 'logs');
      fs.mkdirSync(logFolder, { recursive: true });
      await click('[data-folder="logs"]');
      assert.strictEqual(opened.at(-1), logFolder);
      assert.deepStrictEqual(await run('[...document.querySelectorAll("#versions button")].map((b) => b.dataset.version)'), ['26.3', '1.21.11', '1.16.5']);
      await click('#versions [data-version="1.16.5"]');
      assert.deepStrictEqual([saved().version, await run('document.querySelector("#versions [aria-pressed=true]").dataset.version')], ['1.16.5', '1.16.5'], 'Version gespeichert und markiert');
      await click('#versions [data-version="1.21.11"]');
      assert.strictEqual(await run('document.querySelector("#activeVersion").textContent'), 'Minecraft 1.21.11');
      // Durchläuft den Startbutton und IPC, stoppt absichtlich vor dem Download.
      await run('{ const play = document.querySelector("#play"); play.click(); play.click(); }');
      assert.ok(await until(() => run('document.querySelector("#status").textContent'), (status) => status.includes('Java konnte')));
      assert.strictEqual(launchAttempts, 1, 'Nur ein Start trotz Doppelklick');
      assert.strictEqual(await run('document.querySelector("#progress").hidden'), true);
      assert.strictEqual(await run('document.querySelector("#play").disabled'), false, 'Start nach einem Fehler erneut möglich');
      await click('#versions [data-version="1.21.11"]');
      assert.match(await run('document.querySelector("#status").textContent'), /^Bereit/);
      assert.deepStrictEqual(fs.readdirSync(game, { recursive: true }).filter((f) => fs.statSync(path.join(game, f)).isFile() && !['friends.json', 'config.json'].includes(path.basename(f))), [], 'vor dem Spielen kommen nur Freunde und Einstellungen in den Spielordner');
      /* Werkstatt: suchen, installieren, unter „Installiert“ finden, entfernen; CurseForge ohne Schlüssel meldet sich verständlich */
      await click('[data-page="workshop"]');
      const rows = () => run('[...document.querySelectorAll("#wsList .mod")].map((m) => m.querySelector(".mod-text > :first-child").textContent)');
      assert.strictEqual((await rows()).length, 6);
      assert.ok(await run('!document.querySelector("#wsList .mod:nth-child(2) > button")'), 'Sodium verwaltet der Launcher');
      await click('#wsList [data-mod="versions"][data-value="Zoomify"]');
      assert.ok((await until(() => run('[...document.querySelectorAll(".mod-pick button")].map((b) => b.textContent)'), (v) => v.length > 0))[0].startsWith('1.21.11'), 'gewählte Minecraft-Version steht oben');
      await shot('workshop-versions');
      await click('.mod-pick button');
      const modFile = path.join(game, 'whitevisuals', 'instance-1.21.11', 'mods', 'Zoomify.jar');
      assert.ok(fs.existsSync(modFile), 'Mod liegt in der Instanz');
      await shot('workshop');
      await run('{ const i = document.querySelector("#wsText"); i.value = "apple"; i.dispatchEvent(new Event("input")); }');
      assert.deepStrictEqual(await until(rows, (names) => names.length === 1), ['AppleSkin']);
      await click('#wsSources [data-source="curseforge"]');
      assert.match(await run('document.querySelector("#wsNote").textContent'), /CurseForge/);
      await shot('workshop-curseforge');
      await click('#wsSources [data-source="installed"]');
      assert.deepStrictEqual(await rows(), ['Zoomify']);
      await shot('workshop-installed');
      await click('#versions [data-version="1.16.5"]');
      assert.deepStrictEqual(await rows(), [], 'jede Version hat eigene Mods');
      await click('#versions [data-version="1.21.11"]');
      await click('#wsList [data-mod="remove"]');
      assert.ok(!fs.existsSync(modFile), 'Mod entfernt');
      await click('[data-page="cosmetics"]');
      await click('[data-slot="wings"][data-id="sapphire"]');
      await click('[data-cat="cape"]');
      await click('[data-slot="cape"][data-id="mono"]');
      assert.deepStrictEqual([saved().look.cape, saved().look.wings], ['mono', 'sapphire'], 'Beta: Shop-Stück gehört dir und wird gespeichert');
      await shot('cosmetics');
      assert.ok(await run('new Promise((done) => { const i = new Image(); i.onload = () => done(true); i.onerror = () => done(false); i.src = `${window.WVoxel.core.ASSETS}cosmetics/cape/cape_mono.png`; })'), 'Cape-Texturen werden gefunden');
      await click('[data-page="settings"]');
      assert.strictEqual(await run('document.querySelector("#tabs [aria-selected=true]").dataset.page'), 'settings');
      await shot('settings');
      // Updates ohne Schlüssel aus, Senden ohne Server gesperrt, Variante wird gespeichert
      assert.deepStrictEqual(await run('["#checkUpdates", "#sendReport", "#installUpdate"].map((s) => { const b = document.querySelector(s); return b.disabled || b.hidden; })'), [true, false, true]);
      await click('#variants [data-id="noshaders"]');
      assert.strictEqual(saved().variant, 'noshaders');
      assert.ok(await run('document.querySelector("#shaders button").disabled'));
      await click('#variants [data-id="full"]');
      await run('document.querySelector("#settings").scrollTop = 9999');
      await shot('settings-bottom');
      await run('document.querySelector("#settings").scrollTop = 0');
      await click('#langs [data-id="ru"]');
      await click('#themes [data-id="light"]');
      assert.deepStrictEqual([saved().lang, saved().theme], ['ru', 'light']);
      await shot('settings-light-ru');
      await click('[data-page="home"]');
      await shot('home-light');
      await click('#themeSwap'); // Knopf oben rechts
      assert.strictEqual(saved().theme, 'dark');
      await click('[data-page="home"]');
      await shot('home-ru');
      // Start-Zustand (nur Anzeige)
      await run('document.querySelector("#play").disabled = true; document.querySelector("#playText").textContent = "Wird gestartet …"; document.querySelector("#progress").hidden = false; document.querySelector("#progressBar").style.width = "64%"; document.querySelector("#progressText").textContent = "64 %"');
      await shot('home-start');
      win.setSize(940, 620);
      await shot('home-small');
      assert.ok(await run('(() => { const hero = document.querySelector("#folders").getBoundingClientRect(); const play = document.querySelector("#play").getBoundingClientRect(); return hero.bottom < play.top && play.right <= innerWidth && play.bottom <= innerHeight; })()'), 'Startbereich passt in die kleinste Fenstergröße');
      assert.deepStrictEqual(problems, [], 'keine Warnungen oder Fehler in der Konsole');
      console.log(`Smoke-Test bestanden. Bilder: ${shots}`);
      finish(0);
    } catch (error) {
      console.error(error.message, problems);
      finish(1);
    }
  });
});
