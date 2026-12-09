// Monitoreo de errores del frontend con Sentry (plan gratis).
//
// - Sin VITE_SENTRY_DSN no hace nada: en local y en los tests no se envía nada.
// - Sentry se descarga aparte, cuando la app ya cargó, para no hacer más lento
//   el primer render. Los errores que pasen antes se guardan y se envían luego.
// - No envía datos personales: ni cookies, ni IP, ni el token de sesión.

const dsn = import.meta.env.VITE_SENTRY_DSN

let sentry = null
let pending = []

function onWindowError(event) {
  pending.push(event.error || new Error(event.message))
}

function onUnhandledRejection(event) {
  pending.push(event.reason instanceof Error ? event.reason : new Error(String(event.reason)))
}

// Quita tokens y claves que pudieran colarse en un mensaje o una URL.
const SECRET_PATTERN = /(authorization:\s*(?:bearer\s+)?|bearer\s+|token=|password=)[^\s&"']+/gi
export function scrub(text) {
  return typeof text === 'string' ? text.replace(SECRET_PATTERN, '$1[filtrado]') : text
}

export function beforeSend(event) {
  if (event.request) {
    delete event.request.cookies
    delete event.request.headers
    if (event.request.url) event.request.url = scrub(event.request.url)
  }
  if (event.message) event.message = scrub(event.message)
  for (const ex of event.exception?.values || []) ex.value = scrub(ex.value)
  if (event.user) event.user = { id: event.user.id }
  return event
}

export function beforeBreadcrumb(crumb) {
  if (crumb.data?.url) crumb.data = { ...crumb.data, url: scrub(crumb.data.url) }
  if (crumb.message) crumb.message = scrub(crumb.message)
  return crumb
}

export function initMonitoring() {
  if (!dsn || typeof window === 'undefined') return
  window.addEventListener('error', onWindowError)
  window.addEventListener('unhandledrejection', onUnhandledRejection)

  const load = () =>
    import('./sentryClient')
      .then((Sentry) => {
        Sentry.init({
          dsn,
          environment: import.meta.env.VITE_SENTRY_ENVIRONMENT || import.meta.env.MODE,
          release: import.meta.env.VITE_SENTRY_RELEASE || undefined,
          sendDefaultPii: false,
          // Solo errores: sin trazas de rendimiento ni grabación de sesiones.
          tracesSampleRate: 0,
          // Ruido típico del navegador que no es un error de la app.
          ignoreErrors: [
            'ResizeObserver loop limit exceeded',
            'ResizeObserver loop completed with undelivered notifications',
            /Failed to fetch dynamically imported module/,
            /Loading chunk \d+ failed/,
          ],
          beforeSend,
          beforeBreadcrumb,
        })
        window.removeEventListener('error', onWindowError)
        window.removeEventListener('unhandledrejection', onUnhandledRejection)
        sentry = Sentry
        pending.splice(0).forEach((error) => Sentry.captureException(error))
      })
      .catch(() => {
        // Si Sentry no carga (bloqueador de anuncios, sin conexión) la app sigue igual.
        window.removeEventListener('error', onWindowError)
        window.removeEventListener('unhandledrejection', onUnhandledRejection)
        pending = []
      })

  if ('requestIdleCallback' in window) window.requestIdleCallback(load, { timeout: 4000 })
  else setTimeout(load, 2000)
}

// Para errores que la app atrapa (ErrorBoundary) y que igual queremos ver.
export function reportError(error, context) {
  if (!dsn) return
  if (sentry) sentry.captureException(error, context ? { extra: context } : undefined)
  else pending.push(error)
}
