/* Selbsttest ohne Abhängigkeiten:  node test/check.js */
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const root = path.join(__dirname, '..');
const read = (f) => fs.readFileSync(path.join(root, f), 'utf8');
const WV = require('../js/logic.js');
const I18N = require('../js/i18n.js');
const { PLANS, MODULES, COSMETICS, CATEGORIES, DAY, HOUR, planStatus, buyPlan, sanitize } = WV;
const { DICT, LANGS } = I18N;

/* Preise */
assert.deepStrictEqual(Object.values(PLANS).map((p) => [p.days, p.cents]), [[30, 199], [90, 349], [null, 699]]);
assert.strictEqual(I18N.money(199).replace(/\s/g, ' '), '€1.99'); // Standard: Englisch
assert.strictEqual(3 * PLANS.d30.cents - PLANS.d90.cents, 248);

/* Tarif-Logik */
const now = 1_800_000_000_000;
const month = buyPlan(null, 'd30', now);
assert.strictEqual(month.end, now + 30 * DAY);
const left = planStatus(month, now + 7 * DAY + 5 * HOUR);
assert.deepStrictEqual([left.days, left.hours], [22, 19]);
assert.strictEqual(planStatus(month, month.end).active, false);
assert.strictEqual(planStatus(month, month.end).expired, true);
assert.strictEqual(buyPlan(month, 'd90', now + DAY).end, now + 120 * DAY, 'Restlaufzeit bleibt erhalten');
assert.strictEqual(buyPlan(buyPlan(null, 'd90', now), 'd30', now).id, 'd90', 'längerer Tarifname bleibt');
assert.strictEqual(buyPlan(month, 'd30', now + 40 * DAY).end, now + 70 * DAY, 'abgelaufen: ab jetzt');
const life = buyPlan(month, 'life', now);
assert.strictEqual(planStatus(life, now + 9999 * DAY).lifetime, true);
assert.strictEqual(buyPlan(life, 'd30', now), null, 'Lifetime wird nicht überschrieben');
assert.strictEqual(buyPlan(null, 'toString', now), null);

/* Kaputte oder manipulierte Speicherdaten */
for (const bad of [null, 5, 'x', [], { accounts: 3 }]) assert.deepStrictEqual(sanitize(bad), { session: null, accounts: {} });
const clean = sanitize({ session: 'a@b.de', accounts: { 'a@b.de': { name: 7, plan: { id: 'constructor' }, look: { cape: '"><img>' }, modules: ['keys', 'aimbot'], configs: [null, { name: 'x' }] } } });
assert.strictEqual(clean.session, 'a@b.de');
assert.strictEqual(clean.accounts['a@b.de'].plan, null);
assert.strictEqual(clean.accounts['a@b.de'].look.cape, WV.DEFAULT_LOOK.cape);
assert.deepStrictEqual(clean.accounts['a@b.de'].modules, ['keys']);
assert.strictEqual(clean.accounts['a@b.de'].configs.length, 1);

const need = (key) => assert.ok(Object.hasOwn(DICT, key), `Text fehlt: ${key}`);

/* Shop: jedes Stück 0,39 € / 39 ₽ mit 3D-Modell oder Pose; ungekaufte lassen sich nicht ausrüsten */
const Models = require('../js/models.js');
const Rigs = require('../js/rigs.js');
const Sprites = require('../js/cosmetics.js');
assert.strictEqual(WV.SHOP.length, 54);
assert.strictEqual(new Set(WV.SHOP.map((s) => s.id)).size, 54);
assert.strictEqual(WV.SHOP.filter((s) => s.slot === 'emote').length, 0, 'Emotes sind entfernt');
assert.deepStrictEqual(WV.ITEM_PRICE, { cents: 39, rub: 39 });
for (const s of WV.SHOP) {
  if (s.slot === 'wings' || s.slot === 'item') {
    const sprite = Sprites.sprite(s.id);
    assert.ok(sprite.pixels.length > 100, `${s.id}: Sprite zu klein`);
    assert.ok(sprite.pixels.every((p) => p.x >= -14 && p.x < Sprites.SIZE + 16 && p.color.every((v) => v >= 0 && v <= 255)), `${s.id}: Pixel ungültig`);
  } else if (s.slot === 'hat' || s.slot === 'back') {
    const r = Rigs.rig(s.id);
    assert.ok(r && r.quads.length >= 6 && r.pixels.length === r.width * r.height * 4, `${s.id}: Blockmodell fehlt`);
    assert.ok(r.quads.every((q) => q.uv[0] + q.uv[2] <= r.width && q.uv[1] + q.uv[3] <= r.height && q.corners.flat().every(Number.isFinite)), `${s.id}: Textur oder Ecken ungültig`);
  } else if (s.slot === 'mood') assert.ok(Models.voxels(s.id)?.size > 20, `${s.id}: Modell fehlt`);
  else if (s.slot === 'emote') assert.ok(Models.DANCES.includes(s.id), `${s.id}: Pose fehlt`);
  else assert.ok(fs.existsSync(path.join(__dirname, '..', 'assets/cosmetics/cape', `${s.id}.png`)), `${s.id}: Cape fehlt`);
  if (s.slot === 'emote' || s.slot === 'mood') {
    for (const time of [0, 0.4, 2.7, 9]) assert.ok(Object.values(Models.pose(s.id, s.id, time, false)).flat().every(Number.isFinite), `${s.id}: Pose ungültig`);
  }
  need(`item.${s.id}`);
  need(`type.${s.slot}`);
}
/* Jedes Design der Mod ist auf der Website: 3D-Modell, Textur oder Bild aus dem Spiel */
const modules = JSON.parse(read('js/modules-data.js').split('WV_MODULES = ')[1].trim().replace(/;$/, '')).modules;
const designs = (id, option) => modules.find((m) => m.id === id).opts.find((o) => o[1] === option)[3];
const onSite = new Map([...WV.FREE_SHOWN, ...WV.SHOP].map((s) => [s.id, s]));
assert.strictEqual(onSite.size, WV.FREE_SHOWN.length + WV.SHOP.length, 'Kennung doppelt');
for (const [id, option, prefix] of [['wings', 'design', ''], ['cape', 'design', ''], ['elytraskin', 'design', ''], ['headwear', 'design', ''], ['backpack', 'design', ''], ['helditem', 'design', ''],
  ['trails', 'style', 'trail_'], ['aura', 'style', 'aura_'], ['armorfx', 'style', 'fx_']]) {
  for (const name of designs(id, option)) assert.ok(onSite.has(name === 'cape_mono' ? 'mono' : prefix + name), `${id}: ${name} fehlt auf der Website`);
}
for (const s of WV.FREE_SHOWN) {
  const file = s.picture ? `fx/${s.id}.webp` : s.slot === 'cape' || s.slot === 'elytra' ? `${s.slot}/${s.id === 'mono' ? 'cape_mono' : s.id}.png` : null;
  if (file) assert.ok(fs.existsSync(path.join(root, 'assets/cosmetics', file)), `${file} fehlt`);
  else assert.ok(s.id === 'cone' || (['wings', 'item'].includes(s.slot) ? Sprites.sprite(s.id) : Rigs.rig(s.id) ?? Models.voxels(s.id)), `${s.id}: Modell fehlt`);
  need(`item.${s.id}`);
  need(`type.${s.slot}`);
  need(`slot.${s.slot}`);
}
const shopper = (owned) => sanitize({ accounts: { 'a@b.de': { name: 'x', owned, look: { wings: 'seraph' }, purchases: [{ item: 'seraph', date: 1 }, { item: 'nix', date: 1 }] } } }).accounts['a@b.de'];
assert.strictEqual(shopper([]).look.wings, 'none');
assert.strictEqual(shopper(['seraph', 'seraph', 'nix']).look.wings, 'seraph');
assert.deepStrictEqual(shopper(['seraph', 'seraph', 'nix']).owned, ['seraph']);
assert.strictEqual(shopper([]).purchases.length, 1);

/* Sprachen: jeder Eintrag in allen vier Sprachen mit denselben Platzhaltern */
assert.deepStrictEqual(LANGS, ['de', 'en', 'uk', 'ru']);
const slots = (s) => (s.match(/\{\w+\}/g) ?? []).sort().join();
for (const [key, entry] of Object.entries(DICT)) {
  assert.strictEqual(entry.length, 4, `${key}: nicht vier Sprachen`);
  for (const value of entry) {
    assert.ok(value.trim(), `${key}: leerer Text`);
    assert.strictEqual(slots(value), slots(entry[0]), `${key}: Platzhalter weichen ab`);
  }
}
for (const [lang, expected] of [['de', '22 Tage 19 Stunden'], ['en', '22 days 19 hours'], ['uk', '22 дні 19 годин'], ['ru', '22 дня 19 часов']]) {
  I18N.set(lang);
  assert.ok(I18N.money(299).includes('€'), `${lang}: Euro-Zeichen`);
  assert.strictEqual(I18N.duration(left).replace(/\s/g, ' '), expected);
}
I18N.set('de');

/* Alle verwendeten Textschlüssel existieren */
const html = read('index.html');
for (const [, id] of html.matchAll(/data-amcard="(\w+)"/g)) assert.ok(read('js/modules-data.js').includes(`"id":"${id}"`), `Modul der Karte fehlt: ${id}`); // sonst bleibt die Kachel leer
const app = read('js/app.js');
const visuals = read('js/visuals.js');
for (const [, key] of html.matchAll(/data-i18n(?:-aria|-ph)?="([\w.]+)"/g)) need(key);
for (const [, key] of (app + visuals + read('js/showcase.js')).matchAll(/\bt\('([\w.]+)'/g)) need(key);
for (const key of ['clear', 'rain', 'snow', 'cross', 'dot', 'ring']) need(`sh.${key}`);
for (const key of ['target', 'jump', 'particles', 'outline', 'texture', 'overlay', 'blur']) need(`sh.fx.${key}`);
for (const [, key] of app.matchAll(/(?:locked|toPricing|link\('[^']*',)\s*\(?'([\w]+\.[\w.]+)'/g)) need(key);
for (const m of MODULES) {
  for (const field of ['name', 'short', 'text', 'control']) need(`m.${m.id}.${field}`);
  for (const tag of m.tags) need(`tag.${tag}`);
}
for (const c of CATEGORIES) need(`cat.${c}`);
for (const [slot, ids] of Object.entries(COSMETICS)) { need(`slot.${slot}`); ids.forEach((id) => need(`item.${id}`)); }
for (const p of Object.values(PLANS)) {
  need(`plan.${p.id}.name`); need(`plan.${p.id}.claim`);
  p.pros.forEach((k) => need(`pro.${k}`)); p.cons.forEach((k) => need(`con.${k}`));
}
for (const id of ['hud', 'light', 'fx', 'anim', 'perf']) for (const field of ['tab', 'title', 'text']) need(`slide.${id}.${field}`);
for (const [prefix, count] of [['docs', 5], ['support', 4]]) for (let i = 1; i <= count; i++) { need(`${prefix}.${i}.q`); need(`${prefix}.${i}.a`); }
need('info.community.text');
for (const id of ['community', 'impressum', 'datenschutz', 'agb']) need(`info.${id}.title`);
for (const key of ['legal.withdrawal', 'legal.withdrawNow', 'legal.licences']) need(key);

/* Keine toten Links, jede Aktion hat einen Handler, jedes Modul eine Vorschau, alle Dateien vorhanden */
const ids = new Set([...html.matchAll(/\bid="([\w-]+)"/g)].map((m) => m[1]));
for (const [, hash] of (html + app).matchAll(/(?:href="|link\(')#([\w-]*)['"]/g)) {
  assert.ok(ids.has(hash) || /^konto(-(inventar|cosmetics|kaeufe|cloud|download))?$/.test(hash), `Toter Link: #${hash}`);
}
const handlers = app.slice(app.indexOf('const actions = {'), app.indexOf('const forms = {'));
const used = [...(html + app).matchAll(/data-action="(\w+)"/g), ...app.matchAll(/tabButtons\('(\w+)'/g)].map((m) => m[1]);
for (const name of used) assert.ok(new RegExp(`^    ${name}\\(`, 'm').test(handlers), `Aktion ohne Handler: ${name}`);
for (const m of MODULES) assert.ok(new RegExp(`^    ${m.id}: `, 'm').test(visuals), `Vorschau fehlt: ${m.id}`);
const css = read('css/styles.css');
for (const [, file] of html.matchAll(/(?:src|href)="((?:js|css|assets)\/[^"?]+)(?:\?[^"]*)?"/g)) assert.ok(fs.existsSync(path.join(root, file)), `Datei fehlt: ${file}`);
for (const [, file] of css.matchAll(/url\("\.\.\/([^"]+)"\)/g)) assert.ok(fs.existsSync(path.join(root, file)), `Datei fehlt: ${file}`);

/* Seitenfarben: dunkel Schwarz und Eisweiß mit Nordlicht-Grün, hell Sakura (--aurora, mit Kontrastprüfung), Grau nur für Platzhalter. Farbe gibt es nur in Vorschauen und Shop. */
const tokens = (selector) => Object.fromEntries([...css.slice(css.indexOf(selector)).split('}')[0].matchAll(/--([\w-]+):\s*(#[0-9a-f]{6})/g)].map((m) => [m[1], m[2]]));
const luminance = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
  .map((c) => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4))
  .reduce((sum, c, i) => sum + c * [0.2126, 0.7152, 0.0722][i], 0);
const contrast = (a, b) => { const [x, y] = [luminance(a), luminance(b)].sort((p, q) => q - p); return (x + 0.05) / (y + 0.05); };
for (const [selector, bg, text] of [[':root, .on-dark {', '#000000', '#e8f4fb'], ['[data-theme="light"] {', '#fdf0f5', '#6d2b45']]) {
  const t = tokens(selector);
  assert.deepStrictEqual([t.bg, t.text], [bg, text]);
  assert.ok(contrast(t.dim, t.bg) >= 4.5, `${selector} Platzhalter-Kontrast`);
}
for (const [selector, bg] of [[':root, .on-dark { --aurora', '#000000'], ['[data-theme="light"] { --aurora', '#fdf0f5']]) {
  const t = tokens(selector);
  assert.ok(t.aurora && contrast(t.aurora, bg) >= 4.5, `${selector} Akzent-Kontrast`);
}
for (const [, hex] of (html.replace('content="#fdf0f5"', '') + read('assets/logo.svg')).matchAll(/#([0-9a-fA-F]{6}|[0-9a-fA-F]{3})\b(?=[;,\s")])/g)) {
  const parts = hex.length === 3 ? [...hex] : hex.match(/../g);
  assert.ok(new Set(parts.map((p) => p.toLowerCase())).size === 1, `Farbe nicht grau: #${hex}`);
}

/* Rechtsseiten: vorhanden, verlinkt, alle lokalen Verweise gültig, Hinweis „kein offizielles Produkt“ */
for (const file of ['impressum.html', 'datenschutz.html', 'agb.html', 'widerruf.html', 'lizenzen.html']) {
  assert.ok(read('index.html').includes(`href="${file}`), `nicht verlinkt: ${file}`);
  const html = read(file);
  assert.ok(html.includes('NOT AN OFFICIAL MINECRAFT PRODUCT'), file);
  for (const [, target] of html.matchAll(/(?:href|src)="([^"#:?]+)(?:[?#][^"]*)?"/g)) assert.ok(fs.existsSync(path.join(root, target)), `${file}: ${target} fehlt`);
}
assert.ok(read('impressum.html').includes('id="contactForm"') && read('impressum.html').includes('js/contact.js'));
assert.ok(read('widerruf.html').includes('Widerruf bestätigen') && read('widerruf.html').includes('Vertrag widerrufen'));
console.log('Alle Prüfungen bestanden.');
