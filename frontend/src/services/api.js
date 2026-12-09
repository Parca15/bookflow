import axios from 'axios'

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || 'http://localhost:8080',
  headers: {
    'Content-Type': 'application/json'
  }
})

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// Si el token venció o es inválido, cerrar la sesión y volver al login.
// Se ignoran el login (credenciales incorrectas) y la validación inicial de sesión,
// que AuthContext ya maneja.
const SKIP_AUTO_LOGOUT = ['/api/v1/auth/login', '/api/v1/auth/me']

export function handleUnauthorized(error) {
  const status = error?.response?.status
  const url = error?.config?.url || ''
  if (status === 401 && !SKIP_AUTO_LOGOUT.some((path) => url.includes(path))) {
    localStorage.removeItem('token')
    localStorage.removeItem('user')
    if (window.location.pathname !== '/login') {
      window.location.assign('/login')
    }
  }
  return Promise.reject(error)
}

api.interceptors.response.use((response) => response, handleUnauthorized)

export default api
