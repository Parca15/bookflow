import React from 'react'
import ReactDOM from 'react-dom/client'
import App from './App.jsx'
import { prefetchPage } from './pageLoaders'
import { initMonitoring } from './monitoring'
import './index.css'

// Abrir la conexión con la API (DNS + TLS) mientras se descarga el resto de la app,
// para que la primera consulta responda antes
const apiUrl = import.meta.env.VITE_API_URL
if (apiUrl) {
  try {
    const link = document.createElement('link')
    link.rel = 'preconnect'
    link.href = new URL(apiUrl).origin
    link.crossOrigin = 'anonymous'
    document.head.appendChild(link)
  } catch { /* URL inválida: no pasa nada */ }
}

// Empezar ya a descargar el código de la pantalla que se abrió, en paralelo con el
// resto, en vez de esperar a que React llegue a esa ruta
const firstSegment = '/' + (window.location.pathname.split('/')[1] || '')
prefetchPage(localStorage.getItem('token') ? firstSegment : '/login')

// Avisos de errores de producción (solo si hay VITE_SENTRY_DSN)
initMonitoring()

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>,
)
