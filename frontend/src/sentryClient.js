// Solo lo que usamos de Sentry: importar por nombre deja fuera la grabación de
// sesiones, las trazas y demás, y el archivo que se descarga queda mucho más chico.
export { init, captureException } from '@sentry/react'
