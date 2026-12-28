'use strict';
/* Mod: Anmeldung über Mojangs Sitzungsprüfung (kein Passwort, kein Token an uns), Look, Skin, Freunde, Wegpunkte */
const express = require('express');
const S = require('./security.js');
const P = require('./players.js');
const { cleanLook, publish } = require('./catalog.js');
const configs = require('./configs.js');
const groups = require('./groups.js');

const MAX_FRIENDS = 200;
const MAX_INBOX = 50;
const WAYPOINT_DAYS = 7;

module.exports = function mcRoutes(db, config, hub) {
  const router = express.Router();
  const auth = S.requireAuth(db, 'mc');
  const byPlayer = (limit, windowMs) => S.rateLimit(limit, windowMs, (r) => r.subject);
  const challenges = new Map(); // serverId -> { name, expires }
  const playerOf = (uuid) => db.one('SELECT * FROM players WHERE uuid = $1', [uuid]);

  /* 1. Zufällige serverId holen. 2. Die Mod meldet sie Mojang (joinServer). 3. Wir fragen Mojang, ob das geklappt hat. */
  router.post('/mc/challenge', S.rateLimit(30, 10 * 60e3), (req, res) => {
    const name = S.mcName(req.body?.name);
    if (!name) return res.status(400).json({ error: 'name' });
    const now = Date.now();
    for (const [key, c] of challenges) if (c.expires < now) challenges.delete(key);
    if (challenges.size > 10000) return res.status(503).json({ error: 'busy' });
    const serverId = S.randomId(20);
    challenges.set(serverId, { name, expires: now + 60e3 });
    res.json({ serverId });
  });

  router.post('/mc/verify', S.rateLimit(30, 10 * 60e3), async (req, res) => {
    const challenge = challenges.get(req.body?.serverId);
    challenges.delete(req.body?.serverId); // jede nur einmal
    if (!challenge || challenge.expires < Date.now() || challenge.name !== req.body?.name) return res.status(400).json({ error: 'challenge' });
    let profile;
    try {
      const url = `${config.sessionServer}/session/minecraft/hasJoined?username=${challenge.name}&serverId=${req.body.serverId}`;
      const response = await fetch(url, { signal: AbortSignal.timeout(8000) });
      if (response.status !== 200) return res.status(401).json({ error: 'not_verified' });
      profile = await response.json();
    } catch {
      return res.status(502).json({ error: 'mojang_unreachable' });
    }
    const uuid = S.uuid(profile?.id);
    const name = S.mcName(profile?.name);
    if (!uuid || !name) return res.status(401).json({ error: 'not_verified' });
    await db.query(
      `INSERT INTO players (uuid, name, name_lower, last_seen) VALUES ($1, $2, $3, $4)
       ON CONFLICT (uuid) DO UPDATE SET name = excluded.name, name_lower = excluded.name_lower, last_seen = excluded.last_seen`,
      [uuid, name, name.toLowerCase(), Date.now()]);
    res.json({ token: await S.createSession(db, 'mc', uuid), uuid, name });
  });

  async function ownView(uuid) {
    const player = await playerOf(uuid);
    const owned = await P.ownedByPlayer(db, player);
    const look = P.parse(player.look, {});
    return {
      uuid, name: player.name, linked: Boolean(player.user_id), owned: [...owned],
      look, lookAt: player.look_at || 0, lookBy: player.look_by || null,
      ...publish(look, owned),
      skin: player.skin ? { model: player.skin_model, at: player.skin_at } : null,
    };
  }

  router.get('/mc/me', auth, async (req, res) => res.json(await ownView(req.subject)));

  router.put('/mc/profile', auth, byPlayer(60, 60e3), async (req, res) => {
    const look = JSON.stringify(cleanLook(req.body?.look));
    await db.query('UPDATE players SET look = $1, look_at = $2, look_by = $3, last_seen = $4 WHERE uuid = $5', [look, Date.now(), 'mod', Date.now(), req.subject]);
    const view = await ownView(req.subject);
    hub.profileChanged(req.subject, view.published);
    res.json(view);
  });

  router.post('/mc/link', auth, byPlayer(10, 10 * 60e3), async (req, res) => {
    const code = String(req.body?.code || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
    const row = await db.one('SELECT * FROM link_codes WHERE code = $1', [code]);
    if (!row || row.expires < Date.now()) return res.status(404).json({ error: 'code' });
    const linked = await db.query('SELECT uuid FROM players WHERE user_id = $1', [row.user_id]);
    if (linked.length >= 3 && !linked.some((p) => p.uuid === req.subject)) return res.status(409).json({ error: 'limit' });
    await db.query('DELETE FROM link_codes WHERE code = $1', [code]);
    await db.query('UPDATE players SET user_id = $1 WHERE uuid = $2', [row.user_id, req.subject]);
    const view = await ownView(req.subject);
    hub.profileChanged(req.subject, view.published);
    res.json(view);
  });

  router.delete('/mc/link', auth, async (req, res) => {
    await db.query('UPDATE players SET user_id = NULL WHERE uuid = $1', [req.subject]);
    res.json(await ownView(req.subject));
  });

  /* ---------- Cloud-Configs (Konto über den verknüpften Spieler) ---------- */

  async function ownerOf(req, res) {
    const player = await playerOf(req.subject);
    const user = player?.user_id && await db.one('SELECT * FROM users WHERE id = $1', [player.user_id]);
    if (!user) res.status(409).json({ error: 'not_linked' });
    return user;
  }

  router.get('/mc/configs', auth, byPlayer(60, 60e3), async (req, res) => {
    const user = await ownerOf(req, res);
    if (user) res.json({ configs: await configs.list(db, user.id) });
  });

  router.post('/mc/configs', auth, byPlayer(20, 60e3), async (req, res) => {
    const user = await ownerOf(req, res);
    if (!user) return;
    const failed = await configs.save(db, user, req.body);
    if (failed) return res.status(failed.status).json({ error: failed.error });
    res.status(201).json({ configs: await configs.list(db, user.id) });
  });

  router.delete('/mc/configs/:id', auth, byPlayer(60, 60e3), async (req, res) => {
    const user = await ownerOf(req, res);
    if (!user) return;
    await configs.remove(db, user.id, req.params.id);
    res.json({ configs: await configs.list(db, user.id) });
  });

  router.post('/mc/configs/:id/share', auth, byPlayer(20, 60e3), async (req, res) => {
    const user = await ownerOf(req, res);
    if (!user) return;
    const code = await configs.share(db, user.id, req.params.id);
    if (!code) return res.status(404).json({ error: 'not_found' });
    res.json({ code });
  });

  /* Geteilten Config abrufen: jeder angemeldete Spieler, ohne Konto */
  router.get('/mc/configs/shared/:code', auth, byPlayer(30, 60e3), async (req, res) => {
    const config = await configs.shared(db, req.params.code);
    if (!config) return res.status(404).json({ error: 'code' });
    res.json({ config });
  });

  /* ---------- Skins (nur für Freunde sichtbar) ---------- */

  router.put('/mc/skin', auth, byPlayer(10, 10 * 60e3), async (req, res) => {
    const png = P.checkSkin(req.body?.png);
    if (!png) return res.status(400).json({ error: 'skin' });
    const model = req.body.model === 'slim' ? 'slim' : 'classic';
    await db.query('UPDATE players SET skin = $1, skin_model = $2, skin_at = $3 WHERE uuid = $4', [png, model, Date.now(), req.subject]);
    for (const friend of await P.friendIds(db, req.subject)) hub.notify(friend, { type: 'friends-changed' });
    res.json({ ok: true });
  });

  router.delete('/mc/skin', auth, async (req, res) => {
    await db.query('UPDATE players SET skin = NULL, skin_model = NULL, skin_at = NULL WHERE uuid = $1', [req.subject]);
    for (const friend of await P.friendIds(db, req.subject)) hub.notify(friend, { type: 'friends-changed' });
    res.json({ ok: true });
  });

  router.get('/players/:uuid/skin', auth, byPlayer(200, 60e3), async (req, res) => {
    const target = S.uuid(req.params.uuid);
    if (!target || !await P.areFriends(db, req.subject, target)) return res.status(404).json({ error: 'not_found' });
    const player = await playerOf(target);
    if (!player?.skin) return res.status(404).json({ error: 'not_found' });
    res.set('X-Skin-Model', player.skin_model).type('image/png').send(Buffer.from(player.skin, 'base64'));
  });

  /* Öffentliche Looks mehrerer Spieler (die du gerade siehst) */
  router.get('/players', auth, byPlayer(120, 60e3), async (req, res) => {
    const ids = String(req.query.uuids || '').split(',').slice(0, 100).map(S.uuid).filter(Boolean);
    if (!ids.length) return res.json({ players: [] });
    const marks = ids.map((_, i) => `$${i + 1}`).join(',');
    const rows = await db.query(`SELECT * FROM players WHERE uuid IN (${marks})`, ids);
    res.json({ players: await Promise.all(rows.map((p) => P.publicProfile(db, p))) });
  });

  /* ---------- Freunde ---------- */

  const friendList = (uuid) => P.friendList(db, hub, uuid);
  // auch an sich selbst: im Launcher geändert, das eigene laufende Spiel zieht nach
  const changed = (...uuids) => uuids.forEach((uuid) => hub.notify(uuid, { type: 'friends-changed' }));

  router.get('/mc/friends', auth, byPlayer(120, 60e3), async (req, res) => res.json({ friends: await friendList(req.subject) }));

  router.post('/mc/friends/request', auth, byPlayer(20, 10 * 60e3), async (req, res) => {
    const name = S.mcName(req.body?.name);
    const other = name && await db.one('SELECT uuid FROM players WHERE name_lower = $1 ORDER BY (user_id IS NULL), last_seen DESC', [name.toLowerCase()]);
    if (!other) return res.status(404).json({ error: 'unknown_player' }); // hat Aetheris noch nie online benutzt
    if (other.uuid === req.subject) return res.status(400).json({ error: 'self' });
    const existing = await db.one('SELECT a, b, state FROM friends WHERE (a = $1 AND b = $2) OR (a = $3 AND b = $4)', [req.subject, other.uuid, other.uuid, req.subject]);
    if (existing) {
      // Gegenanfrage nimmt an
      if (existing.state === 'pending' && existing.b === req.subject) {
        await db.query("UPDATE friends SET state = 'accepted' WHERE a = $1 AND b = $2", [existing.a, existing.b]);
      }
    } else {
      const mine = await db.query('SELECT a FROM friends WHERE a = $1 OR b = $2', [req.subject, req.subject]);
      if (mine.length >= MAX_FRIENDS) return res.status(409).json({ error: 'limit' });
      await db.query('INSERT INTO friends (a, b, state, created) VALUES ($1, $2, $3, $4) ON CONFLICT (a, b) DO NOTHING', [req.subject, other.uuid, 'pending', Date.now()]);
    }
    changed(req.subject, other.uuid);
    res.json({ friends: await friendList(req.subject) });
  });

  router.post('/mc/friends/accept', auth, byPlayer(60, 60e3), async (req, res) => {
    const other = S.uuid(req.body?.uuid);
    const done = other ? await db.query("UPDATE friends SET state = 'accepted' WHERE a = $1 AND b = $2 AND state = 'pending' RETURNING a", [other, req.subject]) : [];
    if (!done.length) return res.status(404).json({ error: 'no_request' });
    changed(req.subject, other);
    res.json({ friends: await friendList(req.subject) });
  });

  /* Ablehnen, zurückziehen oder entfernen */
  router.delete('/mc/friends/:uuid', auth, byPlayer(60, 60e3), async (req, res) => {
    const other = S.uuid(req.params.uuid);
    if (other) {
      await db.query('DELETE FROM friends WHERE (a = $1 AND b = $2) OR (a = $3 AND b = $4)', [req.subject, other, other, req.subject]);
      await db.query('DELETE FROM waypoints WHERE (from_uuid = $1 AND to_uuid = $2) OR (from_uuid = $3 AND to_uuid = $4)', [req.subject, other, other, req.subject]);
      changed(req.subject, other);
    }
    res.json({ friends: await friendList(req.subject) });
  });

  /* ---------- Gruppen ---------- */

  groups.routes(router, db, hub, auth, byPlayer);

  /* ---------- Geteilte Wegpunkte ---------- */

  router.post('/mc/waypoints', auth, byPlayer(20, 60e3), async (req, res) => {
    const { to, x, y, z, dimension, server, label } = req.body || {};
    // nur an die eigene Gruppe, nie an Freunde ohne Gruppe oder an einen beliebigen Spieler
    if (to !== 'group') return res.status(403).json({ error: 'group_only' });
    const group = await groups.groupOf(db, req.subject);
    if (!group) return res.status(409).json({ error: 'no_group' });
    const targets = (await groups.membersOf(db, group.id)).filter((m) => m !== req.subject);
    const point = {
      x: S.int(x, -30000000, 30000000), y: S.int(y, -2048, 2048), z: S.int(z, -30000000, 30000000),
      dimension: S.str(dimension, 80), server: S.str(server, 80, 0) ?? '', label: S.str(label, 32, 0) ?? '',
    };
    if (point.x === null || point.y === null || point.z === null || !point.dimension || !/^[a-z0-9_.-]+:[a-z0-9_./-]+$/.test(point.dimension)) {
      return res.status(400).json({ error: 'waypoint' });
    }
    await db.query('DELETE FROM waypoints WHERE created < $1', [Date.now() - WAYPOINT_DAYS * 86400e3]);
    const sender = await playerOf(req.subject);
    let id = null;
    for (const target of targets) {
      id = S.randomId(8);
      if (point.label === 'quick') { // lebt nur Sekunden: nicht speichern
        hub.notify(target, { type: 'waypoint', id, from: req.subject, name: sender.name, ...point });
        continue;
      }
      // voll: der älteste Punkt weicht, sonst käme kein neuer mehr an
      const inbox = await db.query('SELECT id FROM waypoints WHERE to_uuid = $1 ORDER BY created', [target]);
      for (const old of inbox.slice(0, Math.max(0, inbox.length - MAX_INBOX + 1))) await db.query('DELETE FROM waypoints WHERE id = $1', [old.id]);
      await db.query('INSERT INTO waypoints (id, from_uuid, to_uuid, data, created) VALUES ($1, $2, $3, $4, $5)', [id, req.subject, target, JSON.stringify(point), Date.now()]);
      hub.notify(target, { type: 'waypoint', id, from: req.subject, name: sender.name, ...point });
    }
    res.status(201).json({ id });
  });

  router.get('/mc/waypoints', auth, byPlayer(60, 60e3), async (req, res) => {
    const rows = await db.query('SELECT * FROM waypoints WHERE to_uuid = $1 AND created >= $2 ORDER BY created', [req.subject, Date.now() - WAYPOINT_DAYS * 86400e3]);
    const out = [];
    for (const row of rows) out.push({ id: row.id, from: row.from_uuid, name: (await playerOf(row.from_uuid))?.name ?? '?', created: Number(row.created), ...P.parse(row.data, {}) });
    res.json({ waypoints: out });
  });

  router.delete('/mc/waypoints/:id', auth, async (req, res) => {
    await db.query('DELETE FROM waypoints WHERE id = $1 AND to_uuid = $2', [String(req.params.id), req.subject]);
    res.json({ ok: true });
  });

  return router;
};
