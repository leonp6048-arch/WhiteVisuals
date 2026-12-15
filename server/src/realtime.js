'use strict';
/* Echtzeit über WebSocket (/ws): Anwesenheit, Emotes, geänderte Looks, geteiltes Inventar, Gruppen-Chat und -Sprache.
   Chat und Sprache werden nur weitergereicht, nie gespeichert.
   Anmeldung mit der ersten Nachricht {type:'auth', token}, damit das Token nie in Adressen oder Logs steht. */
const { WebSocketServer } = require('ws');
const { findSession, uuid: cleanUuid } = require('./security.js');
const { areFriends, friendIds, ownedByPlayer } = require('./players.js');
const { mayEmote } = require('./catalog.js');

const MAX_WATCH = 100;
const MAX_VOICE = 4000; // Bytes je Sprachpaket (40 ms µ-law sind 640)
const VOICE_PER_SECOND = 30;
const ITEM_ID = /^[a-z0-9_.-]+:[a-z0-9_./-]+$/;

/* Inventar eines Freundes: höchstens 41 Fächer, nur Gegenstand, Anzahl, Haltbarkeit */
function cleanItems(items) {
  if (!Array.isArray(items) || items.length > 41) return null;
  const out = [];
  for (const item of items) {
    const { slot, id, count, damage = 0 } = item || {};
    if (!Number.isInteger(slot) || slot < 0 || slot > 40 || typeof id !== 'string' || id.length > 80 || !ITEM_ID.test(id)) return null;
    if (!Number.isInteger(count) || count < 1 || count > 99 || !Number.isInteger(damage) || damage < 0 || damage > 100000) return null;
    out.push({ slot, id, count, damage });
  }
  return out;
}

function createHub(db, { heartbeat = 30000 } = {}) {
  const online = new Map(); // uuid -> Verbindung

  const send = (socket, message) => { if (socket?.readyState === 1) socket.send(JSON.stringify(message)); };
  const notify = (uuid, message) => send(online.get(uuid), message);
  const watchersOf = (uuid) => [...online.values()].filter((s) => s.watch.has(uuid) && s.uuid !== uuid);

  async function presence(socket, isOnline) {
    for (const friend of await friendIds(db, socket.uuid)) {
      notify(friend, { type: 'presence', uuid: socket.uuid, online: isOnline, server: isOnline ? socket.server : null });
    }
  }

  /* Gruppe je Verbindung (Mitglieder-UUIDs), für Chat und Sprache ohne Datenbank-Abfrage je Paket */
  const groups = new Map(); // groupId -> Set(uuid)
  function setGroup(uuids, groupId) {
    for (const [id, members] of groups) for (const u of uuids) members.delete(u);
    if (groupId) groups.set(groupId, new Set(uuids));
    for (const [id, members] of groups) if (!members.size) groups.delete(id);
  }
  const groupmates = (uuid) => {
    for (const members of groups.values()) if (members.has(uuid)) return [...members].filter((m) => m !== uuid);
    return [];
  };

  const HANDLERS = {
    /* Gruppen-Chat: höchstens 256 Zeichen, nur an Mitglieder */
    async 'group-chat'(socket, m) {
      const text = typeof m.text === 'string' ? m.text.replace(/[\u0000-\u001f\u007f]/g, '').trim().slice(0, 256) : '';
      const mates = groupmates(socket.uuid);
      if (!text || !mates.length) return;
      const name = (await db.one('SELECT name FROM players WHERE uuid = $1', [socket.uuid]))?.name ?? '?';
      for (const other of mates) notify(other, { type: 'group-chat', uuid: socket.uuid, name, text });
    },
    async status(socket, m) {
      socket.server = typeof m.server === 'string' && m.server.length <= 80 ? m.server : null;
      await presence(socket, true);
    },
    async watch(socket, m) {
      const list = Array.isArray(m.uuids) ? m.uuids.slice(0, MAX_WATCH).map(cleanUuid).filter(Boolean) : [];
      socket.watch = new Set(list);
    },
    async emote(socket, m) {
      let id = null;
      if (m.id !== null) {
        const player = await db.one('SELECT * FROM players WHERE uuid = $1', [socket.uuid]);
        if (typeof m.id !== 'string' || !mayEmote(m.id, await ownedByPlayer(db, player))) return send(socket, { type: 'emote-locked', id: String(m.id).slice(0, 40) });
        id = m.id;
      }
      for (const other of watchersOf(socket.uuid)) send(other, { type: 'emote', uuid: socket.uuid, id });
    },
    /* „Ich will das Inventar dieses Freundes sehen“ (oder nicht mehr) */
    async 'inv-watch'(socket, m) {
      const target = cleanUuid(m.uuid);
      if (!target) return;
      if (m.on && await areFriends(db, socket.uuid, target)) socket.invWatch.add(target);
      else socket.invWatch.delete(target);
      const count = [...online.values()].filter((s) => s.invWatch.has(target)).length;
      notify(target, { type: 'inv-wanted', count });
    },
    /* Nur weiterreichen, nie speichern; nur an Freunde, die gerade zuschauen */
    async inventory(socket, m) {
      const items = cleanItems(m.items);
      if (!items) return;
      const selected = Number.isInteger(m.selected) && m.selected >= 0 && m.selected <= 8 ? m.selected : 0; // Platz der Haupthand
      for (const other of online.values()) {
        if (other.invWatch.has(socket.uuid) && await areFriends(db, socket.uuid, other.uuid)) send(other, { type: 'inventory', uuid: socket.uuid, items, selected });
      }
    },
  };

  const wss = new WebSocketServer({ noServer: true, maxPayload: 16 * 1024 });

  wss.on('connection', (socket) => {
    Object.assign(socket, { uuid: null, server: null, watch: new Set(), invWatch: new Set(), alive: true, budget: 40, voice: VOICE_PER_SECOND, queue: Promise.resolve() });
    const refill = setInterval(() => {
      socket.budget = Math.min(40, socket.budget + 20);
      socket.voice = VOICE_PER_SECOND;
    }, 1000);
    const deadline = setTimeout(() => { if (!socket.uuid) socket.close(4001, 'auth'); }, 10000);
    socket.on('pong', () => (socket.alive = true));
    socket.on('error', () => socket.terminate());
    socket.on('message', (data, binary) => {
      // Sprache: Binärpaket an alle Gruppenmitglieder, vorne die UUID des Sprechers (36 Zeichen); eigenes Budget
      if (binary) {
        if (!socket.uuid || --socket.voice < 0 || data.length > MAX_VOICE) return;
        const frame = Buffer.concat([Buffer.from(socket.uuid, 'latin1'), data]);
        for (const other of groupmates(socket.uuid)) { const target = online.get(other); if (target?.readyState === 1) target.send(frame, { binary: true }); }
        return;
      }
      if (--socket.budget < 0) return socket.close(4008, 'rate');
      // der Reihe nach verarbeiten
      socket.queue = socket.queue.then(async () => {
        let message;
        try { message = JSON.parse(data.toString()); } catch { return; }
        if (!socket.uuid) {
          const subject = message?.type === 'auth' ? await findSession(db, 'mc', message.token) : null;
          if (!subject) return socket.close(4001, 'auth');
          socket.uuid = subject;
          clearTimeout(deadline);
          online.get(subject)?.close(4000, 'replaced');
          online.set(subject, socket);
          send(socket, { type: 'ready' });
          // Freunde, die schon zuschauen, bevor diese Verbindung steht (Neustart, Wiederverbindung): sonst schickt sie nie ihr Inventar
          const watchers = [...online.values()].filter((s) => s.invWatch.has(subject)).length;
          if (watchers) send(socket, { type: 'inv-wanted', count: watchers });
          const member = await db.one('SELECT group_id FROM group_members WHERE uuid = $1', [subject]);
          if (member && !groupmates(subject).length) {
            setGroup((await db.query('SELECT uuid FROM group_members WHERE group_id = $1', [member.group_id])).map((r) => r.uuid), member.group_id);
          }
          return presence(socket, true);
        }
        if (Object.hasOwn(HANDLERS, message?.type)) await HANDLERS[message.type](socket, message);
      }).catch((error) => console.error('ws:', error.message));
    });
    socket.on('close', () => {
      clearInterval(refill);
      clearTimeout(deadline);
      if (socket.uuid && online.get(socket.uuid) === socket) {
        online.delete(socket.uuid);
        for (const target of socket.invWatch) notify(target, { type: 'inv-wanted', count: [...online.values()].filter((s) => s.invWatch.has(target)).length });
        presence(socket, false).catch(() => {});
      }
    });
  });

  const beat = setInterval(() => {
    for (const socket of wss.clients) {
      if (!socket.alive) { socket.terminate(); continue; }
      socket.alive = false;
      socket.ping();
    }
  }, heartbeat);
  beat.unref();

  return {
    attach(server) {
      server.on('upgrade', (request, socket, head) => {
        if (request.url !== '/ws') return socket.destroy();
        wss.handleUpgrade(request, socket, head, (ws) => wss.emit('connection', ws, request));
      });
    },
    notify,
    setGroup,
    isOnline: (uuid) => online.has(uuid),
    serverOf: (uuid) => online.get(uuid)?.server ?? null,
    /* Kauf auf der Website: verknüpfte Minecraft-Konten holen ihre Liste neu, damit das Spiel sofort passt */
    async ownedChanged(userId) {
      for (const { uuid } of await db.query('SELECT uuid FROM players WHERE user_id = $1', [userId])) notify(uuid, { type: 'owned-changed' });
    },
    /* geänderten Look an alle schicken, die den Spieler gerade sehen */
    profileChanged(uuid, look) {
      for (const other of watchersOf(uuid)) send(other, { type: 'profile', uuid, look });
    },
    close() {
      clearInterval(beat);
      for (const socket of wss.clients) socket.terminate();
      wss.close();
    },
  };
}

module.exports = { createHub, cleanItems };
