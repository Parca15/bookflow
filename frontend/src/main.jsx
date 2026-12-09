import React from 'react'
import ReactDOM from 'react-dom/client'
import App from './App.jsx'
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

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>,
)