const SHELL = 'learn-anywhere-shell-v4';
self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(SHELL).then(async (cache) => {
    const response = await fetch('/');
    if (!response.ok) throw new Error('App shell unavailable');
    await cache.put('/', response);
    // Cache every chunk, not only those index.html names: lazy screens (offline practice among them) may already
    // have loaded before this worker took control, and must still open after a reload without a network.
    const manifest = await (await fetch('/asset-manifest.json', { cache: 'no-store' })).json();
    const assets = Object.values(manifest)
      .flatMap((entry) => [entry.file, ...(entry.css ?? []), ...(entry.assets ?? [])])
      .map((file) => `/${file}`);
    await cache.addAll([...new Set(['/favicon.svg', '/manifest.webmanifest', ...assets])]);
  }));
  self.skipWaiting();
});
self.addEventListener('activate', (event) => {
  event.waitUntil(caches.keys().then((keys) => Promise.all(keys.filter((key) => key !== SHELL).map((key) => caches.delete(key)))));
  self.clients.claim();
});
self.addEventListener('fetch', (event) => {
  const request = event.request;
  const url = new URL(request.url);
  if (request.method !== 'GET' || url.origin !== self.location.origin || url.pathname.startsWith('/api/')) return;
  if (request.mode === 'navigate') {
    event.respondWith(fetch(request).catch(() => caches.match('/')));
    return;
  }
  // Bundled assets are public and immutable; Vite may add Vary: Origin, so ignore it for these files.
  event.respondWith(caches.match(request, { ignoreVary: true }).then((cached) => cached || fetch(request).then((response) => {
    if (response.ok && (url.pathname.startsWith('/assets/') || url.pathname === '/favicon.svg')) {
      const copy = response.clone(); void caches.open(SHELL).then((cache) => cache.put(request, copy));
    }
    return response;
  })));
});
