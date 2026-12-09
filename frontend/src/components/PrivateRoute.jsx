import { Navigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'

// Protege las rutas internas: sin sesión manda al login. La sesión real es la
// cookie HttpOnly; si venció, la primera llamada a la API responde 401 y
// api.js devuelve al login.
export default function PrivateRoute({ children }) {
  const { user } = useAuth()
  if (!user) return <Navigate to="/login" replace />
  return children
}
