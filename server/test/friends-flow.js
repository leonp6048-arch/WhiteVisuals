'use strict';
/* Der ganze Weg zweier Launcher-Konten: Freundschaft, Gruppe, Wegpunkt, Inventar, Löschen.
   Läuft im Test gegen den Node-Server und von Hand gegen den Worker: node server/test/friends-flow.js http://127.0.0.1:8787 */
const assert = require('node:assert');
const crypto = require('node:crypto');
const WebSocket = require('ws');

module.exports = async function flow(base) {
  const api = async (method, route, token, body) => {
    const response = await fetch(base + route, { method, headers: { ...(token && { Authorization: `Bearer ${token}` }), ...(body && { 'Content-Type': 'application/json' }) }, body: body && JSON.stringify(body) });
    return { status: response.status, ...await response.json() };
  };
  const connect = (token, game) => new Promise((resolve, reject) => {
    const ws = new WebSocket(`${base.replace('http', 'ws')}/ws`), inbox = [], waiting = [];
    const timer = setTimeout(() => reject(new Error('keine Verbindung')), 8000);
    ws.on('message', (data, binary) => {
      const message = binary ? { type: 'voice', data } : JSON.parse(data);
      if (message.type === 'ready') { clearTimeout(timer); send({ type: 'status', server: null, game }); resolve({ ws, next, send }); }
      const i = waiting.findIndex((w) => w.fits(message));
      if (i >= 0) waiting.splice(i, 1)[0].resolve(message); else inbox.push(message);
    });
    const send = (m) => ws.send(JSON.stringify(m));
    const next = (type, match = () => true) => new Promise((ok, no) => {
      const fits = (m) => m.type === type && match(m), i = inbox.findIndex(fits);
      if (i >= 0) return ok(inbox.splice(i, 1)[0]);
      setTimeout(() => no(new Error(`keine Nachricht „${type}“`)), 5000).unref();
      waiting.push({ fits, resolve: ok });
    });
    ws.on('open', () => send({ type: 'auth', token }));
    ws.on('error', reject);
  });

  const tag = crypto.randomBytes(4).toString('hex'), password = crypto.randomBytes(12).toString('hex');
  const make = async (name) => {
    const created = await api('POST', '/api/auth/register', null, { name, password, termsAccepted: true });
    assert.strictEqual(created.status, 201, created.error);
    assert.strictEqual(created.me.email, null);
    return { web: created.token, ...await api('POST', '/api/me/player', created.token) };
  };
  const a = await make(`Ann_${tag}`), b = await make(`Ben_${tag}`);
  const twice = await api('POST', '/api/auth/register', null, { name: a.name.toUpperCase(), password, termsAccepted: true });
  assert.deepStrictEqual([twice.status, twice.error], [409, 'exists'], 'ein Name, ein Konto');
  assert.strictEqual((await api('POST', '/api/auth/login', null, { login: a.name, password: `${password}x` })).status, 401);
  assert.strictEqual((await api('POST', '/api/auth/login', null, { login: a.name, password })).status, 200);
  assert.strictEqual((await api('GET', '/api/mc/friends', a.web)).status, 401, 'Konto-Token gilt nicht als Spiel-Token');

  const wa = await connect(a.token, 'AnnInGame'), wb = await connect(b.token, b.name);
  assert.strictEqual((await api('POST', '/api/mc/friends/request', a.token, { name: 'Gibt_es_nicht' })).error, 'unknown_player');
  assert.strictEqual((await api('POST', '/api/mc/friends/request', a.token, { name: b.name.toLowerCase() })).friends[0].state, 'outgoing');
  await wb.next('friends-changed');
  assert.strictEqual((await api('GET', '/api/mc/friends', b.token)).friends[0].state, 'incoming');
  const friend = (await api('POST', '/api/mc/friends/accept', b.token, { uuid: a.uuid })).friends[0];
  assert.deepStrictEqual([friend.state, friend.online, friend.game], ['accepted', true, 'AnnInGame']);

  const point = { to: 'group', x: 10, y: 64, z: -5, dimension: 'minecraft:overworld', label: 'home' };
  assert.strictEqual((await api('POST', '/api/mc/waypoints', a.token, point)).error, 'no_group');
  await api('POST', '/api/mc/group', a.token, { name: 'Crew', color: '#4dffb5' });
  await api('POST', '/api/mc/group/invite', a.token, { uuid: b.uuid });
  await wb.next('group-invite');
  const invite = (await api('GET', '/api/mc/group', b.token)).invites[0];
  assert.strictEqual((await api('POST', '/api/mc/group/join', b.token, { id: invite.id })).group.members.length, 2);
  assert.strictEqual((await api('POST', '/api/mc/waypoints', a.token, point)).status, 201);
  assert.deepStrictEqual(await wb.next('waypoint').then((m) => [m.name, m.x, m.z, m.label]), [a.name, 10, -5, 'home']);

  const items = [{ slot: 0, id: 'minecraft:totem_of_undying', count: 1, damage: 0 }, { slot: 38, id: 'minecraft:netherite_chestplate', count: 1, damage: 3 }, { slot: 40, id: 'minecraft:shield', count: 1, damage: 0 }];
  wb.send({ type: 'inv-watch', uuid: a.uuid, on: true });
  await wa.next('inv-wanted', (m) => m.count === 1);
  wa.send({ type: 'inventory', items, selected: 3 });
  assert.deepStrictEqual(await wb.next('inventory').then((m) => [m.items, m.selected]), [items, 3]);

  await api('POST', '/api/mc/group/leave', b.token);
  await wa.next('inv-wanted', (m) => m.count === 0);
  assert.strictEqual((await api('GET', '/api/mc/waypoints', b.token)).waypoints.length, 0, 'ohne Gruppe keine Wegpunkte');
  await api('DELETE', `/api/mc/friends/${a.uuid}`, b.token);
  assert.strictEqual((await api('GET', '/api/mc/friends', a.token)).friends.length, 0);
  wa.ws.close();
  wb.ws.close();
  for (const who of [a, b]) assert.strictEqual((await api('DELETE', '/api/me', who.web, { password })).status, 200);
  assert.strictEqual((await api('POST', '/api/auth/login', null, { login: a.name, password })).status, 401);
};

if (require.main === module) module.exports(process.argv[2]).then(() => { console.log('ok'); process.exit(0); }, (error) => { console.error(error); process.exit(1); });
