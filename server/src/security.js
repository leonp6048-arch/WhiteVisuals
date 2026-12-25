'use strict';
const crypto = require('node:crypto');
const { promisify } = require('node:util');
const scrypt = promisify(crypto.scrypt);

const DAY = 86400e3;
const TTL = { web: 30 * DAY, mc: 7 * DAY };

const sha256 = (value) => crypto.createHash('sha256').update(value).digest('hex');
const randomId = (bytes = 16) => crypto.randomBytes(bytes).toString('hex');

async function hashPassword(password) {
  const salt = crypto.randomBytes(16);
  const key = await scrypt(password, salt, 32);
  return `scrypt$${salt.toString('hex')}$${key.toString('hex')}`;
}

/* Auch bei unbekannter E-Mail rechnen, damit die Antwortzeit nichts verrät */
const DUMMY = `scrypt$${'00'.repeat(16)}$${'00'.repeat(32)}`;
async function checkPassword(password, stored) {
  const [, salt, key] = (stored || DUMMY).split('$');
  const actual = await scrypt(password, Buffer.from(salt, 'hex'), 32);
  return crypto.timingSafeEqual(actual, Buffer.from(key, 'hex')) && Boolean(stored);
}

/* Anmeldungen: der Client bekommt das Token, gespeichert wird nur der Hash */
async function createSession(db, kind, subject, now = Date.now()) {
  const token = randomId(32);
  await db.query('DELETE FROM sessions WHERE expires < $1', [now]);
  await db.query('INSERT INTO sessions (token_hash, kind, subject, expires) VALUES ($1, $2, $3, $4)', [sha256(token), kind, subject, now + TTL[kind]]);
  return token;
}

async function findSession(db, kind, token) {
  if (typeof token !== 'string' || !/^[0-9a-f]{64}$/.test(token)) return null;
  const row = await db.one('SELECT subject, expires FROM sessions WHERE token_hash = $1 AND kind = $2', [sha256(token), kind]);
  return row && row.expires > Date.now() ? row.subject : null;
}

const endSession = (db, token) => db.query('DELETE FROM sessions WHERE token_hash = $1', [sha256(String(token))]);

/* Middleware: Bearer-Token der gewünschten Art */
function requireAuth(db, kind) {
  return async (req, res, next) => {
    const token = /^Bearer (.+)$/.exec(req.get('authorization') || '')?.[1];
    const subject = await findSession(db, kind, token);
    if (!subject) return res.status(401).json({ error: 'unauthorized' });
    req.subject = subject;
    req.token = token;
    next();
  };
}

/* Einfache Begrenzung je Adresse oder Konto (im Speicher: ein Dienst, ein Prozess) */
function rateLimit(limit, windowMs, key = (req) => req.ip) {
  const hits = new Map();
  let swept = Date.now();
  return (req, res, next) => {
    const now = Date.now();
    if (now - swept > windowMs) {
      for (const [k, v] of hits) if (v.reset < now) hits.delete(k);
      swept = now;
    }
    const id = key(req);
    let entry = hits.get(id);
    if (!entry || entry.reset < now) hits.set(id, (entry = { count: 0, reset: now + windowMs }));
    if (++entry.count > limit) return res.status(429).set('Retry-After', String(Math.ceil((entry.reset - now) / 1000))).json({ error: 'rate_limited' });
    next();
  };
}

/* Eingaben prüfen */
const str = (value, max, min = 1) => (typeof value === 'string' && value.length >= min && value.length <= max ? value : null);
const mcName = (value) => (typeof value === 'string' && /^[A-Za-z0-9_]{3,16}$/.test(value) ? value : null);
const uuid = (value) => {
  const flat = typeof value === 'string' ? value.replace(/-/g, '').toLowerCase() : '';
  return /^[0-9a-f]{32}$/.test(flat) ? `${flat.slice(0, 8)}-${flat.slice(8, 12)}-${flat.slice(12, 16)}-${flat.slice(16, 20)}-${flat.slice(20)}` : null;
};
const int = (value, min, max) => (Number.isInteger(value) && value >= min && value <= max ? value : null);

module.exports = { sha256, randomId, hashPassword, checkPassword, createSession, findSession, endSession, requireAuth, rateLimit, str, mcName, uuid, int };
