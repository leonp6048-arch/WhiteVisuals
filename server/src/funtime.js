'use strict';

// One upstream snapshot for all launchers. Never forward upstream headers or error bodies.
// Shared by the Express server and the Cloudflare Worker (events-worker/): returns [status, body].
function eventSource(token, request = fetch, clock = Date.now) {
  let snapshot, pending, next = 0, reason = 'starting';
  async function refresh() {
    next = clock() + 30000;
    const response = await request('https://api.funtime.su/v2/events', {
      headers: { 'client-token': token }, redirect: 'manual', signal: AbortSignal.timeout(10000)
    });
    if (response.status === 429) {
      const retry = response.headers.get('retry-after');
      next = Math.max(next, Number.isFinite(Number(retry)) ? clock() + Number(retry)*1000 : Date.parse(retry) || next);
    }
    if (!response.ok) { reason = 'upstream_' + response.status; return; }
    const body = await response.json();
    const rows = [];
    function collect(value, server, depth = 0) {
      if (!value || typeof value !== 'object' || depth > 5 || rows.length >= 1000) return;
      if (Array.isArray(value)) return value.forEach(v => collect(v, server, depth + 1));
      const id = /^(?:an(?:archy)?[-_ ]?)?(\d{1,4})$/i.exec(String(value.server ?? value.anarchy ?? server))?.[1];
      const soon = value.nextScheduledEventInSeconds;
      if (id && Number.isFinite(soon) && soon >= 0 && soon <= 86400)
        rows.push({server:id, name:'', type:'SOON', phase:'', loot:'', seconds:Math.floor(soon), xyz:null});
      if (id && (value.name || value.type || value.timeLeftSeconds != null) && !value.events) {
        const clean = s => typeof s === 'string' ? s.replace(/[\x00-\x1f§]/g, '').slice(0, 64) : '';
        const seconds = value.timeLeftSeconds;
        const pos = value.coordinates ?? value.location ?? value.coords ?? value;
        const xyz = Array.isArray(pos) ? pos.slice(0,3) : [pos.x, pos.y, pos.z];
        rows.push({server:id, name:clean(value.name), type:clean(value.type),
          phase:clean(value.phase ?? value.stage ?? value.status), loot:clean(value.loot?.code ?? value.loot?.name ?? value.loot ?? value.rarity),
          seconds:Number.isFinite(seconds) && seconds >= 0 && seconds <= 86400 ? Math.floor(seconds) : null,
          xyz:xyz.length === 3 && xyz.every(n => Number.isFinite(n) && Math.abs(n)<30000000) ? xyz.map(Math.floor) : null});
        return;
      }
      for (const [k,v] of Object.entries(value)) {
        if (/^(data|events|items|servers|result)$/i.test(k)) collect(v,id,depth+1);
        else if (/^(an(archy)?)?\d{1,4}$/i.test(k)) collect(v,k,depth+1);
      }
    }
    collect(body);
    if (!rows.length && ![body, body?.events, body?.data, body?.data?.events].some(a=>Array.isArray(a)&&!a.length)) { reason = 'unknown_shape'; return; }
    snapshot = {rows, at:clock()};
  }
  return async () => {
    if (!token) return [503, {error:'not_configured'}];
    if (!pending && clock() >= next) pending = refresh().catch(e=>{ reason = 'network: ' + String(e?.message).slice(0,80); }).finally(()=>{pending=null;});
    if (pending) await pending;
    if (!snapshot || clock()-snapshot.at > 300000) return [503, {error:'unavailable', reason}];
    return [200, {events:snapshot.rows, ageMs:clock()-snapshot.at}];
  };
}
function eventFeed(token, request, clock) {
  const get = eventSource(token, request, clock);
  return async (_req,res) => {
    res.set('Cache-Control','no-store');
    const [status, body] = await get();
    res.status(status).json(body);
  };
}
module.exports = { eventSource, eventFeed };
