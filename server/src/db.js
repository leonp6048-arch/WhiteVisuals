'use strict';
/* Eine kleine Datenbank-Schicht: PostgreSQL (DATABASE_URL, z. B. Render) oder lokal die eingebaute SQLite von Node.
   Alle Abfragen nutzen $1, $2 … und SQL, das beide verstehen. */
const fs = require('node:fs');
const path = require('node:path');

const SCHEMA = [
  `CREATE TABLE IF NOT EXISTS users (id TEXT PRIMARY KEY, email TEXT NOT NULL UNIQUE, name TEXT NOT NULL, pass TEXT NOT NULL,
     created BIGINT NOT NULL, plan TEXT, plan_start BIGINT, plan_end BIGINT, look TEXT)`,
  `CREATE TABLE IF NOT EXISTS sessions (token_hash TEXT PRIMARY KEY, kind TEXT NOT NULL, subject TEXT NOT NULL, expires BIGINT NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS players (uuid TEXT PRIMARY KEY, name TEXT NOT NULL, name_lower TEXT NOT NULL, user_id TEXT,
     look TEXT, look_at BIGINT, look_by TEXT, skin TEXT, skin_model TEXT, skin_at BIGINT, last_seen BIGINT NOT NULL)`,
  `CREATE INDEX IF NOT EXISTS players_name ON players (name_lower)`,
  `CREATE TABLE IF NOT EXISTS link_codes (code TEXT PRIMARY KEY, user_id TEXT NOT NULL, expires BIGINT NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS owned (user_id TEXT NOT NULL, item TEXT NOT NULL, PRIMARY KEY (user_id, item))`,
  `CREATE TABLE IF NOT EXISTS purchases (id TEXT PRIMARY KEY, user_id TEXT NOT NULL, kind TEXT NOT NULL, ref TEXT NOT NULL,
     cents BIGINT NOT NULL, provider TEXT NOT NULL, created BIGINT NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS checkouts (session_id TEXT PRIMARY KEY, user_id TEXT NOT NULL, kind TEXT NOT NULL, ref TEXT NOT NULL,
     cents BIGINT NOT NULL, consent_at BIGINT NOT NULL, created BIGINT NOT NULL, done BIGINT)`,
  `CREATE TABLE IF NOT EXISTS friends (a TEXT NOT NULL, b TEXT NOT NULL, state TEXT NOT NULL, created BIGINT NOT NULL, PRIMARY KEY (a, b))`,
  `CREATE TABLE IF NOT EXISTS waypoints (id TEXT PRIMARY KEY, from_uuid TEXT NOT NULL, to_uuid TEXT NOT NULL, data TEXT NOT NULL, created BIGINT NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS groups (id TEXT PRIMARY KEY, owner TEXT NOT NULL, name TEXT NOT NULL, color TEXT NOT NULL, created BIGINT NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS group_members (uuid TEXT PRIMARY KEY, group_id TEXT NOT NULL, joined BIGINT NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS group_invites (group_id TEXT NOT NULL, uuid TEXT NOT NULL, from_uuid TEXT NOT NULL, created BIGINT NOT NULL, PRIMARY KEY (group_id, uuid))`,
  `CREATE TABLE IF NOT EXISTS configs (id TEXT PRIMARY KEY, user_id TEXT NOT NULL, name TEXT NOT NULL, data TEXT NOT NULL, created BIGINT NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS config_shares (code TEXT PRIMARY KEY, config_id TEXT NOT NULL UNIQUE, created BIGINT NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS withdrawals (id TEXT PRIMARY KEY, received BIGINT NOT NULL, name TEXT NOT NULL, email TEXT NOT NULL, contract TEXT NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS contacts (id TEXT PRIMARY KEY, received BIGINT NOT NULL, name TEXT NOT NULL, email TEXT NOT NULL, message TEXT NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS reports (id TEXT PRIMARY KEY, created BIGINT NOT NULL, size BIGINT NOT NULL, data TEXT NOT NULL)`,
];

function postgres(url) {
  const { Pool, types } = require('pg');
  types.setTypeParser(20, Number); // BIGINT: Zeitstempel passen sicher in eine JS-Zahl
  // SSL steuert die Adresse selbst (…?sslmode=require); die interne Render-Adresse braucht keins
  // Neon/Supabase schließen untätige Verbindungen und wachen nach Leerlauf erst auf: kurze Leerlaufzeit, großzügiger Verbindungsaufbau
  const pool = new Pool({ connectionString: url, max: 5, idleTimeoutMillis: 30000, connectionTimeoutMillis: 15000 });
  pool.on('error', (error) => console.error('Datenbank:', error.message));
  return { kind: 'postgres', query: async (sql, params = []) => (await pool.query(sql, params)).rows, close: () => pool.end() };
}

function sqlite(file) {
  const { DatabaseSync } = require('node:sqlite');
  if (file !== ':memory:') fs.mkdirSync(path.dirname(file), { recursive: true });
  const db = new DatabaseSync(file);
  db.exec('PRAGMA journal_mode = WAL');
  return {
    kind: 'sqlite',
    async query(sql, params = []) {
      const statement = db.prepare(sql.replace(/\$(\d+)/g, '?$1'));
      if (/^\s*select|\breturning\b/i.test(sql)) return statement.all(...params).map((row) => ({ ...row }));
      statement.run(...params);
      return [];
    },
    close: async () => db.close(),
  };
}

/* PGlite: echtes PostgreSQL im Prozess, nur für Tests */
function wrap(client) {
  return {
    kind: 'postgres',
    query: async (sql, params = []) => (await client.query(sql, params)).rows.map((row) => Object.fromEntries(
      Object.entries(row).map(([k, v]) => [k, typeof v === 'bigint' ? Number(v) : v]))),
    close: () => client.close(),
  };
}

async function openDb(config, injected) {
  const db = injected ? wrap(injected) : config.databaseUrl ? postgres(config.databaseUrl) : sqlite(config.dbFile);
  for (const statement of SCHEMA) await db.query(statement);
  db.one = async (sql, params) => (await db.query(sql, params))[0] || null;
  return db;
}

module.exports = { openDb };
