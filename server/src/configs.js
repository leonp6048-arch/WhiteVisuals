'use strict';
/* Cloud-Konfigurationen: gemeinsam für Website (Konto) und Mod (verknüpfter Minecraft-Spieler).
   Speichern braucht einen aktiven Tarif; geteilte Configs lassen sich per Code von jedem Spieler abrufen. */
const S = require('./security.js');
const { planStatus } = require('./catalog.js');
const payments = require('./payments.js');
const { parse } = require('./players.js');

const MAX_CONFIGS = 30;

const view = (row) => ({ id: row.id, name: row.name, ...parse(row.data, {}) });

async function list(db, userId) {
  return (await db.query('SELECT id, name, data, created FROM configs WHERE user_id = $1 ORDER BY created', [userId])).map(view);
}

/* { status, error } oder null bei Erfolg */
async function save(db, user, body) {
  if (!planStatus(payments.planOf(user), Date.now()).active) return { status: 403, error: 'plan_required' };
  const name = S.str(body?.name, 32)?.trim();
  const modules = body?.modules;
  const settings = body?.settings;
  if (!name || !Array.isArray(modules) || modules.length > 200 || !modules.every((m) => S.str(m, 40))) return { status: 400, error: 'config' };
  if (settings !== undefined && (!settings || typeof settings !== 'object' || Array.isArray(settings)
      || !Object.entries(settings).every(([k, v]) => S.str(k, 60) && typeof v === 'string' && v.length <= 200))) return { status: 400, error: 'config' };
  const data = JSON.stringify({ modules, settings });
  if (data.length > 40000) return { status: 413, error: 'too_large' };
  const count = await db.query('SELECT id FROM configs WHERE user_id = $1', [user.id]);
  if (count.length >= MAX_CONFIGS) return { status: 409, error: 'limit' };
  await db.query('INSERT INTO configs (id, user_id, name, data, created) VALUES ($1, $2, $3, $4, $5)', [S.randomId(8), user.id, name, data, Date.now()]);
  return null;
}

async function remove(db, userId, id) {
  const row = await db.one('SELECT id FROM configs WHERE id = $1 AND user_id = $2', [String(id), userId]);
  if (!row) return;
  await db.query('DELETE FROM config_shares WHERE config_id = $1', [row.id]);
  await db.query('DELETE FROM configs WHERE id = $1', [row.id]);
}

async function removeAll(db, userId) {
  await db.query('DELETE FROM config_shares WHERE config_id IN (SELECT id FROM configs WHERE user_id = $1)', [userId]);
  await db.query('DELETE FROM configs WHERE user_id = $1', [userId]);
}

/* Code zum Teilen (8 Zeichen, ohne verwechselbare Zeichen); derselbe Config behält seinen Code */
async function share(db, userId, id) {
  const row = await db.one('SELECT id FROM configs WHERE id = $1 AND user_id = $2', [String(id), userId]);
  if (!row) return null;
  const old = await db.one('SELECT code FROM config_shares WHERE config_id = $1', [row.id]);
  if (old) return old.code;
  const letters = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const code = [...require('node:crypto').randomBytes(8)].map((b) => letters[b % letters.length]).join('');
  await db.query('INSERT INTO config_shares (code, config_id, created) VALUES ($1, $2, $3)', [code, row.id, Date.now()]);
  return code;
}

async function shared(db, code) {
  const clean = String(code || '').toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 16);
  const row = clean && await db.one('SELECT c.name, c.data FROM config_shares s JOIN configs c ON c.id = s.config_id WHERE s.code = $1', [clean]);
  return row ? { name: row.name, ...parse(row.data, {}) } : null;
}

module.exports = { list, save, remove, removeAll, share, shared };
