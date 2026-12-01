// Service worker: salva i file del gioco per giocare anche senza connessione.
// Strategia: risposta dalla cache, aggiornamento in background (nuova versione al prossimo avvio).
const CACHE = 'poliziesco-gso-v1';
const FILES = [
  './', 'index.html', 'game.js', 'manifest.webmanifest',
  'img/cop_front.png', 'img/cop_side.png', 'img/cop_run.png', 'img/cop_jump.png',
  'img/cop_shoot.png', 'img/cop_pickup.png', 'img/cop_victory.png',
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
