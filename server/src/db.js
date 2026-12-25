'use strict';
/* Eine kleine Datenbank-Schicht: PostgreSQL (DATABASE_URL, z. B. Render) oder lokal die eingebaute SQLite von Node.
   Alle Abfragen nutzen $1, $2 … und SQL, das beide verstehen. */
const fs = require('node:fs');
const path = require('node:path');

const SCHEMA = require('./schema.js');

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
