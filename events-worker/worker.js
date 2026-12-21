// FunTime event feed on Cloudflare Workers (free plan).
// One Durable Object holds the shared snapshot, so every launcher worldwide shares one upstream call per 30 s.
import { DurableObject } from 'cloudflare:workers';
import { eventSource } from '../server/src/funtime.js';

export class Feed extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.get = eventSource(env.FUNTIME_TOKEN);
  }
  async fetch() {
    const [status, body] = await this.get();
    return Response.json(body, { status, headers: { 'cache-control': 'no-store' } });
  }
}

export default {
  async fetch(request, env) {
    const { pathname } = new URL(request.url);
    if (request.method !== 'GET' || pathname !== '/api/funtime/events') return new Response('not found', { status: 404 });
    return env.FEED.get(env.FEED.idFromName('main')).fetch(request);
  }
};
