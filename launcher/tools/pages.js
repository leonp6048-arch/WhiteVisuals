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

// Launcher für macOS und Linux (launcher/tools/platforms.py --place): je Datei Teile, Prüfsumme, Größe
const extra = 'releases/launcher';
const repo = /github\.com[/:]([^/]+\/[^/.]+)/.exec(execFileSync('git', ['remote', 'get-url', 'origin'], { cwd: project, encoding: 'utf8' }))[1];
const MAC_RELEASE = `https://github.com/${repo}/releases/download/launcher-macos`;
const others = (fs.existsSync(path.join(project, extra)) ? fs.readdirSync(path.join(project, extra)) : [])
  .filter((f) => /\.part1$/.test(f)).map((f) => f.slice(0, -'.part1'.length)).sort().map((file) => {
    const pieces = fs.readdirSync(path.join(project, extra)).filter((f) => f.startsWith(`${file}.part`));
    const hash = crypto.createHash('sha256');
    let bytes = 0;
    for (let i = 1; i <= pieces.length; i++) {
      const data = fs.readFileSync(path.join(project, extra, `${file}.part${i}`));
      hash.update(data);
      bytes += data.length;
    }
    // macOS: die auf einem Mac signierte Fassung aus dem Release (.github/workflows/macos-sign.yml), direkt verlinkt
    if (/-macOS-/.test(file)) return `${MAC_RELEASE}/${file}|0|-|0`; // Größe der signierten Fassung kennt erst das Release
    return `${extra}/${file}|${pieces.length}|${hash.digest('hex')}|${bytes}`;
  });
const setupSum = sum.digest('hex');
const filesMeta = [`${setup}|${parts.length}|${setupSum}|${size}`, ...others].join(' ');
// Konten, Shop und Freunde laufen über denselben Server wie Launcher und Mod (CORS_ORIGINS dort enthält die Pages-Adresse)
const server = JSON.parse(fs.readFileSync(path.join(project, 'launcher', 'release.json'), 'utf8')).server || '';
const page = html.replace('<meta name="wv-api" content="">', `<meta name="wv-api" content="${server}"><meta name="wv-static" content="${parts.length} ${setupSum} - ${size}"><meta name="wv-files" content="${filesMeta}">`)
  .replaceAll('data-action="register" data-i18n="hero.cta"', 'data-action="download" data-i18n="dl.button"');
if (!page.includes('wv-static') || !page.includes('data-i18n="dl.button"')) throw new Error('index.html passt nicht mehr zu tools/pages.js');

// Eigener Index: der Arbeitsordner und sein Index bleiben unberührt
const index = path.join(os.tmpdir(), `nightclient-pages-${process.pid}`);
const git = (args, input) => execFileSync('git', args, { cwd: project, input, encoding: 'utf8', env: { ...process.env, GIT_INDEX_FILE: index } }).trim();
git(['read-tree', '--empty']);
// nur die Setup-Teile der aktuellen Fassung: die Mod-Datei allein kommt nie auf die Website (Weitergabe ohne Launcher)
git(['add', '--', ...SITE, ...parts.map((part) => `${folder}/${part}`), ...(others.length ? [extra] : [])]);
for (const [file, content] of [['index.html', page], ['.nojekyll', '']]) git(['update-index', '--add', '--cacheinfo', `100644,${git(['hash-object', '-w', '--stdin'], content)},${file}`]);
const listed = git(['ls-files']).split('\n');
const odd = listed.filter((f) => !/^(?:\.nojekyll|sw\.js|[a-z]+\.html|(?:assets|css|js|releases)\/)/.test(f) || /\.pem|\.env|\.jar$/.test(f));
if (odd.length) throw new Error(`Gehört nicht auf die Website: ${odd.join(', ')}`);
const commit = git(['-c', 'user.name=WhiteVisuals', '-c', 'user.email=release@whitevisuals.invalid', 'commit-tree', git(['write-tree']), '-m', `Website ${folder}`]);
git(['update-ref', 'refs/heads/gh-pages', commit]);
console.log(`gh-pages = ${commit.slice(0, 8)}, ${listed.length} Dateien. Hochladen: git push -f origin gh-pages`);
