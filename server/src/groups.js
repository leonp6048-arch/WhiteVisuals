'use strict';
/* Gruppen: Freunde schließen sich zusammen (höchstens 8). Gemeinsame Wegpunkte, Looks, Chat und Sprache.
   Ein Spieler ist in höchstens einer Gruppe. Einladen darf jedes Mitglied, aber nur eigene (angenommene) Freunde. */
const S = require('./security.js');
const P = require('./players.js');

const MAX_MEMBERS = 8;
const INVITE_DAYS = 3;
const COLOR = /^#[0-9a-f]{6}$/;

async function membersOf(db, groupId) {
  return (await db.query('SELECT uuid FROM group_members WHERE group_id = $1 ORDER BY joined', [groupId])).map((r) => r.uuid);
}

async function groupOf(db, uuid) {
  const row = await db.one('SELECT group_id FROM group_members WHERE uuid = $1', [uuid]);
  return row ? db.one('SELECT * FROM groups WHERE id = $1', [row.group_id]) : null;
}

/* Sicht eines Spielers: seine Gruppe (mit Mitgliedern) und offene Einladungen */
async function view(db, hub, uuid) {
  const group = await groupOf(db, uuid);
  const nameOf = async (id) => (await db.one('SELECT name FROM players WHERE uuid = $1', [id]))?.name ?? '?';
  let out = null;
  if (group) {
    const members = [];
    for (const id of await membersOf(db, group.id)) members.push({ uuid: id, name: await nameOf(id), online: hub.isOnline(id), game: hub.gameOf(id) });
    out = { id: group.id, name: group.name, color: group.color, owner: group.owner, members };
  }
  const invites = [];
  for (const row of await db.query('SELECT * FROM group_invites WHERE uuid = $1 AND created >= $2', [uuid, Date.now() - INVITE_DAYS * 86400e3])) {
    const g = await db.one('SELECT name FROM groups WHERE id = $1', [row.group_id]);
    if (g) invites.push({ id: row.group_id, name: g.name, from: await nameOf(row.from_uuid) });
  }
  return { group: out, invites };
}

/* Austreten; Besitz geht an das älteste Mitglied, leere Gruppen verschwinden */
async function leave(db, hub, uuid) {
  const group = await groupOf(db, uuid);
  if (!group) return;
  await db.query('DELETE FROM group_members WHERE uuid = $1', [uuid]);
  // Wegpunkte gelten nur innerhalb der Gruppe
  await db.query('DELETE FROM waypoints WHERE from_uuid = $1 OR to_uuid = $2', [uuid, uuid]);
  const rest = await membersOf(db, group.id);
  if (!rest.length) {
    await db.query('DELETE FROM groups WHERE id = $1', [group.id]);
    await db.query('DELETE FROM group_invites WHERE group_id = $1', [group.id]);
  } else if (group.owner === uuid) {
    await db.query('UPDATE groups SET owner = $1 WHERE id = $2', [rest[0], group.id]);
  }
  hub.setGroup([uuid], null);
  await changed(db, hub, group.id);
}

async function changed(db, hub, groupId) {
  const members = await membersOf(db, groupId);
  hub.setGroup(members, members.length ? groupId : null);
  for (const id of members) hub.notify(id, { type: 'group-changed' });
}

function routes(router, db, hub, auth, byPlayer) {
  const reply = async (req, res, status = 200) => res.status(status).json(await view(db, hub, req.subject));

  router.get('/mc/group', auth, byPlayer(120, 60e3), (req, res) => reply(req, res));

  router.post('/mc/group', auth, byPlayer(10, 60e3), async (req, res) => {
    const name = S.str(req.body?.name, 24);
    const color = COLOR.test(req.body?.color) ? req.body.color : '#4dff88';
    if (!name) return res.status(400).json({ error: 'name' });
    await leave(db, hub, req.subject);
    const id = S.randomId(8);
    await db.query('INSERT INTO groups (id, owner, name, color, created) VALUES ($1, $2, $3, $4, $5)', [id, req.subject, name, color, Date.now()]);
    await db.query('INSERT INTO group_members (uuid, group_id, joined) VALUES ($1, $2, $3)', [req.subject, id, Date.now()]);
    await changed(db, hub, id);
    reply(req, res, 201);
  });

  router.post('/mc/group/invite', auth, byPlayer(30, 60e3), async (req, res) => {
    const target = S.uuid(req.body?.uuid);
    const group = await groupOf(db, req.subject);
    if (!group) return res.status(409).json({ error: 'no_group' });
    if (!target || !await P.areFriends(db, req.subject, target)) return res.status(403).json({ error: 'not_friends' });
    if ((await membersOf(db, group.id)).length >= MAX_MEMBERS) return res.status(409).json({ error: 'group_full' });
    await db.query('DELETE FROM group_invites WHERE group_id = $1 AND uuid = $2', [group.id, target]);
    await db.query('INSERT INTO group_invites (group_id, uuid, from_uuid, created) VALUES ($1, $2, $3, $4)', [group.id, target, req.subject, Date.now()]);
    hub.notify(target, { type: 'group-invite', name: group.name });
    reply(req, res);
  });

  router.post('/mc/group/join', auth, byPlayer(20, 60e3), async (req, res) => {
    const id = S.str(req.body?.id, 16);
    const invite = id && await db.one('SELECT * FROM group_invites WHERE group_id = $1 AND uuid = $2 AND created >= $3', [id, req.subject, Date.now() - INVITE_DAYS * 86400e3]);
    if (!invite) return res.status(404).json({ error: 'no_invite' });
    if ((await membersOf(db, id)).length >= MAX_MEMBERS) return res.status(409).json({ error: 'group_full' });
    await leave(db, hub, req.subject);
    await db.query('DELETE FROM group_invites WHERE group_id = $1 AND uuid = $2', [id, req.subject]);
    await db.query('INSERT INTO group_members (uuid, group_id, joined) VALUES ($1, $2, $3)', [req.subject, id, Date.now()]);
    await changed(db, hub, id);
    reply(req, res);
  });

  router.delete('/mc/group/invite/:id', auth, byPlayer(60, 60e3), async (req, res) => {
    await db.query('DELETE FROM group_invites WHERE group_id = $1 AND uuid = $2', [String(req.params.id), req.subject]);
    reply(req, res);
  });

  router.post('/mc/group/leave', auth, byPlayer(20, 60e3), async (req, res) => {
    await leave(db, hub, req.subject);
    reply(req, res);
  });
}

module.exports = { routes, view, groupOf, membersOf, leave, MAX_MEMBERS };
