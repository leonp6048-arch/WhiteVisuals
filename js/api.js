/* Verbindung der Website zum WhiteVisuals-Server. Ohne Server (oder als Datei geöffnet) bleibt die Seite eine Demo,
   die nur im Browser speichert. Adresse: <meta name="wv-api" content="https://…">, leer = dieselbe Adresse wie die Seite. */
(function (root) {
  'use strict';

  const TOKEN = 'wv-token';

  function createApi({ base = '', fetchImpl = (...args) => fetch(...args), storage = null, timeout = 8000 } = {}) {
    const url = base.replace(/\/+$/, '');
    let token = null;
    try { token = storage?.getItem(TOKEN) || null; } catch (e) { /* Speicher gesperrt */ }
    const keep = (value) => {
      token = value;
      try { if (value) storage?.setItem(TOKEN, value); else storage?.removeItem(TOKEN); } catch (e) { /* nur bis zum Neuladen */ }
    };

    /* Antwort als Objekt; Fehler als Error mit .code (Server) oder 'offline' */
    async function call(method, path, body) {
      let response;
      let data = null;
      try {
        response = await fetchImpl(`${url}/api${path}`, {
          method, signal: AbortSignal.timeout(timeout),
          headers: { ...(token && { Authorization: `Bearer ${token}` }), ...(body !== undefined && { 'Content-Type': 'application/json' }) },
          body: body === undefined ? undefined : JSON.stringify(body),
        });
        data = await response.json();
      } catch (e) {
        throw Object.assign(new Error('offline'), { code: 'offline' });
      }
      if (!response.ok) {
        if (response.status === 401 && token && !path.startsWith('/auth/')) keep(null);
        throw Object.assign(new Error(data.error || 'error'), { code: data.error || 'error', status: response.status });
      }
      return data;
    }

    const session = async (path, body) => {
      const result = await call('POST', path, body);
      keep(result.token);
      return result.me;
    };

    return {
      /* Gibt es einen WhiteVisuals-Server? Ergebnis: {payments} oder null */
      async detect() {
        try {
          const health = await call('GET', '/health');
          return health.ok && health.name === 'whitevisuals' ? health : null;
        } catch (e) {
          return null;
        }
      },
      signedIn: () => Boolean(token),
      register: (body) => session('/auth/register', body),
      login: (body) => session('/auth/login', body),
      async logout() {
        try { await call('POST', '/auth/logout'); } catch (e) { /* lokal abmelden reicht */ }
        keep(null);
      },
      me: () => call('GET', '/me'),
      update: (body) => call('PUT', '/me', body),
      remove: async (password) => { await call('DELETE', '/me', { password }); keep(null); },
      exportData: () => call('GET', '/me/export'),
      linkCode: () => call('POST', '/me/link-code'),
      unlink: (uuid) => call('DELETE', `/me/players/${encodeURIComponent(uuid)}`),
      friends: () => call('GET', '/me/friends'),
      checkout: (body) => call('POST', '/shop/checkout', body),
      promo: (body) => call('POST', '/shop/promo', body),
      saveConfig: (body) => call('POST', '/me/configs', body),
      removeConfig: (id) => call('DELETE', `/me/configs/${encodeURIComponent(id)}`),
    };
  }

  /* Antwort des Servers in die Form, die die Oberfläche kennt (siehe logic.js sanitize) */
  function accountFrom(me, previous) {
    return {
      name: me.name,
      plan: me.plan,
      owned: me.owned,
      look: { ...(previous?.look || {}), ...me.look },
      purchases: me.purchases.map((p) => (p.kind === 'item' ? { item: p.ref, date: p.date, provider: p.provider } : { id: p.ref, date: p.date, provider: p.provider })),
      modules: previous?.modules,
      configs: me.configs.map((c) => ({ id: c.id, name: c.name, modules: c.modules || [] })),
      players: me.players,
    };
  }

  const api = { createApi, accountFrom };
  if (typeof module !== 'undefined') module.exports = api;
  else root.WVApi = api;
})(this);
