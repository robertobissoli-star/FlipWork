// Service worker: salva i file del gioco per giocare anche senza connessione.
// Strategia: risposta dalla cache, aggiornamento in background (nuova versione al prossimo avvio).
const CACHE = 'simonlemon-v1';
const FILES = [
  './', 'index.html', 'game.js', 'manifest.webmanifest',
  'img/simon_front.png', 'img/simon_throw.png', 'img/simon_pickup.png', 'img/simon_run.png',
  'img/simon_jump.png', 'img/simon_side.png', 'img/simon_victory.png', 'img/simon_death.png',
  'img/lemon.png', 'img/lemon_half.png', 'img/fx_star.png', 'img/splash_art.jpg',
  'img/icon-192.png', 'img/icon-512.png', 'img/apple-touch-icon.png'
];
self.addEventListener('install', e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(FILES)).then(() => self.skipWaiting()));
});
self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(k => k !== CACHE).map(k => caches.delete(k))))
    .then(() => self.clients.claim()));
});
self.addEventListener('fetch', e => {
  if (e.request.method !== 'GET') return;
  e.respondWith(caches.open(CACHE).then(async cache => {
    const cached = await cache.match(e.request);
    const fresh = fetch(e.request).then(r => { if (r.ok) cache.put(e.request, r.clone()); return r; }).catch(() => cached);
    return cached || fresh;
  }));
});
