import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'

/**
 * Oturum yoksa login'e atar. `requireAdmin` verilirse, adayın admin
 * sayfalarına elle URL yazarak girmesini de engeller.
 */
export default function ProtectedRoute({ children, requireAdmin = false }) {
  const { session, hazir } = useAuth()
  const location = useLocation()

  /**
   * Açılıştaki sessiz yenileme bitene kadar karar verme.
   *
   * Erişim token'ı artık yalnızca bellekte duruyor, yani sayfa
   * yenilendiğinde kayboluyor ve çerezden yeniden alınıyor. O istek
   * yoldayken `session` bir an için boş görünebilir; beklemeseydik
   * oturumu açık olan kullanıcı giriş ekranına atılır, hemen ardından
   * geri dönerdi -- ekran yanıp sönerdi.
   */
  if (!hazir) {
    return null
  }

  if (!session) {
    return <Navigate to="/giris" state={{ from: location }} replace />
  }

  if (requireAdmin && !session.isAdmin) {
    return <Navigate to="/sonuclarim" replace />
  }

  return children
}
