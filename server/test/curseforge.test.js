const test = require('node:test');
const assert = require('node:assert/strict');
const express = require('express');
const curseForge = require('../src/curseforge');

async function ask(key, upstream, path) {
  const app = express().use('/api', curseForge(key, upstream));
  const server = await new Promise((resolve) => { const s = app.listen(0, '127.0.0.1', () => resolve(s)); });
  try {
    const response = await fetch(`http://127.0.0.1:${server.address().port}/api/curseforge/${path}`);
    return [response.status, await response.json()];
  } finally { server.close(); }
}

test('CurseForge: key stays on the server, only Fabric mods, only known fields', async () => {
  let seen;
  const upstream = (body) => async (url, options) => { seen = { url: new URL(url), key: options.headers['x-api-key'] }; return Response.json(body); };
  const mod = { id: 7, slug: 'jei', name: 'JEI', summary: 's', downloadCount: 5, authors: [{ name: 'mezz' }], logo: { thumbnailUrl: 'i' }, links: { websiteUrl: 'w' }, secret: 1 };
  const card = { id: '7', slug: 'jei', title: 'JEI', text: 's', author: 'mezz', downloads: 5, icon: 'i', page: 'w' };
  assert.deepEqual(await ask('fixture', upstream({ data: [mod], pagination: { index: 20, resultCount: 1, totalCount: 30 } }), 'search?q=a%26gameId%3D1&version=1.21.11&offset=20'), [200, { hits: [card], more: true }]);
  assert.equal(seen.key, 'fixture');
  assert.deepEqual(['gameId', 'modLoaderType', 'gameVersion', 'searchFilter', 'index'].map((k) => seen.url.searchParams.get(k)), ['432', '4', '1.21.11', 'a&gameId=1', '20']);
  assert.deepEqual(await ask('fixture', upstream({ data: mod }), 'mods/7'), [200, card]);
  const file = { isAvailable: true, fileName: 'a.jar', displayName: 'A 1.0', downloadUrl: null, fileLength: 3, releaseType: 2, hashes: [{ algo: 1, value: 'AB' }], dependencies: [{ modId: 9, relationType: 3 }, { modId: 8, relationType: 2 }] };
  assert.deepEqual(await ask('fixture', upstream({ data: [file, { ...file, isAvailable: false }] }), 'mods/7/files?version=1.21.11'),
    [200, { files: [{ name: 'a.jar', title: 'A 1.0', url: '', size: 3, release: false, sha1: 'ab', md5: '', deps: ['9'] }] }]);
  assert.equal((await ask('fixture', upstream({}), 'mods/7x'))[0], 400);
  assert.equal((await ask('fixture', upstream({}), 'search?version=x'))[0], 400);
  assert.deepEqual(await ask('fixture', async () => new Response('key fixture', { status: 403 }), 'mods/7'), [502, { error: 'unavailable' }]);
  assert.deepEqual(await ask('', upstream({}), 'mods/7'), [503, { error: 'not_configured' }]);
});
