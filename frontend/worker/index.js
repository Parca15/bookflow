// Worker de Cloudflare: sirve la app (archivos de dist/) y hace de proxy de /api
// hacia el backend en Render.
//
// Así el navegador habla con un solo origen. La cookie de sesión (HttpOnly,
// SameSite=Strict) es "de primera parte" y funciona también en Safari/iPhone,
// que bloquea las cookies de terceros. Tampoco hace falta CORS.
//
// Variables (Settings > Variables and Secrets del Worker en Cloudflare):
//   API_ORIGIN            opcional; por defecto el backend de Render de abajo
//   PROXY_SHARED_SECRET   opcional (secreto); el mismo valor que en Render. Hace
//                         que el backend confíe en la IP del usuario que manda
//                         este Worker para el límite de intentos de login.

const DEFAULT_API_ORIGIN = 'https://bookflow-api-ohio.onrender.com'

// Cabeceras que no se reenvían al backend: las pone Cloudflare o el propio
// fetch, y algunas el cliente podría usarlas para hacerse pasar por el proxy.
const DROP_REQUEST_HEADERS = [
  'host',
  'x-bookflow-client-ip',
  'x-bookflow-proxy-secret',
  'x-forwarded-for',
  'x-real-ip',
]

export async function proxyApi(request, env) {
  const url = new URL(request.url)
  const origin = (env.API_ORIGIN || DEFAULT_API_ORIGIN).replace(/\/$/, '')
  const target = origin + url.pathname + url.search

  const headers = new Headers(request.headers)
  for (const name of DROP_REQUEST_HEADERS) headers.delete(name)
  // Para el backend esto no es una llamada entre orígenes: el navegador habla con
  // este mismo dominio. Si se dejara el Origin propio, Spring lo trataría como
  // CORS y lo rechazaría salvo que estuviera en CORS_ORIGINS. Un Origin ajeno sí
  // se reenvía, para que el backend lo rechace.
  if (headers.get('Origin') === url.origin) headers.delete('Origin')
  const clientIp = request.headers.get('CF-Connecting-IP')
  if (clientIp) headers.set('X-Bookflow-Client-IP', clientIp)
  if (env.PROXY_SHARED_SECRET) headers.set('X-Bookflow-Proxy-Secret', env.PROXY_SHARED_SECRET)

  const init = {
    method: request.method,
    headers,
    redirect: 'manual',
  }
  if (request.method !== 'GET' && request.method !== 'HEAD') {
    init.body = request.body
  }

  try {
    return await fetch(target, init)
  } catch {
    return new Response(
      JSON.stringify({ status: 502, error: 'Bad Gateway', message: 'No se pudo contactar al servidor.' }),
      { status: 502, headers: { 'Content-Type': 'application/json' } },
    )
  }
}

export default {
  async fetch(request, env) {
    const { pathname } = new URL(request.url)
    if (pathname === '/api' || pathname.startsWith('/api/') || pathname.startsWith('/actuator/')) {
      return proxyApi(request, env)
    }
    return env.ASSETS.fetch(request)
  },
}
