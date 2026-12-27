'use strict';
/* CurseForge für die Werkstatt im Launcher: nur Fabric-Mods für Minecraft, nur lesend. Der Schlüssel bleibt auf dem Server,
   der Launcher bekommt nur die Felder, die er zeigt oder zum Laden braucht. Läuft in Express und im Worker (events-worker/). */
const express = require('express');

const MINECRAFT = 432, MODS = 6, FABRIC = 4, REQUIRED = 3, PAGE = 20;
const card = (m) => ({
  id: String(m.id), slug: m.slug, title: m.name, text: m.summary || '', author: m.authors?.[0]?.name || '',
  downloads: m.downloadCount || 0, icon: m.logo?.thumbnailUrl || '', page: m.links?.websiteUrl || '',
});
const hash = (file, algo) => file.hashes?.find((h) => h.algo === algo)?.value?.toLowerCase() || '';

module.exports = function curseForge(key, request = fetch) {
  const router = express.Router();
  /* handler liefert den Pfad bei CurseForge (null = ungültige Anfrage), shape formt die Antwort */
  const route = (path, handler, shape) => router.get(path, async (req, res) => {
    if (!key) return res.status(503).json({ error: 'not_configured' });
    const target = handler(req);
    if (!target) return res.status(400).json({ error: 'bad_request' });
    try {
      const response = await request(`https://api.curseforge.com/v1/${target}`, { headers: { 'x-api-key': key, Accept: 'application/json' }, signal: AbortSignal.timeout(15000) });
      if (!response.ok) throw new Error(`upstream_${response.status}`);
      res.json(shape(await response.json()));
    } catch (error) {
      console.error('CurseForge:', String(error?.message).slice(0, 80));
      res.status(502).json({ error: 'unavailable' });
    }
  });
  const version = (req) => (/^\d+(\.\d+){1,2}$/.test(req.query.version) ? req.query.version : null);
  const id = (req) => (/^\d{1,10}$/.test(req.params.id) ? req.params.id : null);

  route('/curseforge/search', (req) => {
    const index = Number(req.query.offset || 0);
    if (!version(req) || !Number.isInteger(index) || index < 0 || index > 9000) return null;
    return `mods/search?${new URLSearchParams({ gameId: MINECRAFT, classId: MODS, gameVersion: version(req), modLoaderType: FABRIC,
      searchFilter: String(req.query.q || '').slice(0, 80), sortField: 2, sortOrder: 'desc', index, pageSize: PAGE })}`;
  }, ({ data, pagination }) => ({ hits: data.map(card), more: pagination.index + pagination.resultCount < pagination.totalCount }));
  route('/curseforge/mods/:id', (req) => id(req) && `mods/${id(req)}`, ({ data }) => card(data));
  route('/curseforge/mods/:id/files', (req) => id(req) && version(req) && `mods/${id(req)}/files?${new URLSearchParams({ gameVersion: version(req), modLoaderType: FABRIC, pageSize: PAGE })}`,
    ({ data }) => ({ files: data.filter((f) => f.isAvailable).map((f) => ({
      name: f.fileName, title: f.displayName || f.fileName, url: f.downloadUrl || '', size: f.fileLength, release: f.releaseType === 1, sha1: hash(f, 1), md5: hash(f, 2),
      deps: (f.dependencies || []).filter((d) => d.relationType === REQUIRED).map((d) => String(d.modId)),
    })) }));
  return router;
};
