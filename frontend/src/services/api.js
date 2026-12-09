import axios from 'axios'

// La API se llama siempre en el mismo origen que la app: en producción el Worker
// de Cloudflare reenvía /api a Render (frontend/worker/index.js) y en desarrollo
// lo hace el proxy de Vite. Así la sesión viaja en una cookie HttpOnly que el
// JavaScript de la página no puede leer.
const api = axios.create({
  baseURL: '',
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
    // El backend exige esta cabecera en las peticiones que cambian datos cuando la
    // sesión viene en la cookie: otro sitio no puede ponerla (protección CSRF).
    'X-Requested-With': 'XMLHttpRequest',
  }
})

// Datos del usuario guardados para pintar la app al instante. No son secretos:
// el token está en la cookie HttpOnly.
export const USER_KEY = 'user'

// Si la sesión venció o es inválida, cerrar la sesión y volver al login.
// Se ignoran el login (credenciales incorrectas) y la validación inicial de sesión,
// que AuthContext ya maneja.
const SKIP_AUTO_LOGOUT = ['/api/v1/auth/login', '/api/v1/auth/me']

export function handleUnauthorized(error) {
  const status = error?.response?.status
  const url = error?.config?.url || ''
  if (status === 401 && !SKIP_AUTO_LOGOUT.some((path) => url.includes(path))) {
    localStorage.removeItem(USER_KEY)
    if (window.location.pathname !== '/login') {
      window.location.assign('/login')
    }
  }
  return Promise.reject(error)
}

api.interceptors.response.use((response) => response, handleUnauthorized)

export default api
