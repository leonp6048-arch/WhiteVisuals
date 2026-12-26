// Aetheris backend on Cloudflare Workers (free plan): FunTime event feed, accounts, friends, groups, waypoints, realtime.
// One Durable Object does everything. It stays awake while players are connected, which costs at most
// 10,800 GB-s a day (128 MB around the clock); the free plan allows 13,000. A second always-awake object would not fit.
// shortcut: one object handles roughly 1,000 requests per second, split by group when that gets tight.
import { DurableObject } from 'cloudflare:workers';
import { eventSource } from '../server/src/funtime.js';
import SCHEMA from '../server/src/schema.js';
import { createHub } from '../server/src/realtime.js';
import payments from '../server/src/payments.js';
import S from '../server/src/security.js';
import webRoutes from '../server/src/routes-web.js';
import mcRoutes from '../server/src/routes-mc.js';
import curseForge from '../server/src/curseforge.js';
import { body } from './express.js';

const BODY_LIMIT = 64 * 1024, MESSAGE_LIMIT = 16 * 1024;

const CONFIG = {
  mcProfileUrl: 'https://api.minecraftservices.com/minecraft/profile', sessionServer: 'https://sessionserver.mojang.com',
  beta: true, betaAll: true, promoCodes: new Map(), // like PAYMENTS=beta: everything is free, no money moves
};

/* A Workers socket with the few methods of the "ws" package that server/src/realtime.js uses */
function adapt(ws) {
  const on = { message: [], close: [] };
  let closed = false;
  const gone = () => { if (!closed) { closed = true; on.close.forEach((fn) => fn()); } };
  ws.addEventListener('message', ({ data }) => {
    const binary = typeof data !== 'string';
    if ((binary ? data.byteLength : data.length) > MESSAGE_LIMIT) { ws.close(1009, 'size'); return gone(); }
    on.message.forEach((fn) => fn(Buffer.from(data), binary));
  });
  ws.addEventListener('close', () => { try { ws.close(); } catch { /* already closed */ } gone(); });
  ws.addEventListener('error', gone);
  return {
    get readyState() { return closed ? 3 : ws.readyState; },
    on(event, fn) { on[event]?.push(fn); },
    send(data) { try { ws.send(data); } catch { gone(); } },
    close(code, reason) { try { ws.close(code, reason); } catch { /* already closed */ } gone(); },
    terminate() { this.close(1001, 'gone'); },
    ping() {}, // the mod sends a ping message instead
  };
}

export class Feed extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.events = eventSource(env.FUNTIME_TOKEN);
    const { sql } = ctx.storage;
    for (const statement of SCHEMA) sql.exec(statement);
    const db = { query: async (text, params = []) => sql.exec(text.replace(/\$(\d+)/g, '?$1'), ...params.map((p) => p ?? null)).toArray() };
    db.one = async (text, params) => (await db.query(text, params))[0] || null;
    payments.configure(CONFIG);
    this.hub = createHub(db);
    this.routers = [webRoutes(db, CONFIG, this.hub), mcRoutes(db, CONFIG, this.hub), curseForge(env.CURSEFORGE_API_KEY)];
    this.limit = S.rateLimit(600, 60e3);
  }

  async fetch(request) {
    const url = new URL(request.url);
    if (url.pathname === '/ws') {
      if (request.headers.get('upgrade') !== 'websocket') return new Response('websocket only', { status: 426 });
      const [client, server] = Object.values(new WebSocketPair());
      server.accept();
      server.binaryType = 'arraybuffer';
      this.hub.connect(adapt(server));
      return new Response(null, { status: 101, webSocket: client });
    }
    const path = url.pathname.slice(4), json = (value, status = 200) => Response.json(value, { status, headers: { 'cache-control': 'no-store' } });
    if (request.method === 'GET' && path === '/funtime/events') {
      const [status, value] = await this.events();
      return json(value, status);
    }
    if (request.method === 'GET' && path === '/health') return json({ ok: true, name: 'aetheris', payments: payments.mode(CONFIG) });
    const ip = request.headers.get('cf-connecting-ip') || '';
    let busy = true;
    this.limit({ ip }, { status: () => ({ set: () => ({ json() {} }) }) }, () => { busy = false; });
    if (busy) return json({ error: 'rate_limited' }, 429);
    try {
      const incoming = { ip, headers: request.headers, query: Object.fromEntries(url.searchParams), body: await body(request, BODY_LIMIT) };
      for (const router of this.routers) {
        const response = await router.handle(request.method, path, incoming);
        if (response) return response;
      }
      return json({ error: 'not_found' }, 404);
    } catch (error) {
      if (!error.status) console.error(request.method, path, error.stack || error.message);
      return json({ error: error.status ? error.message : 'internal' }, error.status || 500);
    }
  }
}

export default {
  async fetch(request, env) {
    const { pathname } = new URL(request.url);
    if (pathname !== '/ws' && !pathname.startsWith('/api/')) return new Response('not found', { status: 404 });
    return env.FEED.get(env.FEED.idFromName('main')).fetch(request);
  }
};
