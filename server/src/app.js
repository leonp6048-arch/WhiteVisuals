'use strict';
const express = require('express');
const fs = require('node:fs');
const http = require('node:http');
const path = require('node:path');
const crypto = require('node:crypto');
const { openDb } = require('./db.js');
const { createHub } = require('./realtime.js');
const S = require('./security.js');
const payments = require('./payments.js');
const webRoutes = require('./routes-web.js');
const mcRoutes = require('./routes-mc.js');
const { version } = require('../package.json');

/* Nur diese Dateien und Ordner der Website werden ausgeliefert, nie server/, launcher/ oder mod/ */
const SITE_FILES = ['index.html', 'impressum.html', 'datenschutz.html', 'agb.html', 'widerruf.html', 'lizenzen.html'];
const SITE_DIRS = ['css', 'js', 'assets', 'downloads', 'releases'];
const REPORT_LIMIT = 3 * 1024 * 1024;

async function createApp(config, { injectedDb, heartbeat } = {}) {
  const db = await openDb(config, injectedDb);
  payments.configure(config);
  const hub = createHub(db, { heartbeat });
  const app = express();
  app.disable('x-powered-by');
  app.set('trust proxy', 1); // Render und andere Hoster stellen einen Proxy davor

  app.use((req, res, next) => {
    res.set({ 'X-Content-Type-Options': 'nosniff', 'X-Frame-Options': 'DENY', 'Referrer-Policy': 'no-referrer' });
    if (config.production) res.set('Strict-Transport-Security', 'max-age=31536000');
    const origin = req.get('origin');
    if (origin && config.corsOrigins.includes(origin)) {
      res.set({ 'Access-Control-Allow-Origin': origin, 'Access-Control-Allow-Headers': 'Authorization, Content-Type', 'Access-Control-Allow-Methods': 'GET, POST, PUT, DELETE', Vary: 'Origin' });
      if (req.method === 'OPTIONS') return res.sendStatus(204);
    }
    next();
  });

  /* Stripe braucht den unveränderten Körper für die Signatur */
  app.post('/api/shop/webhook', express.raw({ type: '*/*', limit: '256kb' }), async (req, res) => {
    if (!Buffer.isBuffer(req.body) || !payments.verifySignature(req.body, req.get('stripe-signature'), config.stripeWebhookSecret)) return res.status(400).json({ error: 'signature' });
    const userId = await payments.webhook(db, JSON.parse(req.body.toString('utf8')));
    if (userId) await hub.ownedChanged(userId);
    res.json({ received: true });
  });

  /* Absturz- und Protokollberichte aus dem Launcher (nur auf Knopfdruck, ohne Zugangsdaten) */
  app.post('/api/reports', S.rateLimit(5, 60 * 60e3), express.raw({ type: 'application/zip', limit: REPORT_LIMIT }), async (req, res) => {
    if (!Buffer.isBuffer(req.body) || req.body.length < 22 || req.body.readUInt32LE(0) !== 0x04034b50) return res.status(400).json({ error: 'zip' });
    await db.query('DELETE FROM reports WHERE created < $1', [Date.now() - 30 * 86400e3]);
    const total = await db.one('SELECT COUNT(*) AS n FROM reports');
    if (Number(total.n) >= 200) return res.status(503).json({ error: 'full' });
    const id = S.randomId(6);
    await db.query('INSERT INTO reports (id, created, size, data) VALUES ($1, $2, $3, $4)', [id, Date.now(), req.body.length, req.body.toString('base64')]);
    res.status(201).json({ id });
  });

  const admin = (req, res, next) => {
    const given = Buffer.from(S.sha256(req.get('x-admin-token') || ''));
    if (!config.adminToken || !crypto.timingSafeEqual(given, Buffer.from(S.sha256(config.adminToken)))) return res.status(404).json({ error: 'not_found' });
    next();
  };
  app.get('/api/admin/reports', S.rateLimit(30, 60e3), admin, async (req, res) => res.json({ reports: await db.query('SELECT id, created, size FROM reports ORDER BY created DESC') }));
  app.get('/api/admin/reports/:id', S.rateLimit(30, 60e3), admin, async (req, res) => {
    const row = await db.one('SELECT data FROM reports WHERE id = $1', [String(req.params.id)]);
    if (!row) return res.status(404).json({ error: 'not_found' });
    res.set('Content-Disposition', `attachment; filename="report-${String(req.params.id).replace(/[^0-9a-f]/g, '')}.zip"`).type('application/zip').send(Buffer.from(row.data, 'base64'));
  });

  app.use('/api', express.json({ limit: '64kb' }), S.rateLimit(600, 60e3));

  app.get('/api/funtime/events', S.rateLimit(30, 60e3), require('./funtime').eventFeed(process.env.FUNTIME_TOKEN));
  app.get('/api/health', async (req, res) => {
    await db.query('SELECT 1 AS ok');
    res.json({ ok: true, name: 'whitevisuals', version, db: db.kind, payments: payments.mode(config) });
  });

  /* Update-Verzeichnis: signierte Datei, die tools/release.js erzeugt (siehe launcher/) */
  app.get('/api/updates/manifest', (req, res) => {
    fs.readFile(config.manifestFile, 'utf8', (error, text) => {
      if (error) return res.status(404).json({ error: 'no_manifest' });
      res.set('Cache-Control', 'no-cache').type('application/json').send(text);
    });
  });

  /* „Vertrag widerrufen“ (§ 356a BGB): speichern und Eingang mit Zeitpunkt bestätigen.
     shortcut: keine automatische E-Mail; Eingänge unter /api/admin/withdrawals abrufen und bestätigen, bis ein Mail-Dienst angebunden ist. */
  app.post('/api/withdrawal', S.rateLimit(5, 60 * 60e3), async (req, res) => {
    const name = S.str(req.body?.name, 100)?.trim();
    const email = S.str(req.body?.email, 120)?.trim();
    const contract = S.str(req.body?.contract, 1000)?.trim();
    if (!name || !contract || !email || !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) return res.status(400).json({ error: 'fields' });
    const id = S.randomId(8);
    const received = Date.now();
    await db.query('INSERT INTO withdrawals (id, received, name, email, contract) VALUES ($1, $2, $3, $4, $5)', [id, received, name, email, contract]);
    console.log(`Widerruf eingegangen: ${id} – bitte bestätigen (GET /api/admin/withdrawals)`);
    res.status(201).json({ id, received });
  });
  app.get('/api/admin/withdrawals', S.rateLimit(30, 60e3), admin, async (req, res) => res.json({ withdrawals: await db.query('SELECT * FROM withdrawals ORDER BY received DESC') }));

  /* Kontaktformular im Impressum.
     shortcut: keine E-Mail-Weiterleitung; Eingänge regelmäßig unter /api/admin/contacts abrufen, bis ein Mail-Dienst angebunden ist. */
  app.post('/api/contact', S.rateLimit(5, 60 * 60e3), async (req, res) => {
    const name = S.str(req.body?.name, 100)?.trim();
    const email = S.str(req.body?.email, 120)?.trim();
    const message = S.str(req.body?.message, 3000)?.trim();
    if (!name || !message || !email || !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) return res.status(400).json({ error: 'fields' });
    await db.query('DELETE FROM contacts WHERE received < $1', [Date.now() - 180 * 86400e3]);
    const total = await db.one('SELECT COUNT(*) AS n FROM contacts');
    if (Number(total.n) >= 500) return res.status(503).json({ error: 'full' });
    const id = S.randomId(8);
    const received = Date.now();
    await db.query('INSERT INTO contacts (id, received, name, email, message) VALUES ($1, $2, $3, $4, $5)', [id, received, name, email, message]);
    console.log(`Kontaktanfrage eingegangen: ${id} (GET /api/admin/contacts)`);
    res.status(201).json({ id, received });
  });
  app.get('/api/admin/contacts', S.rateLimit(30, 60e3), admin, async (req, res) => res.json({ contacts: await db.query('SELECT * FROM contacts ORDER BY received DESC') }));

  app.use('/api', webRoutes(db, config, hub), mcRoutes(db, config, hub), require('./curseforge')(process.env.CURSEFORGE_API_KEY));
  app.use('/api', (req, res) => res.status(404).json({ error: 'not_found' }));

  /* Große Downloads liegen im Repository in Teilen (GitHub nimmt höchstens 100 MB je Datei):
     releases/v0.1.0/AetherisClient-Setup.exe.part1, .part2 … werden als eine Datei ausgeliefert. */
  app.get(/^\/releases\/(v[\w.-]+)\/([\w.+-]+)$/, (req, res, next) => {
    const [folder, name] = [req.params[0], req.params[1]];
    const dir = path.join(config.siteDir, 'releases', folder);
    if (fs.existsSync(path.join(dir, name))) return next();
    const parts = [];
    for (let i = 1; fs.existsSync(path.join(dir, `${name}.part${i}`)); i++) parts.push(path.join(dir, `${name}.part${i}`));
    if (!parts.length) return next();
    res.set({ 'Content-Type': 'application/octet-stream', 'Content-Length': String(parts.reduce((sum, p) => sum + fs.statSync(p).size, 0)),
      'Content-Disposition': `attachment; filename="${name.replace("WhiteVisuals-Setup", "AetherisClient-Setup")}"`, 'Cache-Control': 'public, max-age=3600' });
    if (req.method === 'HEAD') return res.end();
    (function send(i) {
      if (i >= parts.length) return res.end();
      const stream = fs.createReadStream(parts[i]);
      stream.on('error', () => res.destroy());
      stream.on('end', () => send(i + 1));
      stream.pipe(res, { end: false });
    })(0);
  });

  for (const dir of SITE_DIRS) app.use(`/${dir}`, express.static(path.join(config.siteDir, dir), { index: false, dotfiles: 'ignore', fallthrough: false }));
  app.get('/', (req, res) => res.sendFile('index.html', { root: config.siteDir }));
  for (const file of SITE_FILES) app.get(`/${file}`, (req, res) => res.sendFile(file, { root: config.siteDir }));
  app.use((req, res) => res.status(404).type('text/plain').send('Not found'));

  app.use((error, req, res, next) => {
    const status = error.status || error.statusCode || (error instanceof SyntaxError ? 400 : 500);
    if (status >= 500) console.error(req.method, req.path, error);
    if (res.headersSent) return next(error);
    res.status(status).json({ error: status === 413 ? 'too_large' : status === 404 ? 'not_found' : status < 500 ? 'bad_request' : 'internal' });
  });

  const server = http.createServer(app);
  hub.attach(server);
  return {
    app, server, db, hub,
    async close() {
      hub.close();
      await new Promise((resolve) => { server.close(resolve); server.closeAllConnections(); });
      await db.close();
    },
  };
}

module.exports = { createApp };
