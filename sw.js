/* Download des Launchers ohne Wartezeit: GitHub Pages nimmt keine Dateien über 100 MB, darum liegt das Setup in Teilen
   (releases/v…/AetherisClient-Setup.exe.part1 …). Dieser Service Worker fügt sie beim Herunterladen zusammen und gibt sie
   als eine Datei weiter: der Browser zeigt sofort seinen normalen Download mit Fortschritt. Nur für die Website ohne Server. */
'use strict';
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (event) => event.waitUntil(self.clients.claim()));

// Windows-Setup je Version, macOS/Linux im festen Ordner releases/launcher (launcher/tools/platforms.py)
const FILE = /^(?:AetherisClient-Setup\.exe|AetherisClient-macOS-(?:arm64|x64)\.zip|AetherisClient-Linux-x64\.tar\.gz)$/;
const SOURCE = /^releases\/(?:v[\d.]+\/(?:AetherisClient|WhiteVisuals)-Setup\.exe|launcher\/[^/]+)$/;

self.addEventListener('fetch', (event) => {
  const url = new URL(event.request.url);
  const name = url.pathname.split('/').pop();
  if (url.origin !== location.origin || !url.pathname.includes('/download/') || !FILE.test(name)) return;
  const src = url.searchParams.get('src') || '', parts = Number(url.searchParams.get('n')), size = Number(url.searchParams.get('size'));
  if (!SOURCE.test(src) || !FILE.test(src.split('/').pop()) || !(parts >= 1 && parts <= 16) || !(size > 0)) return; // nur die eigenen Teile
  const base = new URL(`../${src}`, url).href;
  let index = 0, reader = null;
  const body = new ReadableStream({
    async pull(controller) {
      for (;;) {
        if (!reader) {
          if (index === parts) return controller.close();
          const response = await fetch(`${base}.part${++index}`);
          if (!response.ok || !response.body) return controller.error(new Error(`Teil ${index}: ${response.status}`));
          reader = response.body.getReader();
        }
        const { done, value } = await reader.read();
        if (!done) return controller.enqueue(value);
        reader = null;
      }
    },
    cancel() { reader?.cancel(); },
  });
  event.respondWith(new Response(body, { headers: {
    'Content-Type': 'application/octet-stream', 'Content-Length': String(size), 'Content-Disposition': `attachment; filename="${name}"`,
  } }));
});
