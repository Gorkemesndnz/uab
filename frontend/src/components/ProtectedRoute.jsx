import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'

/**
 * Oturum yoksa login'e atar. `requireAdmin` verilirse, adayın admin
 * sayfalarına elle URL yazarak girmesini de engeller.
 */
export default function ProtectedRoute({ children, requireAdmin = false }) {
  const { session } = useAuth()
  const location = useLocation()

  if (!session) {
    return <Navigate to="/giris" state={{ from: location }} replace />
  }

  if (requireAdmin && !session.isAdmin) {
    return <Navigate to="/sonuclarim" replace />
  }

  return children
}
