import { createContext, useContext, useState, useEffect } from 'react'
import { authService } from '../services/authService'
import api from '../services/api'

const AuthContext = createContext(null)

// Sesión guardada en este navegador (si la hay). Se lee una sola vez al arrancar.
function readStoredSession() {
  try {
    const token = localStorage.getItem('token')
    const user = JSON.parse(localStorage.getItem('user') || 'null')
    if (token && user) return { token, user }
  } catch { /* JSON dañado: se trata como sin sesión */ }
  return { token: null, user: null }
}

export function AuthProvider({ children }) {
  // La app se muestra de inmediato con la sesión guardada y la valida con el servidor
  // en segundo plano. Antes se esperaba la respuesta de /auth/me (1,5 s o más, y
  // hasta ~30 s si el servidor estaba dormido) con la pantalla en blanco.
  const [session] = useState(readStoredSession)
  const [user, setUser] = useState(session.user)
  const [token, setToken] = useState(session.token)

  if (session.token && !api.defaults.headers.common['Authorization']) {
    api.defaults.headers.common['Authorization'] = `Bearer ${session.token}`
  }

  useEffect(() => {
    if (!session.token) return
    let cancelled = false
    authService.me()
      .then(({ data: freshUser }) => {
        if (!cancelled && freshUser?.status !== 'ACTIVE') logout()
      })
      .catch((err) => {
        const status = err?.response?.status
        // Token vencido, inválido o usuario eliminado. Con un error de red o del
        // servidor se mantiene la sesión guardada.
        if (!cancelled && (status === 401 || status === 403 || status === 404)) logout()
      })
    return () => { cancelled = true }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const login = async (email, password) => {
    const { data } = await authService.login(email, password)
    setToken(data.token)
    setUser(data)
    localStorage.setItem('token', data.token)
    localStorage.setItem('user', JSON.stringify(data))
    api.defaults.headers.common['Authorization'] = `Bearer ${data.token}`
    return data
  }

  const register = async (userData) => {
    const { data } = await authService.register(userData)
    setToken(data.token)
    setUser(data)
    localStorage.setItem('token', data.token)
    localStorage.setItem('user', JSON.stringify(data))
    api.defaults.headers.common['Authorization'] = `Bearer ${data.token}`
    return data
  }

  const logout = () => {
    setToken(null)
    setUser(null)
    localStorage.removeItem('token')
    localStorage.removeItem('user')
    delete api.defaults.headers.common['Authorization']
  }

  const hasPermission = (module) => {
    if (!user?.permissions) return false
    return user.permissions.includes(module)
  }

  const isSuperAdmin = () => {
    return user?.role === 'SUPER_ADMIN'
  }

  const hasMinimumLevel = (level) => {
    return (user?.roleLevel || 0) >= level
  }

  return (
    <AuthContext.Provider value={{ user, token, login, register, logout, hasPermission, isSuperAdmin, hasMinimumLevel }}>
      {children}
    </AuthContext.Provider>
  )
}

export const useAuth = () => useContext(AuthContext)
