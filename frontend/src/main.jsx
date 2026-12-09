import React from 'react'
import ReactDOM from 'react-dom/client'
import App from './App.jsx'
import { prefetchPage } from './pageLoaders'
import { initMonitoring } from './monitoring'
import './index.css'

// Empezar ya a descargar el código de la pantalla que se abrió, en paralelo con el
// resto, en vez de esperar a que React llegue a esa ruta
const firstSegment = '/' + (window.location.pathname.split('/')[1] || '')
let hasSession = false
try { hasSession = !!localStorage.getItem('user') } catch { /* sin almacenamiento */ }
prefetchPage(hasSession ? firstSegment : '/login')

// Avisos de errores de producción (solo si hay VITE_SENTRY_DSN)
initMonitoring()

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>,
)
