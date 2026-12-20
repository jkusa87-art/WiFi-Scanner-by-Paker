const PREFIX = 'paker-wifi-', C = PREFIX + 'v11-sdk-pilot';
const F = ['./', 'index.html', 'app.js', 'paker-ads.js', 'paker-theme.js', 'paker-settings-sdk.js', 'settings-profile-ui.js', 'settings-profile.css', 'i18n.js', 'parsers.js', 'oui.js', 'style.css', 'icon.png', 'register-sw.js', 'manifest.webmanifest'];
const urls = new Set(F.map(f => new URL(f, self.registration.scope).href));
self.addEventListener('install', e => e.waitUntil(caches.open(C).then(c => c.addAll(F)).then(() => self.skipWaiting())));
self.addEventListener('activate', e => e.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(k => k.startsWith(PREFIX) && k !== C).map(k => caches.delete(k)))).then(() => self.clients.claim())));
self.addEventListener('fetch', e => {
  if (e.request.method !== 'GET' || !urls.has(e.request.url)) return;
  e.respondWith(fetch(e.request).catch(async () => (await (await caches.open(C)).match(e.request)) || Response.error()));
});
