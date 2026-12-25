'use strict';
/* So viel Express, wie die Routen in server/src brauchen: Router, Zwischenschritte, req und res. Der Worker läuft ohne Node-Server. */
const { Buffer } = require('node:buffer');

function reply(done) {
  const headers = new Headers({ 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' });
  let status = 200;
  const finish = (body) => done(new Response(body, { status, headers }));
  const res = {
    status(code) { status = code; return res; },
    set(name, value) {
      for (const [k, v] of typeof name === 'object' ? Object.entries(name) : [[name, value]]) headers.set(k, String(v));
      return res;
    },
    type(value) { return res.set('Content-Type', value); },
    json(value) { res.type('application/json'); finish(JSON.stringify(value)); return res; },
    send(body) { finish(body); return res; },
  };
  return res;
}

function Router() {
  const routes = [];
  const router = {
    /* Antwort oder null, wenn keine Route passt */
    async handle(method, path, request) {
      for (const route of routes) {
        const match = route.method === method && route.pattern.exec(path);
        if (!match) continue;
        const req = { ...request, get: (name) => request.headers.get(name), params: {} };
        try {
          route.names.forEach((name, i) => { req.params[name] = decodeURIComponent(match[i + 1]); });
        } catch {
          return null;
        }
        return new Promise((resolve, reject) => {
          const res = reply(resolve);
          const step = async (i) => { await route.steps[i](req, res, () => step(i + 1).catch(reject)); };
          step(0).catch(reject);
        });
      }
      return null;
    },
  };
  for (const method of ['get', 'post', 'put', 'delete']) {
    router[method] = (path, ...steps) => {
      const names = [];
      const pattern = new RegExp(`^${path.replace(/:(\w+)/g, (_, name) => { names.push(name); return '([^/]+)'; })}$`);
      routes.push({ method: method.toUpperCase(), pattern, names, steps });
      return router;
    };
  }
  return router;
}

/* JSON-Körper wie express.json({ limit }): undefined ohne Körper, Fehler mit status */
async function body(request, limit) {
  if (!/json/.test(request.headers.get('content-type') || '')) return undefined;
  const bytes = Buffer.from(await request.arrayBuffer());
  if (bytes.length > limit) throw Object.assign(new Error('too_large'), { status: 413 });
  try { return JSON.parse(bytes.toString('utf8')); } catch { throw Object.assign(new Error('bad_request'), { status: 400 }); }
}

module.exports = { Router, body };
