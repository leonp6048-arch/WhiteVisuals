/* Startet die echte App mit Wegwerf-Ordnern, klickt durch alle Seiten und speichert Bildschirmfotos:  npm run smoke
   Der Minecraft Launcher wird dabei nie geöffnet und das echte .minecraft nie berührt. */
'use strict';
const { app } = require('electron');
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

/* Echter Server im selben Prozess (Beta, Wegwerf-Datenbank) mit einem Testkonto */
const ready = (async () => {
  const makeConfig = require('../../server/src/config.js');
  const { createApp } = require('../../server/src/app.js');
  const server = await createApp(makeConfig({ DB_FILE: path.join(temp, 'server.db'), PAYMENTS: 'beta', SITE_DIR: path.join(__dirname, '..', '..') }));
  await new Promise((resolve) => server.server.listen(0, '127.0.0.1', resolve));
  const base = `http://127.0.0.1:${server.server.address().port}`;
  const created = await fetch(`${base}/api/auth/register`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email: 'smoke@example.org', name: 'SmokeTest', password: 'geheim-12345', termsAccepted: true }) });
  if (created.status !== 201) throw new Error(`Testkonto: ${created.status}`);
  fs.writeFileSync(process.env.WV_RELEASE, JSON.stringify({ server: base }));
  require('../main.js');
})();
ready.catch((error) => { console.error(error); app.exit(1); });

const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const finish = (code) => { try { fs.rmSync(temp, { recursive: true, force: true }); } catch { /* Windows hält Dateien noch offen */ } app.exit(code); };
setTimeout(() => { console.error('Zeitüberschreitung'); finish(1); }, 90000);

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
      assert.deepStrictEqual(await run('[typeof require, typeof process, Object.keys(window.launcher).length]'), ['undefined', 'undefined', 21], 'Oberfläche läuft abgeschottet');
      // Ohne Anmeldung: solange Konten pausiert sind (account.ACCOUNT_REQUIRED), kein Anmeldefenster und Spielen frei; sonst umgekehrt
      const required = require('../lib/account.js').ACCOUNT_REQUIRED;
      assert.strictEqual(await run('!document.querySelector("#gate").hidden'), required, 'Anmeldefenster nur mit Kontopflicht');
      if (required) assert.ok(await run('document.querySelector("#play").disabled'), 'ohne Konto kein Spielen');
      else assert.ok(await run('!document.querySelector("#play").disabled'), 'Spielen ohne Konto');
      await shot('login');
      await run(`{ const f = document.querySelector("#loginForm"); f.elements.login.value = "SmokeTest"; f.elements.password.value = "falsch-123"; f.requestSubmit(); }`);
      await wait(1500);
      assert.ok(await run('!document.querySelector("#gateError").hidden'), 'falsches Passwort gemeldet');
      await run(`{ const f = document.querySelector("#loginForm"); f.elements.login.value = "SmokeTest"; f.elements.password.value = "geheim-12345"; f.requestSubmit(); }`);
      await wait(2500);
      assert.ok(await run('document.querySelector("#gate").hidden'), 'angemeldet');
      assert.ok(fs.existsSync(path.join(user, 'session.bin')), 'Sitzung gespeichert');
      await click('[data-page="account"]');
      await wait(800);
      assert.strictEqual(await run('document.querySelector("#accName").textContent'), 'SmokeTest');
      assert.match(await run('document.querySelector("#accPlan").textContent'), /Beta/);
      assert.match(await run('document.querySelector("#friends").textContent'), /Minecraft/);
      await shot('account');
      await click('[data-page="home"]');
      assert.deepStrictEqual(await run('[...document.querySelectorAll("#tabs button")].map((b) => b.dataset.page)'), ['home', 'cosmetics', 'account', 'settings']);
      assert.ok(await run('document.querySelector("#boot").classList.contains("gone")'), 'Startbild ist weg');
      await shot('home');
      assert.deepStrictEqual(await run('[...document.querySelectorAll("#versions button")].map((b) => b.dataset.version)'), ['26.3', '1.21.11', '1.16.5']);
      for (const scene of ['spring', 'winter', 'saturn']) {
        await click(`#scenes [data-scene="${scene}"]`);
        await wait(900);
        await shot(`home-${scene}`);
      }
      assert.strictEqual(await run('document.querySelector("#space").dataset.renderer'), 'webgl', 'Saturn läuft als Shader');
      await click('#versions [data-version="1.16.5"]');
      assert.deepStrictEqual([saved().scene, saved().version], ['saturn', '1.16.5'], 'Hintergrund und Version gespeichert');
      await click('#versions [data-version="1.21.11"]');
      await click('#scenes [data-scene="aurora"]');
      // „Spielen“ startet Minecraft seit 0.4.11 direkt mit Java: hier nicht anklicken (lüde das ganze Spiel), nur den Zustand prüfen
      const ready = await run('!document.querySelector("#play").disabled');
      assert.match(await run('document.querySelector("#status").textContent'), ready ? /^Bereit/ : /Java 21|Mod-Datei/);
      assert.deepStrictEqual(fs.readdirSync(game), [], 'vor dem Spielen wird nichts in den Spielordner geschrieben');
      await click('[data-page="cosmetics"]');
      await click('[data-slot="wings"][data-id="sapphire"]');
      await click('[data-slot="cape"][data-id="mono"]');
      assert.deepStrictEqual([saved().look.cape, saved().look.wings], ['mono', 'sapphire'], 'Beta: Shop-Stück gehört dir und wird gespeichert');
      await shot('cosmetics');
      await click('[data-page="settings"]');
      // Die Pille liegt genau unter dem gewählten Reiter
      await wait(600); // Gleitbewegung (0,45 s) abwarten
      const gap = await run('(() => { const a = document.querySelector("#indicator").getBoundingClientRect(), b = document.querySelector("#tabs [aria-selected=true]").getBoundingClientRect(); return Math.abs(a.left - b.left) + Math.abs(a.width - b.width); })()');
      assert.ok(gap < 2, `Reiter-Pille verrutscht: ${gap}`);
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
      await shot('home-ru');
      // Fertig-Zustand mit abgehakten Schritten (nur Anzeige)
      await run('document.querySelector("#steps").hidden = false; document.querySelectorAll("#steps li").forEach((li) => li.classList.add("done"))');
      await shot('home-steps');
      assert.deepStrictEqual(problems, [], 'keine Warnungen oder Fehler in der Konsole');
      console.log(`Smoke-Test bestanden. Bilder: ${shots}`);
      finish(0);
    } catch (error) {
      console.error(error.message, problems);
      finish(1);
    }
  });
});
