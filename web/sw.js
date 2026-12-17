const C = 'paker-wifi-v5', F = ['./', 'index.html', 'app.js', 'paker-ads.js', 'paker-theme.js', 'i18n.js', 'parsers.js', 'oui.js', 'style.css', 'icon.png'];
self.addEventListener('install', (e) => e.waitUntil(caches.open(C).then((c) => c.addAll(F)).then(() => self.skipWaiting())));
self.addEventListener('activate', (e) => e.waitUntil(caches.keys().then((k) => Promise.all(k.filter((x) => x !== C).map((x) => caches.delete(x)))).then(() => self.clients.claim())));
self.addEventListener('fetch', (e) => e.respondWith(fetch(e.request).catch(() => caches.match(e.request))));
