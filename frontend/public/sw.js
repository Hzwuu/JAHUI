/* JAHUI 应用外壳 Service Worker（仅生产构建注册）。
 * 策略：页面导航与 /api 始终走网络；/api 不缓存。
 * 应用外壳与牌图/图标/构建资源在成功获取后写入缓存，弱网或离线时可打开外壳并浏览已缓存牌图。
 */
const CACHE = 'jahui-shell-type-v3'
const SHELL = [
  '/',
  '/manifest.webmanifest',
  '/favicon.svg',
  '/icons/apple-touch-icon.png',
  '/icons/icon-192.png',
  '/icons/icon-512.png',
]

async function precache() {
  const cache = await caches.open(CACHE)
  await cache.addAll(SHELL)
  // 预缓存首页引用的构建资源（/assets/*.js、*.css），保证首次安装后离线也能打开外壳。
  try {
    const html = await (await fetch('/')).text()
    const assets = [...html.matchAll(/(?:src|href)="(\/assets\/[^"]+)"/g)].map(match => match[1])
    if (assets.length) await cache.addAll(assets)
  } catch {
    // 预缓存构建资源失败不阻塞安装，后续在线访问时会按需缓存。
  }
}

self.addEventListener('install', event => {
  event.waitUntil(precache().then(() => self.skipWaiting()))
})

self.addEventListener('activate', event => {
  event.waitUntil(
    caches.keys()
      .then(keys => Promise.all(
        keys.filter(key => key.startsWith('jahui-') && key !== CACHE).map(key => caches.delete(key)),
      ))
      .then(() => self.clients.claim()),
  )
})

self.addEventListener('fetch', event => {
  const request = event.request
  if (request.method !== 'GET') return
  const url = new URL(request.url)
  if (url.origin !== self.location.origin) return
  if (url.pathname.startsWith('/api')) return

  if (request.mode === 'navigate') {
    event.respondWith(
      fetch(request)
        .then(response => {
          if (response.ok) {
            const copy = response.clone()
            caches.open(CACHE).then(cache => cache.put('/', copy))
          }
          return response
        })
        .catch(() => caches.match('/').then(hit => hit || Response.error())),
    )
    return
  }

  if (url.pathname.startsWith('/fonts/type-v1/') || url.pathname.startsWith('/cards/') || url.pathname.startsWith('/assets/') || url.pathname.startsWith('/icons/')
    || url.pathname === '/favicon.svg' || url.pathname === '/manifest.webmanifest') {
    // 用路径（而非原始 Request）读写缓存：服务端若带 Vary: Origin，带 crossorigin 的脚本请求会匹配失败。
    event.respondWith(
      caches.match(url.pathname).then(hit => hit || fetch(request).then(response => {
        if (response.ok) {
          const copy = response.clone()
          caches.open(CACHE).then(cache => cache.put(url.pathname, copy))
        }
        return response
      })),
    )
  }
})
