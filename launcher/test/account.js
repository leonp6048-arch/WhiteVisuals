/* Konto im Launcher: Server-Aufrufe, Sitzung, Übergabe an die Mod, Microsoft-Kette. Ohne Netz, mit falschen Antworten. */
'use strict';
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const account = require('../lib/account.js');
const microsoft = require('../lib/microsoft.js');
const { readRelease } = require('../lib/update.js');

const reply = (status, body) => ({ ok: status < 300, status, json: async () => body });

module.exports = async function check(root) {
  /* Server-Aufrufe: Anmeldung, abgelaufen, offline */
  const seen = [];
  const fake = async (url, options) => {
    seen.push([url, options.headers.Authorization]);
    if (url.endsWith('/api/auth/login')) return JSON.parse(options.body).password === 'richtig' ? reply(200, { token: 't'.repeat(40), me: { name: 'A' } }) : reply(401, { error: 'login' });
    if (url.endsWith('/api/me')) return reply(401, { error: 'unauthorized' });
    throw new Error('kein Netz');
  };
  assert.strictEqual((await account.call('https://wv.test', 'POST', '/api/auth/login', { body: { login: 'a', password: 'richtig' }, fetchImpl: fake })).me.name, 'A');
  await assert.rejects(account.call('https://wv.test', 'POST', '/api/auth/login', { body: { login: 'a', password: 'x' }, fetchImpl: fake }), { code: 'login' });
  await assert.rejects(account.call('https://wv.test', 'GET', '/api/me', { token: 'abc', fetchImpl: fake }), { code: 'expired' });
  assert.strictEqual(seen.at(-1)[1], 'Bearer abc');
  await assert.rejects(account.call('https://wv.test', 'GET', '/api/health', { fetchImpl: fake }), { code: 'offline' });
  await assert.rejects(account.call('', 'GET', '/api/health', { fetchImpl: fake }), { code: 'noServer' });

  /* Spielen nur mit aktivem Tarif */
  assert.strictEqual(account.mayPlay(null, Date.now(), true), false);
  assert.strictEqual(account.mayPlay({ plan: null }, Date.now(), true), false);
  assert.strictEqual(account.mayPlay({ plan: { id: 'life', start: 1, end: null } }, Date.now(), true), true);
  assert.strictEqual(account.mayPlay({ plan: { id: 'd30', start: 1, end: 2 } }, 3, true), false, 'abgelaufen');
  assert.strictEqual(account.mayPlay(null), true, 'Konten pausiert: Spielen ohne Anmeldung');

  /* Sitzung: verschlüsselt gespeichert, kaputte Datei = abgemeldet */
  const file = path.join(root, 'session.bin');
  const crypt = { encrypt: (s) => Buffer.from([...s].reverse().join('')), decrypt: (b) => [...b.toString()].reverse().join('') };
  const token = 'Tok_en-12345678901234567890';
  account.writeSession(file, token, crypt.encrypt);
  assert.ok(!fs.readFileSync(file, 'utf8').includes(token), 'nicht im Klartext');
  assert.strictEqual(account.readSession(file, crypt.decrypt), token);
  fs.writeFileSync(file, 'x');
  assert.strictEqual(account.readSession(file, crypt.decrypt), null);
  account.writeSession(file, null);
  assert.ok(!fs.existsSync(file));

  /* Übergabe an die Mod */
  const instance = path.join(root, 'acc-instance');
  account.writeOwned(instance, { name: 'A', owned: ['halo'] }, true);
  assert.deepStrictEqual(JSON.parse(fs.readFileSync(path.join(instance, 'whitevisuals', 'account.json'), 'utf8')), { owned: ['halo'], beta: true, name: 'A' });
  const player = { token: 't', uuid: 'u', name: 'A' };
  account.writeGameSession(instance, player);
  assert.deepStrictEqual(JSON.parse(fs.readFileSync(path.join(instance, 'whitevisuals', 'session.json'), 'utf8')), player);
  account.writeGameSession(instance, null);
  assert.ok(!fs.existsSync(path.join(instance, 'whitevisuals', 'session.json')), 'abgemeldet: keine alte Sitzung im Spiel');

  /* release.json: Microsoft-App nur mit gültiger Client-ID */
  const release = path.join(root, 'ms-release.json');
  fs.writeFileSync(release, JSON.stringify({ msClientId: '00000000402b5328' }));
  assert.strictEqual(readRelease(release).msClientId, '', 'keine fremde Kurz-ID');
  fs.writeFileSync(release, JSON.stringify({ msClientId: '12345678-90ab-cdef-1234-567890abcdef' }));
  assert.strictEqual(readRelease(release).msClientId, '12345678-90ab-cdef-1234-567890abcdef');

  /* Microsoft-Kette: ohne App aus, sonst Code → Token → Xbox → XSTS → Minecraft */
  await assert.rejects(microsoft.start(''), { code: 'msNotSetUp' });
  let polls = 0;
  const ms = async (url, options) => {
    const body = options.body;
    if (url === microsoft.URLS.device) return reply(200, { device_code: 'dev', user_code: 'ABC-123', verification_uri: 'https://microsoft.com/link', interval: 1, expires_in: 60 });
    if (url === microsoft.URLS.token) return ++polls < 2 ? reply(400, { error: 'authorization_pending' }) : reply(200, { access_token: 'ms' });
    if (url === microsoft.URLS.xbl) return reply(200, { Token: 'xbl' });
    if (url === microsoft.URLS.xsts) return JSON.parse(body).Properties.UserTokens[0] === 'xbl' ? reply(200, { Token: 'xsts', DisplayClaims: { xui: [{ uhs: 'u' }] } }) : reply(401, {});
    if (url === microsoft.URLS.minecraft) return JSON.parse(body).identityToken === 'XBL3.0 x=u;xsts' ? reply(200, { access_token: 'mc' }) : reply(403, {});
    throw new Error(url);
  };
  const device = await microsoft.start('id', ms);
  assert.strictEqual(device.userCode, 'ABC-123');
  assert.strictEqual(await microsoft.finish('id', device, { fetchImpl: ms, wait: async () => {} }), 'mc');
  assert.strictEqual(polls, 2);
  const notApproved = async (url, o) => (url === microsoft.URLS.minecraft ? reply(403, {}) : ms(url, o));
  polls = 5;
  await assert.rejects(microsoft.finish('id', device, { fetchImpl: notApproved, wait: async () => {} }), { code: 'msNotApproved' });
  const child = async (url, o) => (url === microsoft.URLS.xsts ? reply(401, { XErr: 2148916238 }) : ms(url, o));
  await assert.rejects(microsoft.finish('id', device, { fetchImpl: child, wait: async () => {} }), { code: 'msChild' });
  await assert.rejects(microsoft.finish('id', device, { fetchImpl: ms, wait: async () => {}, cancelled: () => true }), { code: 'msCancelled' });
};
