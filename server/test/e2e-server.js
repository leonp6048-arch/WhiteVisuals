'use strict';
/* Nur für den Mod-Test (mod/src/test/.../OnlineCheck.java): echter Server plus falsche Mojang-Prüfung.
   Aufruf: node e2e-server.js <port> <datenbankdatei> */
const http = require('node:http');
const crypto = require('node:crypto');
const makeConfig = require('../src/config.js');
const { createApp } = require('../src/app.js');

const joined = new Map();
const mojang = http.createServer((req, res) => {
  const url = new URL(req.url, 'http://x');
  const name = url.searchParams.get('name') || url.searchParams.get('username');
  const serverId = url.searchParams.get('serverId');
  if (url.pathname === '/join') {
    joined.set(serverId, { name, id: crypto.createHash('md5').update(name).digest('hex').replace(/^(.{12})./, '$14') });
    return res.writeHead(204).end();
  }
  const profile = joined.get(serverId);
  if (!profile || profile.name !== name) return res.writeHead(204).end();
  res.end(JSON.stringify(profile));
});

mojang.listen(0, '127.0.0.1', async () => {
  const fake = `http://127.0.0.1:${mojang.address().port}`;
  const config = makeConfig({ DB_FILE: process.argv[3], SESSION_SERVER: fake, DEMO_PAYMENTS: '1' });
  const app = await createApp(config);
  app.server.listen(Number(process.argv[2]), '127.0.0.1', () => console.log(`READY ${fake}`));
});
process.stdin.on('end', () => process.exit(0)).resume(); // endet mit dem Test
