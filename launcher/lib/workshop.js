/* Werkstatt: Fabric-Mods von Modrinth oder CurseForge suchen, prüfen und in die eigene Instanz legen. Reines Node, ohne Electron.
   Modrinth wird direkt gefragt; CurseForge verlangt einen Schlüssel, darum läuft es über unseren Server (server/src/curseforge.js).
   Jede Datei kommt vom Netz der Quelle selbst und muss zu Größe und Prüfsumme passen. */
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const { createHash } = require('node:crypto');
const mc = require('./minecraft.js');

const failure = (code, extra) => Object.assign(new Error(code), { code, ...extra });
const PAGE = 20;
const API = 'https://api.modrinth.com/v2';
/* Diese Dateien verwaltet der Launcher in der vollen Fassung selbst (feste, getestete Versionen) */
const MANAGED_SLUGS = ['fabric-api', 'sodium', 'iris', 'irisshaders', 'hold-my-items', 'not-enough-animations'];
const MANAGED_JARS = [/^fabric-api-/, mc.SHADER_MODS, mc.HMI_JARS, mc.NEA_JARS];
const managed = (version, name) => version === mc.MOD_MC && MANAGED_JARS.some((jar) => jar.test(name));
const own = (name) => mc.MOD_JAR.test(name) || mc.LITE_JAR.test(name);

const query = (values) => new URLSearchParams(values).toString();
const list = (...values) => JSON.stringify(values);
async function json(get, url) {
  let bytes;
  try { bytes = await get(url, 20000); } catch (error) { throw error.code === 'cfSetup' ? error : failure('modOffline'); }
  try { return JSON.parse(bytes.toString('utf8')); } catch { throw failure('modOffline'); }
}

const modrinth = {
  id: /^[\w-]{1,64}$/, host: /^https:\/\/cdn\.modrinth\.com\//,
  async search({ get }, version, text, offset) {
    // rein serverseitige Mods bleiben draußen
    const facets = JSON.stringify([['project_type:mod'], ['categories:fabric'], [`versions:${version}`], ['client_side:required', 'client_side:optional', 'client_side:unknown']]);
    const data = await json(get, `${API}/search?${query({ query: text, facets, index: text ? 'relevance' : 'downloads', offset, limit: PAGE })}`);
    return { more: data.offset + data.hits.length < data.total_hits, hits: data.hits.map((h) => ({
      id: h.project_id, slug: h.slug, title: h.title, text: h.description, author: h.author, downloads: h.downloads, icon: h.icon_url || '', page: `https://modrinth.com/mod/${h.slug}` })) };
  },
  async card({ get }, id) {
    const p = await json(get, `${API}/project/${id}`);
    return { id: p.id, title: p.title, icon: p.icon_url || '', page: `https://modrinth.com/mod/${p.slug}` };
  },
  versions: ({ get }, version, id) => json(get, `${API}/project/${id}/version?${query({ loaders: list('fabric'), game_versions: list(version) })}`),
  jar: (v) => v?.files.find((f) => f.primary) || v?.files[0],
  async files(net, version, id) {
    return (await this.versions(net, version, id)).filter((v) => this.jar(v)).map((v) => ({ name: this.jar(v).filename, label: v.version_number, release: v.version_type === 'release' }));
  },
  async file(net, version, id, name) {
    const { get } = net, versions = await this.versions(net, version, id);
    const chosen = name ? versions.find((v) => this.jar(v)?.filename === name) : versions.find((v) => v.version_type === 'release') || versions[0];
    const file = this.jar(chosen);
    if (!file) return null;
    const deps = [];
    for (const d of chosen.dependencies.filter((d) => d.dependency_type === 'required')) {
      if (d.project_id) deps.push(d.project_id);
      else if (d.version_id) deps.push((await json(get, `${API}/version/${d.version_id}`)).project_id);
    }
    return { name: file.filename, url: file.url, size: file.size, sum: ['sha512', file.hashes.sha512], deps };
  },
};

/* Ohne Schlüssel antwortet der Server mit 503, eine ältere Fassung des Servers mit 404 */
const viaServer = ({ get, server }, route) => json(async (...args) => {
  try { return await get(...args); } catch (error) { if (/HTTP (404|503)/.test(error.message)) throw failure('cfSetup'); throw error; }
}, `${server}/api/curseforge/${route}`);
const curseforge = {
  id: /^\d{1,10}$/, host: /^https:\/\/[\w-]+\.forgecdn\.net\//,
  search: (net, version, text, offset) => viaServer(net, `search?${query({ q: text, version, offset })}`),
  card: (net, id) => viaServer(net, `mods/${id}`),
  files: async (net, version, id) => (await viaServer(net, `mods/${id}/files?${query({ version })}`)).files.map((f) => ({ ...f, label: f.title || f.name })),
  async file(net, version, id, name) {
    const files = await this.files(net, version, id);
    const file = name ? files.find((f) => f.name === name) : files.find((f) => f.release) || files[0];
    return file ? { ...file, sum: file.sha1 ? ['sha1', file.sha1] : ['md5', file.md5] } : null;
  },
};
const SOURCES = { modrinth, curseforge };
const sourceOf = (name) => { if (!Object.hasOwn(SOURCES, name)) throw failure('modOffline'); return SOURCES[name]; };

/* ---------- Bestand: die Jars im mods-Ordner; workshop.json weiß dazu, woher sie kommen ---------- */
const recordFile = (instance) => path.join(instance, 'whitevisuals', 'workshop.json');
function records(instance) {
  try { const data = JSON.parse(fs.readFileSync(recordFile(instance), 'utf8')); return data && typeof data === 'object' && !Array.isArray(data) ? data : {}; } catch { return {}; }
}
/* Auch selbst hineingelegte Mods; ohne Aetheris und ohne das, was der Launcher selbst verwaltet */
function installed(instance, version) {
  let names;
  try { names = fs.readdirSync(path.join(instance, 'mods')); } catch { return []; }
  const known = records(instance);
  return names.filter((name) => /\.jar$/i.test(name) && !own(name) && !managed(version, name))
    .map((file) => ({ file, title: file.replace(/\.jar$/i, ''), ...known[file] })).sort((a, b) => a.title.localeCompare(b.title));
}

async function search(net, version, { source, text = '', offset = 0 }) {
  const result = await sourceOf(source).search(net, version, String(text).trim().slice(0, 80), Math.max(0, Math.trunc(offset) || 0));
  return { ...result, hits: result.hits.map((hit) => ({ ...hit, managed: version === mc.MOD_MC && MANAGED_SLUGS.includes(hit.slug) })) };
}

/* Fassungen eines Mods zum Auswählen, die gewählte Minecraft-Version zuerst; je Version die neuesten paar */
async function versions(net, all, { source, id }) {
  const from = sourceOf(source);
  if (!from.id.test(String(id))) throw failure('noModFile');
  const found = await Promise.all(all.map(async (mc, i) => (await from.files(net, mc, String(id))).slice(0, i ? 2 : 6).map(({ name, label }) => ({ mc, name, label }))));
  return found.flat();
}

/* Mod samt benötigten Bibliotheken: erst alles suchen, laden und prüfen, dann schreiben. Fehlt etwas, bleibt der Ordner, wie er war. */
async function install(net, instance, version, { source, id, file: name }, { variant = 'full' } = {}) {
  const from = sourceOf(source);
  const present = new Set(installed(instance, version).filter((m) => m.source === source).map((m) => m.id));
  const seen = new Set(), wanted = [], open = [String(id)];
  while (open.length) {
    const next = open.shift();
    if (!from.id.test(next)) throw failure('noModFile');
    if (seen.has(next) || (present.has(next) && next !== String(id))) continue;
    seen.add(next);
    if (seen.size > 40) throw failure('noModFile');
    const file = await from.file(net, version, next, next === String(id) && name);
    if (!file) throw failure('noModFile');
    if (managed(version, file.name)) {
      if (variant === 'noshaders' && mc.SHADER_MODS.test(file.name)) throw failure('needsShaders');
      continue;
    }
    const card = await from.card(net, next);
    // Manche Autoren erlauben das Laden nur auf der Seite von CurseForge
    if (!file.url) throw failure('modBlocked', { page: card.page });
    if (!/^[^\\/:*?"<>|\0]+\.jar$/i.test(file.name) || own(file.name) || !from.host.test(file.url) || !file.sum[1]) throw failure('modCheck');
    wanted.push({ file, card });
    open.push(...file.deps);
  }
  for (const item of wanted) {
    try { item.data = await net.get(item.file.url); } catch { throw failure('modOffline'); }
    const [kind, sum] = item.file.sum;
    if (item.data.length !== item.file.size || createHash(kind).update(item.data).digest('hex') !== sum) throw failure('modCheck');
  }
  const mods = path.join(instance, 'mods'), known = records(instance);
  fs.mkdirSync(mods, { recursive: true });
  for (const { file, card, data } of wanted) {
    const target = path.join(mods, file.name);
    fs.writeFileSync(`${target}.tmp`, data);
    fs.renameSync(`${target}.tmp`, target);
    for (const [name, old] of Object.entries(known)) {
      if (name === file.name || old.source !== source || old.id !== card.id) continue;
      fs.rmSync(path.join(mods, path.basename(name)), { force: true });
      delete known[name];
    }
    known[file.name] = { source, id: card.id, title: card.title, icon: card.icon, page: card.page };
  }
  mc.writeJson(recordFile(instance), known);
  return wanted.map((item) => item.card.title);
}

/* erase kommt vom Hauptprozess (Papierkorb) */
async function remove(instance, version, file, erase) {
  if (!installed(instance, version).some((m) => m.file === file)) return;
  await erase(path.join(instance, 'mods', file));
  const known = records(instance);
  delete known[file];
  mc.writeJson(recordFile(instance), known);
}

const isPage = (url) => /^https:\/\/(www\.)?(modrinth|curseforge)\.com\//.test(url);

module.exports = { search, versions, installed, install, remove, isPage };
