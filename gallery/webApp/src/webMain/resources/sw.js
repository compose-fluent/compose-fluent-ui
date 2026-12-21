const scope = self.registration.scope;
const cacheName = 'fluent-gallery:' + scope;

self.addEventListener('activate', event => {
    event.waitUntil(self.clients.claim());
});

// Webpack names Wasm files by content. Cache the actual requests instead of
// hard-coding bundle names, and keep each deployment subdirectory isolated.
self.addEventListener('fetch', event => {
    const request = event.request;
    if (request.method !== 'GET' || !request.url.startsWith(scope)) return;
    const path = request.url.slice(scope.length);
    if (path.includes('?') || request.headers.has('range')) return;
    if (path !== '' && !/^(index\.html|styles\.css|manifest\.webmanifest|icon-512\.png|[^/]+\.(js|wasm)|composeResources\/.+)$/.test(path)) return;

    const response = fetch(request);
    event.respondWith(response.catch(async error => {
        const cached = await caches.match(request, { cacheName });
        if (cached) return cached;
        throw error;
    }));
    event.waitUntil(response.then(async result => {
        if (!result.ok || result.redirected) return;
        const copy = result.clone();
        const cache = await caches.open(cacheName);
        await cache.put(request, copy);
    }).catch(() => {
        // A network or storage failure must not prevent the app from starting.
    }));
});
