import { createContext, useContext, useState, useEffect } from 'react'
import { authService } from '../services/authService'
import { USER_KEY } from '../services/api'

const AuthContext = createContext(null)

// Usuario guardado en este navegador (si lo hay). Se lee una sola vez al arrancar.
// El token no se guarda aquí: viaja en una cookie HttpOnly que JavaScript no puede leer.
function readStoredUser() {
  try {
    // Sesiones de la versión anterior, que guardaba el token en localStorage.
    localStorage.removeItem('token')
    return JSON.parse(localStorage.getItem(USER_KEY) || 'null')
  } catch { /* JSON dañado o sin almacenamiento: se trata como sin sesión */ }
  return null
}

// Lo que se guarda del usuario: sus datos, nunca el token.
function storeUser(data) {
  const { token: _token, tokenType: _tokenType, ...user } = data || {}
  try { localStorage.setItem(USER_KEY, JSON.stringify(user)) } catch { /* modo privado */ }
  return user
}

export function AuthProvider({ children }) {
  // La app se muestra de inmediato con el usuario guardado y la sesión se valida
  // con el servidor en segundo plano. Antes se esperaba la respuesta de /auth/me
  // (1,5 s o más, y hasta ~30 s si el servidor estaba dormido) con la pantalla en blanco.
  const [storedUser] = useState(readStoredUser)
  const [user, setUser] = useState(storedUser)

  useEffect(() => {
    if (!storedUser) return
    let cancelled = false
    authService.me()
      .then(({ data: freshUser }) => {
        if (!cancelled && freshUser?.status !== 'ACTIVE') logout()
      })
      .catch((err) => {
        const status = err?.response?.status
        // Cookie vencida, inválida o usuario eliminado. Con un error de red o del
        // servidor se mantiene la sesión guardada.
        if (!cancelled && (status === 401 || status === 403 || status === 404)) logout()
      })
    return () => { cancelled = true }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const login = async (email, password) => {
    const { data } = await authService.login(email, password)
    const saved = storeUser(data)
    setUser(saved)
    return saved
  }

  const logout = () => {
    setUser(null)
    try { localStorage.removeItem(USER_KEY) } catch { /* sin almacenamiento */ }
    // Borra la cookie HttpOnly en el servidor. Si falla (sin red), la cookie
    // vence sola y la app ya no la usa.
    authService.logout().catch(() => {})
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
    <AuthContext.Provider value={{ user, isAuthenticated: !!user, login, logout, hasPermission, isSuperAdmin, hasMinimumLevel }}>
      {children}
    </AuthContext.Provider>
  )
}

export const useAuth = () => useContext(AuthContext)
