import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './auth/AuthContext'
import { useAuth } from './auth/useAuth'
import ProtectedRoute from './components/ProtectedRoute'
import LoginPage from './pages/LoginPage'
import CandidateResultsPage from './pages/CandidateResultsPage'
import AdminDashboardPage from './pages/AdminDashboardPage'
import AuditLogPage from './pages/AuditLogPage'

/** Kök adres: oturum durumuna ve role göre doğru sayfaya yönlendirir. */
function HomeRedirect() {
  const { session } = useAuth()
  if (!session) return <Navigate to="/giris" replace />
  return <Navigate to={session.isAdmin ? '/admin' : '/sonuclarim'} replace />
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/giris" element={<LoginPage />} />
          <Route
            path="/sonuclarim"
            element={
              <ProtectedRoute>
                <CandidateResultsPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/admin"
            element={
              <ProtectedRoute requireAdmin>
                <AdminDashboardPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/admin/denetim"
            element={
              <ProtectedRoute requireAdmin>
                <AuditLogPage />
              </ProtectedRoute>
            }
          />
          <Route path="/" element={<HomeRedirect />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  )
}
