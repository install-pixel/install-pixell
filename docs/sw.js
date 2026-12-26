// Offline support. App code: network first (updates arrive on the next open), cache fallback.
// Big immutable assets (models, wasm, fonts): cache first.
const VERSION = 'kadr-1.2.0';
const SHELL = [
  './', 'index.html', 'manifest.webmanifest', 'css/app.css', 'vendor/delaunator.min.js',
  'js/app.js', 'js/backup.js', 'js/capture.js', 'js/compare.js', 'js/lock.js', 'js/share.js', 'js/db.js', 'js/env.js', 'js/history.js', 'js/i18n.js',
  'js/metrics.js', 'js/morph.js', 'js/overlay.js', 'js/photos.js', 'js/picker.js', 'js/settings.js', 'js/stage.js',
  'js/store.js', 'js/thumbs.js', 'js/ui.js', 'js/vision.js',
  'icons/icon-192.png', 'icons/icon-512.png',
  'fonts/manrope-cyrillic.woff2', 'fonts/manrope-latin.woff2', 'fonts/manrope-latin-ext.woff2',
];
const HEAVY = [
  'vendor/mediapipe/vision_bundle.mjs', 'vendor/mediapipe/wasm/vision_wasm_internal.js',
  'vendor/mediapipe/wasm/vision_wasm_internal.wasm', 'models/face_landmarker.task', 'models/pose_landmarker_lite.task',
];
const IMMUTABLE = /\/(vendor|models|fonts)\//;

self.addEventListener('install', e => {
  e.waitUntil((async () => {
    const c = await caches.open(VERSION);
    await c.addAll(SHELL);
    // heavy files: best effort, they are also cached on first use
    await Promise.all(HEAVY.map(u => c.add(u).catch(() => {})));
    self.skipWaiting();
  })());
});
self.addEventListener('activate', e => {
  e.waitUntil((async () => {
    for (const k of await caches.keys()) if (k !== VERSION) {
      // keep heavy assets from the old cache to avoid re-downloading them
      const old = await caches.open(k), cur = await caches.open(VERSION);
      for (const u of HEAVY) { const r = await old.match(u); if (r && !(await cur.match(u))) await cur.put(u, r); }
      await caches.delete(k);
    }
    await self.clients.claim();
  })());
});
self.addEventListener('fetch', e => {
  const req = e.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);
  if (url.origin !== location.origin) return;
  if (IMMUTABLE.test(url.pathname)) {
    e.respondWith((async () => {
      const c = await caches.open(VERSION);
      const hit = await c.match(req, { ignoreSearch: true });
      if (hit) return hit;
      const res = await fetch(req);
      if (res.ok) c.put(req, res.clone());
      return res;
    })());
    return;
  }
  e.respondWith((async () => {
    const c = await caches.open(VERSION);
    try {
      const res = await fetch(req, { cache: 'no-cache' });
      if (res.ok) c.put(req, res.clone());
      return res;
    } catch {
      const hit = await c.match(req, { ignoreSearch: true }) || (req.mode === 'navigate' ? await c.match('index.html') : null);
      if (hit) return hit;
      throw new Error('offline');
    }
  })());
});
