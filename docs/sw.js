// Service worker: salva i file del gioco per giocare anche senza connessione.
// Strategia: risposta dalla cache, aggiornamento in background (nuova versione al prossimo avvio).
const CACHE = 'gso-v3';
const FILES = [
  './', 'index.html', 'art.js', 'game.js', 'manifest.webmanifest',
  'img/gso/car.png',
  'img/gso/s_dizzy.png',
  'img/gso/s_head.png',
  'img/gso/s_pickup.png',
  'img/gso/s_portrait.png',
  'img/gso/s_run1.png',
  'img/gso/s_run2.png',
  'img/gso/s_run3.png',
  'img/gso/s_run4.png',
  'img/gso/s_run5.png',
  'img/gso/s_run6.png',
  'img/gso/s_run7.png',
  'img/gso/s_run8.png',
  'img/gso/s_run9.png',
  'img/gso/s_shoot.png',
  'img/gso/s_victory.png',
  'img/gso/s_walk1.png',
  'img/gso/s_walk2.png',
  'img/gso/s_walk3.png',
  'img/gso/s_walk4.png',
  'img/gso/s_walk5.png',
  'img/gso/s_walk6.png',
  'img/gso/t_portrait.png',
  'img/gso/t_run1.png',
  'img/gso/t_run2.png',
  'img/gso/t_sneak1.png',
  'img/gso/t_sneak2.png',
  'img/gso/t_sneak3.png',
  'img/gso/t_sneak4.png',
  'img/gso/t_sneak5.png',
  'img/gso/t_surprised.png',
  'img/gso/w_pickup.png',
  'img/gso/w_portrait.png',
  'img/gso/w_run1.png',
  'img/gso/w_run2.png',
  'img/gso/w_run3.png',
  'img/gso/w_run4.png',
  'img/gso/w_run5.png',
  'img/gso/w_run6.png',
  'img/gso/w_shoot.png',
  'img/gso/w_stand1.png',
  'img/gso/w_stand2.png',
  'img/gso/w_stand3.png',
  'img/gso/w_victory.png',
  'img/gso/w_walk1.png',
  'img/gso/w_walk2.png',
  'img/gso/w_walk3.png',
  'img/gso/w_walk4.png',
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
