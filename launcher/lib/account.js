/* Aetheris-Konto im Launcher: Anmeldung beim Server, Sitzung, Look und Freunde, Übergabe an die Mod.
   Reines Node, damit test/check.js es prüfen kann. */
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const { planStatus } = require('../../js/logic.js');

const failure = (code, detail) => Object.assign(new Error(detail || code), { code });

/* Ein Aufruf der Server-API; Fehler kommen als { code } zurück (offline, login, …) */
async function call(server, method, route, { token, body, fetchImpl = fetch } = {}) {
  if (!server) throw failure('noServer');
  let response;
  try {
    response = await fetchImpl(`${server}${route}`, {
      method,
      headers: { 'User-Agent': 'whitevisuals-launcher', ...(token && { Authorization: `Bearer ${token}` }), ...(body !== undefined && { 'Content-Type': 'application/json' }) },
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: AbortSignal.timeout(60000), // der kostenlose Server braucht nach Leerlauf bis zu einer Minute
    });
  } catch (error) {
    throw failure('offline', error.message);
  }
  let data = null;
  try { data = await response.json(); } catch { /* keine JSON-Antwort */ }
  if (response.status === 401) throw failure(route === '/api/auth/login' ? 'login' : 'expired');
  if (!response.ok) throw failure(data?.error || 'server');
  return data;
}

/* Konto zum Spielen nötig? Aus, solange Konten pausiert sind (Server offline, Website ohne Anmeldung, Beta kostenlos).
   Shop-Cosmetics bleiben ans Konto gebunden (writeOwned). Wieder einschalten, wenn der Server zurück ist. */
const ACCOUNT_REQUIRED = false;

/* Darf gespielt werden? Aktiver Tarif (in der Beta hat jedes Konto einen) */
const mayPlay = (me, now = Date.now(), required = ACCOUNT_REQUIRED) => !required || Boolean(me) && planStatus(me.plan, now).active;

/* ---------- Sitzung: verschlüsselt auf der Festplatte (Windows-Anmeldung), sonst nur im Speicher ---------- */

function readSession(file, decrypt) {
  try {
    const raw = fs.readFileSync(file);
    const token = decrypt(raw);
    return typeof token === 'string' && /^[A-Za-z0-9_-]{20,200}$/.test(token) ? token : null;
  } catch {
    return null;
  }
}

function writeSession(file, token, encrypt) {
  if (!token) return fs.rmSync(file, { force: true });
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, encrypt(token));
}

/* ---------- Übergabe an die Mod ---------- */

/* Besitz und Beta für die Mod: sie zeigt dann nur freie und gekaufte Stücke */
function writeOwned(instance, me, beta) {
  const file = path.join(instance, 'whitevisuals', 'account.json');
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, JSON.stringify({ owned: Array.isArray(me?.owned) ? me.owned : [], beta: Boolean(beta), name: me?.name || '' }));
}

/* Eigene Sitzung fürs Spiel: die Mod liest sie beim Start, löscht die Datei und ist damit als dieses Konto online */
function writeGameSession(instance, player) {
  const file = path.join(instance, 'whitevisuals', 'session.json');
  if (!player) return fs.rmSync(file, { force: true });
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, JSON.stringify({ token: player.token, uuid: player.uuid, name: player.name }), { mode: 0o600 });
}

module.exports = { ACCOUNT_REQUIRED, call, mayPlay, readSession, writeSession, writeOwned, writeGameSession };
