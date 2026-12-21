'use strict';

// One upstream snapshot for all launchers. Never forward upstream headers or error bodies.
function eventFeed(token, request = fetch, clock = Date.now) {
  let snapshot, pending, next = 0;
  async function refresh() {
    next = clock() + 30000;
    const response = await request('https://api.funtime.su/v2/events', {
      headers: { 'client-token': token }, redirect: 'error', signal: AbortSignal.timeout(10000)
    });
    if (response.status === 429) {
      const retry = response.headers.get('retry-after');
      next = Math.max(next, Number.isFinite(Number(retry)) ? clock() + Number(retry)*1000 : Date.parse(retry) || next);
    }
    if (!response.ok) return;
    const body = await response.json();
    const rows = [];
    function collect(value, server, depth = 0) {
      if (!value || typeof value !== 'object' || depth > 5 || rows.length >= 1000) return;
      if (Array.isArray(value)) return value.forEach(v => collect(v, server, depth + 1));
      const id = /^(?:an(?:archy)?[-_ ]?)?(\d{1,4})$/i.exec(String(value.server ?? value.anarchy ?? server))?.[1];
      if (id && (value.name || value.type || value.timeLeftSeconds != null) && !value.events) {
        const clean = s => typeof s === 'string' ? s.replace(/[\x00-\x1f§]/g, '').slice(0, 64) : '';
        const seconds = value.timeLeftSeconds;
        const pos = value.coordinates ?? value.location ?? value.coords ?? value;
        const xyz = Array.isArray(pos) ? pos.slice(0,3) : [pos.x, pos.y, pos.z];
        rows.push({server:id, name:clean(value.name), type:clean(value.type),
          phase:clean(value.phase ?? value.stage ?? value.status), loot:clean(value.loot?.name ?? value.loot ?? value.rarity),
          seconds:Number.isFinite(seconds) && seconds >= 0 && seconds <= 86400 ? Math.floor(seconds) : null,
          xyz:xyz.length === 3 && xyz.every(n => Number.isFinite(n) && Math.abs(n)<30000000) ? xyz.map(Math.floor) : null});
        return;
      }
      for (const [k,v] of Object.entries(value)) {
        if (/^(data|events|servers|result)$/i.test(k)) collect(v,id,depth+1);
        else if (/^(an(archy)?)?\d{1,4}$/i.test(k)) collect(v,k,depth+1);
      }
    }
    collect(body);
    if (!rows.length && ![body, body?.events, body?.data, body?.data?.events].some(a=>Array.isArray(a)&&!a.length)) return;
    snapshot = {rows, at:clock()};
  }
  return async (_req,res) => {
    res.set('Cache-Control','no-store');
    if (!token) return res.status(503).json({error:'not_configured'});
    if (!pending && clock() >= next) pending = refresh().catch(()=>{}).finally(()=>{pending=null;});
    if (pending) await pending;
    if (!snapshot || clock()-snapshot.at > 90000) return res.status(503).json({error:'unavailable'});
    res.json({events:snapshot.rows, ageMs:clock()-snapshot.at});
  };
}
module.exports = { eventFeed };
