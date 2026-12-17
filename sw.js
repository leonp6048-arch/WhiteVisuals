/* Download des Launchers ohne Wartezeit: GitHub Pages nimmt keine Dateien über 100 MB, darum liegt das Setup in Teilen
   (releases/v…/WhiteVisuals-Setup.exe.part1 …). Dieser Service Worker fügt sie beim Herunterladen zusammen und gibt sie
   als eine Datei weiter: der Browser zeigt sofort seinen normalen Download mit Fortschritt. Nur für die Website ohne Server. */
'use strict';
self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (event) => event.waitUntil(self.clients.claim()));

const SOURCE = /^releases\/v[\d.]+\/AetherisClient-0\.7\.0-Windows\.zip$/;

self.addEventListener('fetch', (event) => {
  const url = new URL(event.request.url);
  if (url.origin !== location.origin || !url.pathname.endsWith('/download/AetherisClient-0.7.0-Windows.zip')) return;
  const src = url.searchParams.get('src') || '', parts = Number(url.searchParams.get('n')), size = Number(url.searchParams.get('size'));
  if (!SOURCE.test(src) || !(parts >= 1 && parts <= 16) || !(size > 0)) return; // nur die eigenen Setup-Teile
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
    'Content-Type': 'application/octet-stream', 'Content-Length': String(size), 'Content-Disposition': 'attachment; filename="AetherisClient-0.7.0-Windows.zip"',
  } }));
});
