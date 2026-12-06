// KV-Tube Service Worker for PWA & Background Playback
const CACHE_NAME = 'kvtube-v5';
const STATIC_ASSETS = [
  '/',
  '/manifest.json',
  '/icon.svg',
  '/icon-maskable.svg',
];

const OFFLINE_HTML = `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#0B0B0D">
<title>KV-Tube — Offline</title>
<style>
  :root { color-scheme: dark light; }
  body {
    margin: 0; min-height: 100dvh; display: grid; place-items: center; padding: 24px;
    background: #0B0B0D; color: #F5F5F7;
    font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "SF Pro Text", system-ui, sans-serif;
  }
  @media (prefers-color-scheme: light) {
    body { background: #F2F2F7; color: #1D1D1F; }
    .card { background: #FFFFFF !important; border-color: rgba(0,0,0,0.09) !important; }
    p { color: #515154 !important; }
  }
  .card {
    max-width: 380px; width: 100%; padding: 28px; border-radius: 22px; text-align: center;
    background: #161619; border: 1px solid rgba(255,255,255,0.10);
    box-shadow: 0 18px 40px rgba(0,0,0,0.35);
  }
  .badge {
    width: 48px; height: 48px; margin: 0 auto 14px; border-radius: 14px;
    background: #D70015; color: #fff; display: grid; place-items: center; font-weight: 700; font-size: 20px;
  }
  h1 { margin: 0 0 8px; font-size: 20px; font-weight: 700; letter-spacing: -0.02em; }
  p { margin: 0 0 20px; font-size: 14px; line-height: 1.5; color: #A1A1A6; }
  .actions { display: flex; gap: 10px; justify-content: center; flex-wrap: wrap; }
  a, button {
    border: none; border-radius: 9999px; padding: 10px 18px; font-size: 14px; font-weight: 600;
    cursor: pointer; text-decoration: none;
  }
  .primary { background: #D70015; color: #fff; }
  .secondary { background: rgba(128,128,128,0.18); color: inherit; }
</style>
</head>
<body>
  <div class="card">
    <div class="badge">▶</div>
    <h1>You're offline</h1>
    <p>Check your connection or open your locally saved downloads.</p>
    <div class="actions">
      <button class="primary" onclick="location.reload()">Retry</button>
      <a class="secondary" href="/downloads">Downloads</a>
    </div>
  </div>
</body>
</html>`;

self.addEventListener('install', (e) => {
  e.waitUntil(
    caches.open(CACHE_NAME).then((cache) => cache.addAll(STATIC_ASSETS)).catch(() => {})
  );
  self.skipWaiting();
});

self.addEventListener('activate', (e) => {
  e.waitUntil(
    caches.keys().then((cacheNames) =>
      Promise.all(cacheNames.filter((name) => name !== CACHE_NAME).map((name) => caches.delete(name)))
    )
  );
  self.clients.claim();
});

self.addEventListener('fetch', (e) => {
  if (e.request.method !== 'GET') return;

  if (
    e.request.url.includes('/api/') ||
    e.request.url.includes('googlevideo.com') ||
    e.request.url.includes('youtube.com')
  ) {
    return;
  }

  e.respondWith(
    fetch(e.request)
      .then((response) => {
        if (response.ok && response.type === 'basic') {
          const responseClone = response.clone();
          caches.open(CACHE_NAME).then((cache) => {
            cache.put(e.request, responseClone);
          });
        }
        return response;
      })
      .catch(() =>
        caches.match(e.request).then((cachedResponse) => {
          if (cachedResponse) return cachedResponse;
          if (e.request.mode === 'navigate') {
            return new Response(OFFLINE_HTML, {
              status: 503,
              headers: { 'Content-Type': 'text/html; charset=utf-8' },
            });
          }
          return new Response('Offline', { status: 503 });
        })
      )
  );
});

self.addEventListener('message', (e) => {
  if (e.data && e.data.type === 'BACKGROUND_AUDIO') {
    self.clients.matchAll().then((clients) => {
      clients.forEach((client) => {
        client.postMessage({
          type: 'BACKGROUND_AUDIO_STATE',
          isPlaying: e.data.isPlaying,
        });
      });
    });
  }
  if (e.data && e.data.type === 'MEDIA_SESSION_ACTION') {
    self.clients.matchAll().then((clients) => {
      clients.forEach((client) => {
        client.postMessage({
          type: 'MEDIA_SESSION_ACTION',
          action: e.data.action,
          data: e.data.data,
        });
      });
    });
  }
});
