'use strict';
/* Spieler (Minecraft-UUID): Look, Skin, Freundschaften */
const { publish, cleanLook } = require('./catalog.js');
const { ownedSet } = require('./payments.js');

const parse = (text, fallback) => { try { return JSON.parse(text) ?? fallback; } catch { return fallback; } };

async function ownedByPlayer(db, player) {
  return player?.user_id ? ownedSet(db, player.user_id) : new Set();
}

/* Öffentlicher Look: kostenlose und gekaufte Stücke */
async function publicProfile(db, player) {
  const { published } = publish(parse(player.look, {}), await ownedByPlayer(db, player));
  return { uuid: player.uuid, name: player.name, look: published };
}

/* both = angenommene Freundschaft in einer der beiden Richtungen */
async function areFriends(db, x, y) {
  return Boolean(await db.one(
    "SELECT 1 AS yes FROM friends WHERE state = 'accepted' AND ((a = $1 AND b = $2) OR (a = $3 AND b = $4))", [x, y, y, x]));
}

async function friendIds(db, uuid) {
  const rows = await db.query("SELECT a, b FROM friends WHERE state = 'accepted' AND (a = $1 OR b = $2)", [uuid, uuid]);
  return rows.map((r) => (r.a === uuid ? r.b : r.a));
}

/* PNG prüfen: Signatur, IHDR mit 64×64, höchstens 32 KB */
function checkSkin(base64) {
  if (typeof base64 !== 'string' || base64.length > 44000 || !/^[A-Za-z0-9+/]+={0,2}$/.test(base64)) return null;
  const png = Buffer.from(base64, 'base64');
  const signature = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
  if (png.length < 45 || png.length > 32768 || !png.subarray(0, 8).equals(signature)) return null;
  if (png.toString('latin1', 12, 16) !== 'IHDR' || png.readUInt32BE(16) !== 64 || png.readUInt32BE(20) !== 64) return null;
  if (png.toString('latin1', png.length - 8, png.length - 4) !== 'IEND') return null;
  return png.toString('base64');
}

/* Freunde eines Spielers mit Status; hub kennt, wer gerade online ist */
async function friendList(db, hub, uuid) {
  const rows = await db.query('SELECT a, b, state FROM friends WHERE a = $1 OR b = $2', [uuid, uuid]);
  const list = [];
  for (const row of rows) {
    const other = row.a === uuid ? row.b : row.a;
    const player = await db.one('SELECT * FROM players WHERE uuid = $1', [other]);
    if (!player) continue;
    const accepted = row.state === 'accepted';
    list.push({
      uuid: other, name: player.name,
      state: accepted ? 'accepted' : row.a === uuid ? 'outgoing' : 'incoming',
      online: accepted && hub.isOnline(other),
      server: accepted ? hub.serverOf(other) : null,
      game: accepted ? hub.gameOf(other) : null,
      skin: accepted && player.skin ? { model: player.skin_model, at: player.skin_at } : null,
    });
  }
  return list.sort((x, y) => x.name.localeCompare(y.name));
}

module.exports = { parse, publicProfile, areFriends, friendIds, ownedByPlayer, checkSkin, cleanLook, friendList };
