'use strict';
/* API- und WebSocket-Test gegen den echten Server, einmal mit SQLite, einmal mit PostgreSQL (PGlite).
   Mojang und Stripe sind durch kleine lokale Server ersetzt. */
const { test } = require('node:test');
const assert = require('node:assert');
const http = require('node:http');
const crypto = require('node:crypto');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const zlib = require('node:zlib');
const WebSocket = require('ws');
const makeConfig = require('../src/config.js');
const { createApp } = require('../src/app.js');

const ALICE = { id: 'a'.repeat(32), name: 'Alice_1' };
const BOB = { id: 'b'.repeat(32), name: 'Bob_2' };
const dashed = (id) => `${id.slice(0, 8)}-${id.slice(8, 12)}-${id.slice(12, 16)}-${id.slice(16, 20)}-${id.slice(20)}`;

const listen = (server) => new Promise((resolve) => server.listen(0, '127.0.0.1', () => resolve(`http://127.0.0.1:${server.address().port}`)));

/* Falscher Mojang- und Stripe-Server */
async function fakes() {
  const joined = new Map(); // serverId -> Profil
  const stripe = { requests: [] };
  const server = http.createServer((req, res) => {
    const url = new URL(req.url, 'http://x');
    if (url.pathname === '/minecraft/profile') {
      if (req.headers.authorization !== 'Bearer mc-token-carol') return res.writeHead(401).end('{}');
      return res.end(JSON.stringify({ id: '33333333333333333333333333333333', name: 'Carol_3' }));
    }
    if (url.pathname === '/session/minecraft/hasJoined') {
      const profile = joined.get(url.searchParams.get('serverId'));
      if (!profile || profile.name !== url.searchParams.get('username')) return res.writeHead(204).end();
      return res.end(JSON.stringify(profile));
    }
    let body = '';
    req.on('data', (d) => (body += d));
    req.on('end', () => {
      stripe.requests.push({ auth: req.headers.authorization, form: new URLSearchParams(body) });
      const id = `cs_test_${stripe.requests.length}`;
      res.end(JSON.stringify({ id, url: `https://checkout.stripe.test/${id}` }));
    });
  });
  return { url: await listen(server), joined, stripe, close: () => new Promise((r) => server.close(r)) };
}

/* Kleinste gültige 64×64-PNG */
function png(w = 64, h = 64) {
  const chunk = (type, data) => {
    const head = Buffer.alloc(4); head.writeUInt32BE(data.length);
    const body = Buffer.concat([Buffer.from(type), data]);
    const crc = Buffer.alloc(4); crc.writeUInt32BE(zlib.crc32(body));
    return Buffer.concat([head, body, crc]);
  };
  const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 6;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(Buffer.alloc(h * (1 + w * 4)))), chunk('IEND', Buffer.alloc(0))]);
}

function client(base) {
  return async (method, url, { token, body, headers = {}, raw } = {}) => {
    const response = await fetch(base + url, {
      method,
      headers: { ...(token && { Authorization: `Bearer ${token}` }), ...(body !== undefined && { 'Content-Type': 'application/json' }), ...headers },
      body: raw ?? (body === undefined ? undefined : JSON.stringify(body)),
    });
    const buffer = Buffer.from(await response.arrayBuffer());
    let data = null;
    try { data = JSON.parse(buffer.toString()); } catch { /* keine JSON-Antwort */ }
    return { status: response.status, data, buffer, headers: response.headers };
  };
}

function socket(base, token) {
  const ws = new WebSocket(`${base.replace('http', 'ws')}/ws`);
  const inbox = [];
  const waiting = [];
  const voice = [];
  ws.on('message', (data, binary) => {
    if (binary) return voice.push(data);
    const message = JSON.parse(data);
    const i = waiting.findIndex((w) => w.match(message));
    if (i >= 0) waiting.splice(i, 1)[0].resolve(message); else inbox.push(message);
  });
  const next = (type, match = () => true) => new Promise((resolve, reject) => {
    const fits = (m) => m.type === type && match(m);
    const i = inbox.findIndex(fits);
    if (i >= 0) return resolve(inbox.splice(i, 1)[0]);
    const timer = setTimeout(() => reject(new Error(`keine Nachricht „${type}“`)), 3000);
    waiting.push({ match: fits, resolve: (m) => { clearTimeout(timer); resolve(m); } });
  });
  ws.on('open', () => ws.send(JSON.stringify({ type: 'auth', token })));
  return { ws, inbox, voice, next, send: (m) => ws.send(JSON.stringify(m)), closed: new Promise((r) => ws.on('close', (code) => r(code))) };
}

const settle = () => new Promise((r) => setTimeout(r, 150));

async function scenario(injectedDb, expectedKind) {
  const fake = await fakes();
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'wv-server-'));
  const manifestFile = path.join(dir, 'manifest.json');
  const env = { DB_FILE: path.join(dir, 'test.db'), SESSION_SERVER: fake.url, MC_PROFILE_URL: `${fake.url}/minecraft/profile`, DEMO_PAYMENTS: '1', ADMIN_TOKEN: 'admin-test', UPDATE_MANIFEST: manifestFile, CORS_ORIGINS: 'https://example.org' };
  const config = makeConfig(env);
  const server = await createApp(config, { injectedDb });
  const base = await listen(server.server);
  const api = client(base);
  try {
    const health = await api('GET', '/api/health');
    assert.deepStrictEqual([health.status, health.data.db, health.data.payments], [200, expectedKind, 'beta']);

    /* Website: nur freigegebene Dateien */
    assert.strictEqual((await api('GET', '/')).status, 200);
    assert.strictEqual((await api('GET', '/js/logic.js')).status, 200);
    for (const secret of ['/server/src/config.js', '/js/../server/package.json', '/js/%2e%2e/server/package.json', '/launcher/main.js', '/.gitignore']) {
      assert.strictEqual((await api('GET', secret)).status >= 400, true, secret);
    }
    assert.strictEqual((await api('GET', '/api/health', { headers: { Origin: 'https://evil.example' } })).headers.get('access-control-allow-origin'), null);
    assert.strictEqual((await api('GET', '/api/health', { headers: { Origin: 'https://example.org' } })).headers.get('access-control-allow-origin'), 'https://example.org');

    /* Konto */
    const reg = { email: 'Alice@Example.com', name: 'Alice', password: 'geheim-12345', termsAccepted: true };
    assert.strictEqual((await api('POST', '/api/auth/register', { body: { ...reg, termsAccepted: false } })).data.error, 'terms_required');
    assert.strictEqual((await api('POST', '/api/auth/register', { body: { ...reg, password: 'kurz' } })).data.error, 'password');
    const created = await api('POST', '/api/auth/register', { body: reg });
    assert.strictEqual(created.status, 201);
    assert.strictEqual(created.data.me.email, 'alice@example.com');
    assert.strictEqual((await api('POST', '/api/auth/register', { body: reg })).status, 409);
    assert.strictEqual((await api('POST', '/api/auth/login', { body: { email: reg.email, password: 'falsch-12345' } })).status, 401);
    assert.strictEqual((await api('POST', '/api/auth/login', { body: { email: 'niemand@example.com', password: 'falsch-12345' } })).status, 401);
    const web = (await api('POST', '/api/auth/login', { body: reg })).data.token;
    assert.strictEqual((await api('POST', '/api/auth/login', { body: { login: 'ALICE', password: reg.password } })).status, 200, 'Name statt E-Mail');
    assert.strictEqual((await api('POST', '/api/auth/login', { body: { login: 'alice', password: 'falsch-12345' } })).status, 401);
    assert.strictEqual((await api('GET', '/api/me')).status, 401);
    assert.strictEqual((await api('GET', '/api/me', { token: web })).data.name, 'Alice');
    assert.strictEqual((await api('POST', '/api/auth/login', { raw: '{kaputt', headers: { 'Content-Type': 'application/json' } })).status, 400);

    /* Minecraft-Anmeldung über die (falsche) Mojang-Prüfung */
    async function mcLogin(profile) {
      const { serverId } = (await api('POST', '/api/mc/challenge', { body: { name: profile.name } })).data;
      fake.joined.set(serverId, profile);
      return api('POST', '/api/mc/verify', { body: { name: profile.name, serverId } });
    }
    const { serverId } = (await api('POST', '/api/mc/challenge', { body: { name: ALICE.name } })).data;
    assert.strictEqual((await api('POST', '/api/mc/verify', { body: { name: ALICE.name, serverId } })).status, 401, 'ohne joinServer keine Anmeldung');
    fake.joined.set(serverId, ALICE);
    assert.strictEqual((await api('POST', '/api/mc/verify', { body: { name: ALICE.name, serverId } })).status, 400, 'serverId gilt nur einmal');
    const a = (await mcLogin(ALICE)).data;
    const b = (await mcLogin(BOB)).data;
    assert.strictEqual(a.uuid, dashed(ALICE.id));
    assert.strictEqual((await api('GET', '/api/me', { token: a.token })).status, 401, 'Mod-Token gilt nicht für das Website-Konto');
    assert.strictEqual((await api('GET', '/api/mc/me', { token: web })).status, 401);

    /* Look: Shop-Stücke werden erst nach dem Kauf veröffentlicht */
    let view = (await api('PUT', '/api/mc/profile', { token: a.token, body: { look: { wings: 'seraph', hat: 'catears', cape: 'orbit', pet: 'fox', evil: 'x', back: '<img>' } } })).data;
    assert.deepStrictEqual(view.published, { hat: 'catears', cape: 'orbit', pet: 'fox' });
    assert.deepStrictEqual(view.locked, ['seraph']);

    /* Verknüpfen */
    const { code } = (await api('POST', '/api/me/link-code', { token: web })).data;
    assert.strictEqual((await api('POST', '/api/mc/link', { token: a.token, body: { code: 'AAAAAAAA' } })).status, 404);
    assert.strictEqual((await api('POST', '/api/mc/link', { token: a.token, body: { code: code.toLowerCase() } })).data.linked, true);
    assert.strictEqual((await api('POST', '/api/mc/link', { token: b.token, body: { code } })).status, 404, 'Code gilt nur einmal');

    /* Shop (Beta): AGB Pflicht, kostenlos, kein Geld */
    const buy = (body) => api('POST', '/api/shop/checkout', { token: web, body });
    assert.strictEqual((await buy({ kind: 'item', id: 'seraph', waiverAccepted: true })).data.error, 'terms_required');
    const ok = { termsAccepted: true, waiverAccepted: true };
    assert.strictEqual((await buy({ ...ok, kind: 'item', id: 'nix' })).data.error, 'unknown_item');
    assert.strictEqual((await buy({ ...ok, kind: 'item', id: 'seraph' })).data.done, true);
    assert.strictEqual((await buy({ ...ok, kind: 'item', id: 'seraph' })).data.error, 'already_owned');
    view = (await api('GET', '/api/mc/me', { token: a.token })).data;
    assert.deepStrictEqual([view.published.wings, view.owned], ['seraph', ['seraph']]);
    assert.deepStrictEqual((await api('GET', '/api/me', { token: web })).data.purchases.map((p) => [p.cents, p.provider]), [[0, 'beta']]);
    const seen = (await api('GET', `/api/players?uuids=${a.uuid},nonsense`, { token: b.token })).data.players;
    assert.deepStrictEqual(seen.map((p) => [p.name, p.look.wings]), [['Alice_1', 'seraph']]);

    /* Cloud-Konfiguration braucht einen Tarif */
    const cfg = { name: 'PvP', modules: ['fps', 'zoom'], settings: { 'zoom.level': '5' } };
    assert.strictEqual((await api('POST', '/api/me/configs', { token: web, body: cfg })).data.error, 'plan_required');
    await buy({ ...ok, kind: 'plan', id: 'd30' });
    const saved = (await api('POST', '/api/me/configs', { token: web, body: cfg })).data;
    assert.strictEqual(saved.configs[0].settings['zoom.level'], '5');
    assert.strictEqual(saved.plan.id, 'd30');

    /* Mod: dieselben Configs über den verknüpften Spieler, teilen per Code */
    assert.strictEqual((await api('GET', '/api/mc/configs', { token: b.token })).data.error, 'not_linked');
    const cloud = (await api('GET', '/api/mc/configs', { token: a.token })).data.configs;
    assert.deepStrictEqual(cloud.map((c) => c.name), ['PvP']);
    const added = await api('POST', '/api/mc/configs', { token: a.token, body: { name: 'Mod', modules: ['hud'], settings: { 'hud.scale': '90' } } });
    assert.deepStrictEqual([added.status, added.data.configs.length], [201, 2]);
    assert.strictEqual((await api('POST', '/api/mc/configs', { token: a.token, body: { name: 'X', modules: ['hud'], settings: { k: 5 } } })).data.error, 'config');
    const shareCode = (await api('POST', `/api/mc/configs/${added.data.configs[1].id}/share`, { token: a.token })).data.code;
    assert.match(shareCode, /^[A-Z2-9]{8}$/);
    assert.strictEqual((await api('POST', `/api/mc/configs/${added.data.configs[1].id}/share`, { token: a.token })).data.code, shareCode, 'gleicher Code');
    assert.strictEqual((await api('POST', `/api/mc/configs/${added.data.configs[1].id}/share`, { token: b.token })).data.error, 'not_linked');
    const got = (await api('GET', `/api/mc/configs/shared/${shareCode.toLowerCase()}`, { token: b.token })).data.config;
    assert.deepStrictEqual([got.name, got.modules, got.settings], ['Mod', ['hud'], { 'hud.scale': '90' }]);
    assert.strictEqual((await api('GET', '/api/mc/configs/shared/NOPE1234', { token: b.token })).status, 404);
    await api('DELETE', `/api/mc/configs/${added.data.configs[1].id}`, { token: a.token });
    assert.strictEqual((await api('GET', `/api/mc/configs/shared/${shareCode}`, { token: b.token })).status, 404, 'gelöscht = Code ungültig');
    assert.strictEqual((await api('DELETE', `/api/me/configs/${saved.configs[0].id}`, { token: web })).data.configs.length, 0);

    /* WebSocket: falsches Token fliegt raus */
    assert.strictEqual(await socket(base, 'f'.repeat(64)).closed, 4001);
    const wa = socket(base, a.token);
    await wa.next('ready');
    const wb = socket(base, b.token);
    await wb.next('ready');

    /* Freunde */
    assert.strictEqual((await api('POST', '/api/mc/friends/request', { token: a.token, body: { name: 'Niemand' } })).data.error, 'unknown_player');
    assert.strictEqual((await api('POST', '/api/mc/friends/request', { token: a.token, body: { name: ALICE.name } })).data.error, 'self');
    assert.strictEqual((await api('POST', '/api/mc/waypoints', { token: a.token, body: { to: b.uuid, x: 1, y: 2, z: 3, dimension: 'minecraft:overworld' } })).status, 403);
    let list = (await api('POST', '/api/mc/friends/request', { token: a.token, body: { name: 'bob_2' } })).data.friends;
    assert.strictEqual(list[0].state, 'outgoing');
    await wb.next('friends-changed');
    await wa.next('friends-changed'); // eigene Änderung (Launcher) erreicht das eigene Spiel
    assert.strictEqual((await api('POST', '/api/mc/friends/accept', { token: a.token, body: { uuid: b.uuid } })).status, 404, 'eigene Anfrage nicht selbst annehmbar');
    list = (await api('POST', '/api/mc/friends/accept', { token: b.token, body: { uuid: a.uuid } })).data.friends;
    assert.deepStrictEqual([list[0].state, list[0].online], ['accepted', true]);

    /* Anwesenheit mit Server (nur wenn gesendet) */
    wa.send({ type: 'status', server: 'mc.example.org' });
    assert.strictEqual((await wb.next('presence', (m) => m.server === 'mc.example.org')).uuid, a.uuid);

    /* Stimmungen: nur gekaufte, nur an Beobachter (Tanz-Emotes gibt es nicht mehr) */
    wb.send({ type: 'watch', uuids: [a.uuid] });
    await settle();
    wa.send({ type: 'emote', id: 'mood_happy' });
    assert.strictEqual((await wa.next('emote-locked')).id, 'mood_happy');
    await buy({ ...ok, kind: 'item', id: 'mood_happy' });
    wa.send({ type: 'emote', id: 'mood_happy' });
    assert.strictEqual((await wb.next('emote')).id, 'mood_happy');
    await api('PUT', '/api/mc/profile', { token: a.token, body: { look: { wings: 'seraph' } } });
    assert.strictEqual((await wb.next('profile')).look.wings, 'seraph');

    /* Look von der Website erreicht die Mod */
    await api('PUT', '/api/me', { token: web, body: { look: { hat: 'foxears' } } });
    assert.strictEqual((await wa.next('web-look')).look.hat, 'foxears');
    assert.strictEqual((await api('GET', '/api/mc/me', { token: a.token })).data.lookBy, 'web');

    /* Inventar: Freundschaft allein reicht nicht, erst die Gruppe */
    wb.send({ type: 'inv-watch', uuid: a.uuid, on: true });
    assert.strictEqual((await wa.next('inv-wanted')).count, 0);

    /* Wegpunkte: Freundschaft allein reicht nicht, erst die Gruppe */
    assert.strictEqual((await api('POST', '/api/mc/waypoints', { token: a.token, body: { to: b.uuid, x: 10, y: 64, z: -5, dimension: 'minecraft:overworld' } })).data.error, 'group_only');
    assert.strictEqual((await api('POST', '/api/mc/waypoints', { token: a.token, body: { to: 'friends', x: 3, y: 64, z: 9, dimension: 'minecraft:overworld' } })).data.error, 'group_only');
    assert.strictEqual((await api('POST', '/api/mc/waypoints', { token: a.token, body: { to: 'group', x: 10, y: 64, z: -5, dimension: 'minecraft:overworld' } })).data.error, 'no_group');

    /* Gruppen: nur Freunde einladen, beitreten mit Einladung, Chat und Sprache nur an Mitglieder */
    assert.strictEqual((await api('POST', '/api/mc/group/invite', { token: a.token, body: { uuid: b.uuid } })).data.error, 'no_group');
    let group = (await api('POST', '/api/mc/group', { token: a.token, body: { name: 'Crew', color: '#ff3b50' } })).data;
    assert.deepStrictEqual([group.group.name, group.group.color, group.group.members.length], ['Crew', '#ff3b50', 1]);
    assert.strictEqual((await api('POST', '/api/mc/group/invite', { token: a.token, body: { uuid: 'f'.repeat(32) } })).status, 403);
    await api('POST', '/api/mc/group/invite', { token: a.token, body: { uuid: b.uuid } });
    assert.strictEqual((await wb.next('group-invite')).name, 'Crew');
    const invites = (await api('GET', '/api/mc/group', { token: b.token })).data.invites;
    assert.deepStrictEqual(invites.map((i) => [i.name, i.from]), [['Crew', ALICE.name]]);
    assert.strictEqual((await api('POST', '/api/mc/group/join', { token: b.token, body: { id: 'nope' } })).status, 404);
    group = (await api('POST', '/api/mc/group/join', { token: b.token, body: { id: invites[0].id } })).data;
    assert.deepStrictEqual(group.group.members.map((m) => m.name), [ALICE.name, 'Bob_2']);
    await wa.next('group-changed');
    wb.send({ type: 'group-chat', text: '  hallo crew  ' });
    assert.deepStrictEqual(await wa.next('group-chat').then((m) => [m.name, m.text]), ['Bob_2', 'hallo crew']);
    wa.ws.send(Buffer.from([1, 2, 3, 4]), { binary: true });
    await settle();
    assert.strictEqual(wb.voice.length, 1);
    assert.deepStrictEqual([wb.voice[0].toString('latin1', 0, 36), [...wb.voice[0].subarray(36)]], [a.uuid, [1, 2, 3, 4]]);
    assert.strictEqual(wa.voice.length, 0, 'eigene Sprache kommt nicht zurück');
    const sent = await api('POST', '/api/mc/waypoints', { token: a.token, body: { to: 'group', x: 5, y: 70, z: 5, dimension: 'minecraft:overworld', label: 'Base' } });
    assert.strictEqual(sent.status, 201);
    assert.deepStrictEqual(await wb.next('waypoint').then((m) => [m.name, m.label]), [ALICE.name, 'Base']);
    assert.strictEqual((await api('POST', '/api/mc/waypoints', { token: a.token, body: { to: 'group', x: 1e12, y: 0, z: 0, dimension: 'minecraft:overworld' } })).status, 400);
    await api('DELETE', `/api/mc/waypoints/${sent.data.id}`, { token: a.token });
    assert.strictEqual((await api('GET', '/api/mc/waypoints', { token: b.token })).data.waypoints.length, 1, 'nur der Empfänger löscht');
    await api('DELETE', `/api/mc/waypoints/${sent.data.id}`, { token: b.token });
    assert.strictEqual((await api('GET', '/api/mc/waypoints', { token: b.token })).data.waypoints.length, 0);
    /* Voller Posteingang: der älteste Punkt weicht dem neuen; schnelle Punkte werden gemeldet, aber nicht gespeichert */
    const oldPoint = JSON.stringify({ x: 0, y: 0, z: 0, dimension: 'minecraft:overworld', server: '', label: 'old' });
    for (let i = 0; i < 50; i++) await server.db.query('INSERT INTO waypoints (id, from_uuid, to_uuid, data, created) VALUES ($1, $2, $3, $4, $5)', [`f${i}`, a.uuid, b.uuid, oldPoint, Date.now() - 60e3 + i]);
    for (const label of ['quick', 'Neu']) {
      await api('POST', '/api/mc/waypoints', { token: a.token, body: { to: 'group', x: 1, y: 2, z: 3, dimension: 'minecraft:overworld', label } });
      assert.strictEqual((await wb.next('waypoint')).label, label);
    }
    const full = (await api('GET', '/api/mc/waypoints', { token: b.token })).data.waypoints;
    assert.deepStrictEqual([full.length, full[0].id, full.at(-1).label], [50, 'f1', 'Neu']);
    await server.db.query('DELETE FROM waypoints WHERE to_uuid = $1', [b.uuid]);
    /* Inventar: erst wenn ein Gruppenmitglied zuschaut */
    wa.send({ type: 'inventory', items: [{ slot: 0, id: 'minecraft:stone', count: 3 }] });
    await settle();
    assert.strictEqual(wb.inbox.some((m) => m.type === 'inventory'), false);
    wb.send({ type: 'inv-watch', uuid: a.uuid, on: true });
    assert.strictEqual((await wa.next('inv-wanted')).count, 1);
    wa.send({ type: 'inventory', items: [{ slot: 0, id: '<script>', count: 3 }] });
    wa.send({ type: 'inventory', items: [{ slot: 36, id: 'minecraft:diamond_boots', count: 1, damage: 12 }] });
    assert.deepStrictEqual((await wb.next('inventory')).items, [{ slot: 36, id: 'minecraft:diamond_boots', count: 1, damage: 12 }]);
    group = (await api('POST', '/api/mc/group/leave', { token: a.token })).data;
    assert.strictEqual((await wa.next('inv-wanted')).count, 0, 'nach dem Austritt schaut niemand mehr zu');
    assert.strictEqual(group.group, null);
    const left = (await api('GET', '/api/mc/group', { token: b.token })).data.group;
    assert.deepStrictEqual([left.owner, left.members.length], [b.uuid, 1], 'Besitz geht weiter');
    wa.ws.send(Buffer.from([9]), { binary: true });
    await settle();
    assert.strictEqual(wb.voice.length, 1, 'nach dem Austritt keine Sprache mehr');
    await api('POST', '/api/mc/group/leave', { token: b.token });

    /* Skins: nur gültige 64×64, nur für Freunde */
    assert.strictEqual((await api('PUT', '/api/mc/skin', { token: a.token, body: { png: png(32, 32).toString('base64') } })).status, 400);
    assert.strictEqual((await api('PUT', '/api/mc/skin', { token: a.token, body: { png: Buffer.from('kein png').toString('base64') } })).status, 400);
    assert.strictEqual((await api('PUT', '/api/mc/skin', { token: a.token, body: { png: png().toString('base64'), model: 'slim' } })).status, 200);
    const wa2 = socket(base, a.token);

    const skin = await api('GET', `/api/players/${a.uuid}/skin`, { token: b.token });
    assert.deepStrictEqual([skin.status, skin.headers.get('x-skin-model'), skin.buffer.equals(png())], [200, 'slim', true]);
    await api('DELETE', `/api/mc/friends/${a.uuid}`, { token: b.token });
    assert.strictEqual((await api('GET', `/api/players/${a.uuid}/skin`, { token: b.token })).status, 404);

    /* Abmeldung meldet Freunde ab */
    wa.ws.close();
    wa2.ws.close();
    await settle();
    wb.ws.close();

    /* Berichte */
    const zip = Buffer.concat([Buffer.from([0x50, 0x4b, 3, 4]), Buffer.alloc(30)]);
    assert.strictEqual((await api('POST', '/api/reports', { raw: Buffer.from('x'.repeat(40)), headers: { 'Content-Type': 'application/zip' } })).status, 400);
    const report = await api('POST', '/api/reports', { raw: zip, headers: { 'Content-Type': 'application/zip' } });
    assert.strictEqual(report.status, 201);
    assert.strictEqual((await api('GET', '/api/admin/reports')).status, 404);
    assert.strictEqual((await api('GET', '/api/admin/reports', { headers: { 'x-admin-token': 'admin-test' } })).data.reports.length, 1);
    assert.ok((await api('GET', `/api/admin/reports/${report.data.id}`, { headers: { 'x-admin-token': 'admin-test' } })).buffer.equals(zip));

    /* Widerruf */
    assert.strictEqual((await api('POST', '/api/withdrawal', { body: { name: 'A', email: 'falsch', contract: 'x' } })).status, 400);
    const withdrawal = await api('POST', '/api/withdrawal', { body: { name: 'Alice', email: 'a@example.com', contract: 'Tarif 30 Tage' } });
    assert.strictEqual(withdrawal.status, 201);
    assert.ok(withdrawal.data.id && withdrawal.data.received > 0);
    assert.strictEqual((await api('GET', '/api/admin/withdrawals')).status, 404);
    assert.strictEqual((await api('GET', '/api/admin/withdrawals', { headers: { 'x-admin-token': 'admin-test' } })).data.withdrawals.length, 1);
    for (const page of ['impressum', 'datenschutz', 'agb', 'widerruf', 'lizenzen']) assert.strictEqual((await api('GET', `/${page}.html`)).status, 200, page);
    assert.strictEqual((await api('GET', '/assets/licenses/Apache-2.0.txt')).status, 200);

    /* Freunde fürs Website-Konto, Minecraft-Konto über Microsoft-Token verknüpfen */
    const friendsView = (await api('GET', '/api/me/friends', { token: web })).data.players;
    assert.deepStrictEqual(friendsView.map((p) => [p.name, Array.isArray(p.friends), p.online]), [['Alice_1', true, false]]);
    assert.strictEqual((await api('POST', '/api/me/minecraft', { token: web, body: { token: 'falsch' } })).status, 401);
    const linkedMs = await api('POST', '/api/me/minecraft', { token: web, body: { token: 'mc-token-carol' } });
    assert.deepStrictEqual(linkedMs.data.players.map((p) => p.name).sort(), ['Alice_1', 'Carol_3']);

    /* Kontaktformular */
    assert.strictEqual((await api('POST', '/api/contact', { body: { name: 'A', email: 'falsch', message: 'x' } })).status, 400);
    assert.strictEqual((await api('POST', '/api/contact', { body: { name: 'A', email: 'a@example.com', message: 'x'.repeat(3001) } })).status, 400);
    assert.strictEqual((await api('POST', '/api/contact', { body: { name: 'Alice', email: 'a@example.com', message: 'Hallo' } })).status, 201);
    assert.strictEqual((await api('GET', '/api/admin/contacts')).status, 404);
    assert.deepStrictEqual((await api('GET', '/api/admin/contacts', { headers: { 'x-admin-token': 'admin-test' } })).data.contacts.map((c) => c.message), ['Hallo']);

    /* Update-Verzeichnis */
    assert.strictEqual((await api('GET', '/api/updates/manifest')).status, 404);
    fs.writeFileSync(manifestFile, '{"payload":"x","signature":"y"}');
    assert.strictEqual((await api('GET', '/api/updates/manifest')).data.payload, 'x');

    /* Downloads unter /releases: ganze Dateien und in Teilen abgelegte werden als eine Datei geliefert */
    const releaseDir = path.join(config.siteDir, 'releases', 'v0.0.0-test');
    fs.mkdirSync(releaseDir, { recursive: true });
    try {
      fs.writeFileSync(path.join(releaseDir, 'a.jar'), 'ganz');
      fs.writeFileSync(path.join(releaseDir, 'Setup.exe.part1'), 'Teil-1|');
      fs.writeFileSync(path.join(releaseDir, 'Setup.exe.part2'), 'Teil-2');
      const whole = await fetch(`${base}/releases/v0.0.0-test/a.jar`);
      assert.strictEqual(await whole.text(), 'ganz');
      const joined = await fetch(`${base}/releases/v0.0.0-test/Setup.exe`);
      assert.deepStrictEqual([joined.status, joined.headers.get('content-length'), await joined.text()], [200, '13', 'Teil-1|Teil-2']);
      assert.strictEqual((await fetch(`${base}/releases/v0.0.0-test/fehlt.exe`)).status, 404);
      assert.strictEqual((await fetch(`${base}/releases/v0.0.0-test/..%2f..%2fserver%2fpackage.json`)).status >= 400, true);
    } finally {
      fs.rmSync(releaseDir, { recursive: true, force: true });
    }

    /* Stripe: Sitzung anlegen, Gutschrift nur mit gültiger Signatur und genau einmal */
    Object.assign(config, { beta: false, stripeKey: 'sk_test_fake', stripeWebhookSecret: 'whsec_fake', stripeApi: fake.url, publicUrl: 'https://wv.example' });
    assert.strictEqual((await buy({ kind: 'item', id: 'pack_heart', termsAccepted: true })).data.error, 'waiver_required');
    const pay = await buy({ ...ok, kind: 'item', id: 'pack_heart' });
    assert.ok(pay.data.url.startsWith('https://checkout.stripe.test/'));
    assert.strictEqual(fake.stripe.requests[0].form.get('line_items[0][price_data][unit_amount]'), '39');
    assert.strictEqual((await api('GET', '/api/me', { token: web })).data.owned.includes('pack_heart'), false, 'vor der Zahlung nichts');
    const event = JSON.stringify({ type: 'checkout.session.completed', data: { object: { id: pay.data.url.split('/').pop(), payment_status: 'paid' } } });
    const sign = (secret, t = Math.floor(Date.now() / 1000)) => `t=${t},v1=${crypto.createHmac('sha256', secret).update(`${t}.${event}`).digest('hex')}`;
    const hook = (signature) => api('POST', '/api/shop/webhook', { raw: event, headers: { 'Content-Type': 'application/json', 'stripe-signature': signature } });
    assert.strictEqual((await hook(sign('falsch'))).status, 400);
    assert.strictEqual((await hook(sign('whsec_fake', 1000))).status, 400, 'alte Signatur');
    assert.strictEqual((await hook(sign('whsec_fake'))).status, 200);
    assert.strictEqual((await hook(sign('whsec_fake'))).status, 200);
    const after = (await api('GET', '/api/me', { token: web })).data;
    assert.strictEqual(after.owned.filter((i) => i === 'pack_heart').length, 1);
    assert.strictEqual(after.purchases.filter((p) => p.ref === 'pack_heart').length, 1);
    /* Promo-Codes: prüfen, rabattierter Betrag bei Stripe, 100 % ohne Zahlung, unbekannter Code bricht ab */
    config.promoCodes = new Map([['HALB', 50], ['GRATIS', 100]]);
    const check = (body) => api('POST', '/api/shop/promo', { token: web, body });
    assert.strictEqual((await check({ code: 'nope', kind: 'item', id: 'pack_moon' })).status, 404);
    assert.deepStrictEqual((await check({ code: 'halb', kind: 'plan', id: 'd30' })).data, { code: 'HALB', percent: 50, original: 199, cents: 100 });
    assert.strictEqual((await check({ code: 'halb', kind: 'item', id: 'pack_moon' })).data.cents, 39, 'unter der Stripe-Grenze kein Rabatt, nie über dem Preis');
    assert.strictEqual((await buy({ ...ok, kind: 'item', id: 'pack_moon', promo: 'falsch' })).data.error, 'invalid_code');
    await buy({ ...ok, kind: 'plan', id: 'd30', promo: 'Halb' });
    assert.strictEqual(fake.stripe.requests.at(-1).form.get('line_items[0][price_data][unit_amount]'), '100');
    assert.strictEqual((await buy({ ...ok, kind: 'item', id: 'pack_moon', promo: 'GRATIS' })).data.done, true);
    assert.ok((await api('GET', '/api/me', { token: web })).data.owned.includes('pack_moon'));
    config.promoCodes = new Map();
    Object.assign(config, { stripeKey: '', stripeWebhookSecret: '' });
    assert.strictEqual((await buy({ ...ok, kind: 'item', id: 'pack_bolt' })).data.error, 'payments_disabled');

    /* Auskunft und Löschung */
    assert.strictEqual((await api('GET', '/api/me/export', { token: web })).data.players.length, 2); // Alice_1 und das per Microsoft verknüpfte Carol_3
    assert.strictEqual((await api('DELETE', '/api/me', { token: web, body: { password: 'falsch-12345' } })).status, 403);
    assert.strictEqual((await api('DELETE', '/api/me', { token: web, body: { password: reg.password } })).status, 200);
    assert.strictEqual((await api('GET', '/api/me', { token: web })).status, 401);
    assert.strictEqual((await api('POST', '/api/auth/login', { body: reg })).status, 401);
    assert.strictEqual((await api('GET', '/api/mc/me', { token: a.token })).status, 401);

    /* Anmeldeversuche sind begrenzt */
    let last = 0;
    for (let i = 0; i < 25; i++) last = (await api('POST', '/api/auth/login', { body: { email: 'x@y.de', password: 'aaaaaaaaaa' } })).status;
    assert.strictEqual(last, 429);
  } finally {
    await server.close();
    await fake.close();
    fs.rmSync(dir, { recursive: true, force: true });
  }
}

test('Launcher-Konten: Anfrage, Gruppe, Wegpunkt, Inventar', async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'wv-server-'));
  const server = await createApp(makeConfig({ DB_FILE: path.join(dir, 'test.db'), PAYMENTS: 'beta' }));
  try { await require('./friends-flow.js')(await listen(server.server)); } finally {
    await server.close();
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

test('API mit SQLite', () => scenario(undefined, 'sqlite'));

test('API mit PostgreSQL (PGlite)', async () => {
  const { PGlite } = await import('@electric-sql/pglite');
  await scenario(new PGlite(), 'postgres');
});

/* Beta (PAYMENTS=beta): jedes Konto hat einen Tarif ohne Kauf; Cosmetics erst nach kostenloser Freischaltung */
test('Beta schaltet Tarif frei, Cosmetics erst nach Freischaltung', async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'wv-beta-'));
  const app = await createApp(makeConfig({ DB_FILE: path.join(dir, 'beta.db'), PAYMENTS: 'beta' }));
  const base = await listen(app.server);
  const api = client(base);
  try {
    const { token } = (await api('POST', '/api/auth/register', { body: { email: 'b@example.com', name: 'Bea', password: 'geheim-12345', termsAccepted: true } })).data;
    const me = (await api('GET', '/api/me', { token })).data;
    assert.strictEqual(me.plan.id, 'life');
    assert.deepStrictEqual(me.owned, [], 'nichts Gewähltes, nichts im Spiel');
    const item = require('../src/catalog.js').SHOP[0].id;
    assert.strictEqual((await api('POST', '/api/shop/checkout', { token, body: { kind: 'item', id: item, termsAccepted: true } })).status, 200);
    assert.deepStrictEqual((await api('GET', '/api/me', { token })).data.owned, [item]);
    assert.strictEqual((await api('POST', '/api/me/configs', { token, body: { name: 'X', modules: ['hud'] } })).status, 201, 'Cloud-Configs ohne Kauf');
  } finally {
    await app.close();
    require('../src/payments.js').configure({}); // andere Tests laufen ohne Beta
    fs.rmSync(dir, { recursive: true, force: true });
  }
});
