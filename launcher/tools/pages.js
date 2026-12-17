/* Website ohne Server für GitHub Pages:  node launcher/tools/pages.js
   Legt den Commit auf den Zweig gh-pages (nur Website und Downloads); hochladen: git push origin gh-pages.
   Konten, Shop und Auto-Update brauchen den Server und sind dort aus (js/app.js, STATIC). */
'use strict';
const { execFileSync } = require('node:child_process');
const crypto = require('node:crypto');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const project = path.join(__dirname, '..', '..');
const SITE = ['sw.js', 'index.html', 'agb.html', 'datenschutz.html', 'impressum.html', 'lizenzen.html', 'widerruf.html', 'assets', 'css', 'js'];

const html = fs.readFileSync(path.join(project, 'index.html'), 'utf8');
const setup = /<meta name="wv-download" content="([^"]+)">/.exec(html)[1];
const folder = path.dirname(setup), name = path.basename(setup);
const files = fs.readdirSync(path.join(project, folder));
const parts = files.filter((f) => f.startsWith(`${name}.part`)).sort((a, b) => a.localeCompare(b, 'en', { numeric: true }));
const mod = files.find((f) => f.endsWith('.jar'));
if (!parts.length || !mod) throw new Error(`In ${folder} fehlen Setup-Teile oder Mod-Datei`);
const sum = crypto.createHash('sha256');
let size = 0;
for (const part of parts) {
  const bytes = fs.readFileSync(path.join(project, folder, part));
  sum.update(bytes);
  size += bytes.length;
}

const page = html.replace('<meta name="wv-api" content="">', `<meta name="wv-static" content="${parts.length} ${sum.digest('hex')} ${folder}/${mod} ${size}">`)
  .replace('data-action="register" data-i18n="hero.cta"', 'data-action="download" data-i18n="dl.button"');
if (!page.includes('wv-static') || !page.includes('data-i18n="dl.button"')) throw new Error('index.html passt nicht mehr zu tools/pages.js');

// Eigener Index: der Arbeitsordner und sein Index bleiben unberührt
const index = path.join(os.tmpdir(), `nightclient-pages-${process.pid}`);
const git = (args, input) => execFileSync('git', args, { cwd: project, input, encoding: 'utf8', env: { ...process.env, GIT_INDEX_FILE: index } }).trim();
git(['read-tree', '--empty']);
git(['add', '--', ...SITE, folder]); // nur die aktuelle Fassung
for (const [file, content] of [['index.html', page], ['.nojekyll', '']]) git(['update-index', '--add', '--cacheinfo', `100644,${git(['hash-object', '-w', '--stdin'], content)},${file}`]);
const listed = git(['ls-files']).split('\n');
const odd = listed.filter((f) => !/^(?:\.nojekyll|sw\.js|[a-z]+\.html|(?:assets|css|js|releases)\/)/.test(f) || /\.pem|\.env/.test(f));
if (odd.length) throw new Error(`Gehört nicht auf die Website: ${odd.join(', ')}`);
const commit = git(['-c', 'user.name=WhiteVisuals', '-c', 'user.email=release@whitevisuals.invalid', 'commit-tree', git(['write-tree']), '-m', `Website ${folder}`]);
git(['update-ref', 'refs/heads/gh-pages', commit]);
console.log(`gh-pages = ${commit.slice(0, 8)}, ${listed.length} Dateien. Hochladen: git push -f origin gh-pages`);
