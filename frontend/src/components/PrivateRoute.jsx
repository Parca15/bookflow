import { Navigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import LoadingSpinner from './LoadingSpinner'

// Protege las rutas internas: sin token manda al login; con token pero sin usuario
// cargado aún muestra el spinner.
export default function PrivateRoute({ children }) {
  const { token, user } = useAuth()
  if (!token) return <Navigate to="/login" replace />
  if (!user) return <LoadingSpinner />
  return children
}
