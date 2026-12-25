'use strict';
/* Website: Konto, Shop, Konfigurationen, Verknüpfen mit Minecraft */
const express = require('express');
const crypto = require('node:crypto');
const S = require('./security.js');
const { PLANS, SHOP, ITEM_PRICE, cleanLook } = require('./catalog.js');
const payments = require('./payments.js');
const { parse, publicProfile, friendList } = require('./players.js');
const configs = require('./configs.js');
const groups = require('./groups.js');

module.exports = function webRoutes(db, config, hub) {
  const router = express.Router();
  const auth = S.requireAuth(db, 'web');
  const slow = S.rateLimit(20, 10 * 60e3); // Anmeldeversuche
  const userOf = (req) => db.one('SELECT * FROM users WHERE id = $1', [req.subject]);

  async function me(user) {
    const owned = [...await payments.ownedSet(db, user.id)];
    const purchases = await db.query('SELECT kind, ref, cents, provider, created FROM purchases WHERE user_id = $1 ORDER BY created', [user.id]);
    const players = await db.query('SELECT uuid, name FROM players WHERE user_id = $1 ORDER BY name_lower', [user.id]);
    return {
      email: user.email.includes('@') ? user.email : null, name: user.name, plan: payments.planOf(user), owned,
      look: parse(user.look, {}),
      purchases: purchases.map((p) => ({ kind: p.kind, ref: p.ref, cents: p.cents, provider: p.provider, date: p.created })),
      configs: await configs.list(db, user.id),
      players,
    };
  }

  /* Freunde finden sich über den Namen: jeder gehört genau einem Konto */
  const nameTaken = (name, own = '') => db.one('SELECT id FROM users WHERE LOWER(name) = $1 AND id <> $2', [name.toLowerCase(), own]);

  router.post('/auth/register', slow, async (req, res) => {
    const name = S.mcName(req.body?.name);
    // Konto aus dem Launcher: nur Name und Passwort. Der Name steht dann statt der Adresse in der eindeutigen Spalte.
    const email = req.body?.email === undefined ? name?.toLowerCase() : S.str(req.body.email, 120)?.trim().toLowerCase();
    const password = S.str(req.body?.password, 200, 8);
    if (!name) return res.status(400).json({ error: 'name' });
    if (!email || req.body.email !== undefined && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) return res.status(400).json({ error: 'email' });
    if (!password) return res.status(400).json({ error: 'password' });
    if (req.body.termsAccepted !== true) return res.status(400).json({ error: 'terms_required' });
    if (await nameTaken(name)) return res.status(409).json({ error: 'exists' });
    const id = S.randomId();
    const created = await db.query('INSERT INTO users (id, email, name, pass, created) VALUES ($1, $2, $3, $4, $5) ON CONFLICT (email) DO NOTHING RETURNING id',
      [id, email, name, await S.hashPassword(password), Date.now()]);
    if (!created.length) return res.status(409).json({ error: 'exists' });
    res.status(201).json({ token: await S.createSession(db, 'web', id), me: await me(await db.one('SELECT * FROM users WHERE id = $1', [id])) });
  });

  /* Anmeldung mit E-Mail oder Benutzername (der Name nur, wenn ihn genau ein Konto hat) */
  router.post('/auth/login', slow, async (req, res) => {
    const login = S.str(req.body?.email ?? req.body?.login, 120)?.trim().toLowerCase();
    const password = S.str(req.body?.password, 200);
    let user = null;
    if (login?.includes('@')) user = await db.one('SELECT * FROM users WHERE email = $1', [login]);
    else if (login) {
      const named = await db.query('SELECT * FROM users WHERE LOWER(name) = $1 LIMIT 2', [login]);
      if (named.length === 1) user = named[0];
    }
    if (!await S.checkPassword(password || '', user?.pass)) return res.status(401).json({ error: 'login' });
    res.json({ token: await S.createSession(db, 'web', user.id), me: await me(user) });
  });

  router.post('/auth/logout', auth, async (req, res) => {
    await S.endSession(db, req.token);
    res.json({ ok: true });
  });

  router.get('/me', auth, async (req, res) => res.json(await me(await userOf(req))));

  router.put('/me', auth, async (req, res) => {
    const name = req.body?.name === undefined ? null : S.mcName(req.body.name);
    if (req.body?.name !== undefined && !name) return res.status(400).json({ error: 'name' });
    if (name && await nameTaken(name, req.subject)) return res.status(409).json({ error: 'exists' });
    if (name) await db.query('UPDATE users SET name = $1 WHERE id = $2', [name, req.subject]);
    if (req.body?.look !== undefined) {
      const look = JSON.stringify(cleanLook(req.body.look));
      await db.query('UPDATE users SET look = $1 WHERE id = $2', [look, req.subject]);
      // verknüpfte Spieler übernehmen den Look; die Mod holt ihn sofort oder beim nächsten Start
      const players = await db.query('UPDATE players SET look = $1, look_at = $2, look_by = $3 WHERE user_id = $4 RETURNING *', [look, Date.now(), 'web', req.subject]);
      for (const player of players) {
        hub.notify(player.uuid, { type: 'web-look', look: parse(look, {}), at: player.look_at });
        hub.profileChanged(player.uuid, (await publicProfile(db, player)).look);
      }
    }
    res.json(await me(await userOf(req)));
  });

  /* Der Spieler dieses Kontos: damit sind Freunde und Gruppen ohne Minecraft-Kauf nutzbar. Das Token bekommen Launcher und Spiel. */
  router.post('/me/player', auth, S.rateLimit(30, 10 * 60e3, (r) => r.subject), async (req, res) => {
    const user = await userOf(req);
    const uuid = S.uuid(user.id);
    await db.query(
      `INSERT INTO players (uuid, name, name_lower, user_id, last_seen) VALUES ($1, $2, $3, $4, $5)
       ON CONFLICT (uuid) DO UPDATE SET name = excluded.name, name_lower = excluded.name_lower, user_id = excluded.user_id, last_seen = excluded.last_seen`,
      [uuid, user.name, user.name.toLowerCase(), user.id, Date.now()]);
    res.json({ token: await S.createSession(db, 'mc', uuid), uuid, name: user.name });
  });

  /* Freunde aller verknüpften Minecraft-Konten (für Launcher und Website) */
  router.get('/me/friends', auth, S.rateLimit(120, 60e3, (r) => r.subject), async (req, res) => {
    const players = await db.query('SELECT uuid, name FROM players WHERE user_id = $1 ORDER BY name_lower', [req.subject]);
    res.json({ players: await Promise.all(players.map(async (p) => ({ ...p, online: hub.isOnline(p.uuid), friends: await friendList(db, hub, p.uuid) }))) });
  });

  /* Minecraft-Konto über Microsoft verknüpfen: Der Launcher schickt das Minecraft-Zugangstoken aus der Microsoft-Anmeldung.
     Wir fragen damit nur einmal das Profil bei Minecraft ab (beweist den Besitz) und speichern das Token nicht. */
  router.post('/me/minecraft', auth, S.rateLimit(10, 10 * 60e3, (r) => r.subject), async (req, res) => {
    const token = S.str(req.body?.token, 4000);
    if (!token) return res.status(400).json({ error: 'token' });
    let profile;
    try {
      const response = await fetch(config.mcProfileUrl, { headers: { Authorization: `Bearer ${token}` }, signal: AbortSignal.timeout(10000) });
      if (response.status === 404) return res.status(404).json({ error: 'no_minecraft' });
      if (!response.ok) return res.status(401).json({ error: 'not_verified' });
      profile = await response.json();
    } catch {
      return res.status(502).json({ error: 'mojang_unreachable' });
    }
    const uuid = S.uuid(profile?.id);
    const name = S.mcName(profile?.name);
    if (!uuid || !name) return res.status(401).json({ error: 'not_verified' });
    const linked = await db.query('SELECT uuid FROM players WHERE user_id = $1', [req.subject]);
    if (linked.length >= 3 && !linked.some((p) => p.uuid === uuid)) return res.status(409).json({ error: 'limit' });
    await db.query(
      `INSERT INTO players (uuid, name, name_lower, user_id, last_seen) VALUES ($1, $2, $3, $4, $5)
       ON CONFLICT (uuid) DO UPDATE SET name = excluded.name, name_lower = excluded.name_lower, user_id = excluded.user_id`,
      [uuid, name, name.toLowerCase(), req.subject, Date.now()]);
    res.json(await me(await userOf(req)));
  });

  /* Auskunft und Löschung (DSGVO) */
  router.get('/me/export', auth, async (req, res) => {
    const user = await userOf(req);
    const players = await db.query('SELECT uuid, name, look, skin_model, last_seen FROM players WHERE user_id = $1', [req.subject]);
    const friends = [];
    for (const p of players) friends.push(...await db.query('SELECT a, b, state, created FROM friends WHERE a = $1 OR b = $2', [p.uuid, p.uuid]));
    res.set('Content-Disposition', 'attachment; filename="whitevisuals-daten.json"').json({ account: await me(user), created: user.created, players, friends });
  });

  router.delete('/me', auth, async (req, res) => {
    if (!await S.checkPassword(S.str(req.body?.password, 200) || '', (await userOf(req)).pass)) return res.status(403).json({ error: 'password' });
    const players = await db.query('SELECT uuid FROM players WHERE user_id = $1', [req.subject]);
    for (const { uuid } of players) {
      await groups.leave(db, hub, uuid);
      await db.query('DELETE FROM group_invites WHERE uuid = $1 OR from_uuid = $2', [uuid, uuid]);
      await db.query('DELETE FROM friends WHERE a = $1 OR b = $2', [uuid, uuid]);
      await db.query('DELETE FROM waypoints WHERE from_uuid = $1 OR to_uuid = $2', [uuid, uuid]);
      await db.query('DELETE FROM sessions WHERE subject = $1', [uuid]);
      await db.query('DELETE FROM players WHERE uuid = $1', [uuid]);
    }
    await configs.removeAll(db, req.subject);
    for (const table of ['owned', 'link_codes']) await db.query(`DELETE FROM ${table} WHERE user_id = $1`, [req.subject]);
    // Zahlungsbelege müssen aufbewahrt werden: vom Konto getrennt, ohne Namen und E-Mail
    await db.query("UPDATE purchases SET user_id = 'deleted' WHERE user_id = $1", [req.subject]);
    await db.query("UPDATE checkouts SET user_id = 'deleted' WHERE user_id = $1", [req.subject]);
    await db.query('DELETE FROM sessions WHERE subject = $1', [req.subject]);
    await db.query('DELETE FROM users WHERE id = $1', [req.subject]);
    res.json({ ok: true });
  });

  /* Verknüpfen: Code auf der Website erzeugen, in der Mod eingeben */
  router.post('/me/link-code', auth, S.rateLimit(10, 10 * 60e3, (r) => r.subject), async (req, res) => {
    const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    const code = Array.from(crypto.randomBytes(8), (b) => alphabet[b % 32]).join('');
    await db.query('DELETE FROM link_codes WHERE user_id = $1 OR expires < $2', [req.subject, Date.now()]);
    await db.query('INSERT INTO link_codes (code, user_id, expires) VALUES ($1, $2, $3)', [code, req.subject, Date.now() + 10 * 60e3]);
    res.json({ code, minutes: 10 });
  });

  router.delete('/me/players/:uuid', auth, async (req, res) => {
    await db.query('UPDATE players SET user_id = NULL WHERE uuid = $1 AND user_id = $2', [S.uuid(req.params.uuid), req.subject]);
    res.json(await me(await userOf(req)));
  });

  /* Cloud-Konfigurationen: Teil der Tarife */
  router.post('/me/configs', auth, async (req, res) => {
    const user = await userOf(req);
    const failed = await configs.save(db, user, req.body);
    if (failed) return res.status(failed.status).json({ error: failed.error });
    res.status(201).json(await me(user));
  });

  router.delete('/me/configs/:id', auth, async (req, res) => {
    await configs.remove(db, req.subject, req.params.id);
    res.json(await me(await userOf(req)));
  });

  router.get('/shop', (req, res) => res.json({
    payments: payments.mode(config), itemCents: ITEM_PRICE.cents,
    plans: Object.values(PLANS).map((p) => ({ id: p.id, days: p.days, cents: p.cents })),
    items: SHOP.map((s) => ({ id: s.id, slot: s.slot })),
  }));

  // eng begrenzt: Codes lassen sich so nicht durchprobieren
  router.post('/shop/promo', auth, S.rateLimit(10, 10 * 60e3, (r) => r.subject), async (req, res) => {
    const result = await payments.promo(db, config, await userOf(req), req.body);
    res.status(result.status).json(result.body);
  });

  router.post('/shop/checkout', auth, S.rateLimit(20, 10 * 60e3, (r) => r.subject), async (req, res) => {
    const result = await payments.checkout(db, config, await userOf(req), req.body);
    if (result.body?.done) await hub.ownedChanged(req.subject);
    res.status(result.status).json(result.body);
  });

  return router;
};
