import { Button } from '@mantine/core'
import { NavLink, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import logo from '../assets/logo'

/** Aktif sayfa alt cizgiyle vurgulanir; NavLink bunu isActive ile kendisi bildirir. */
function HeaderLink({ to, children }) {
  return (
    <NavLink
      to={to}
      end
      className={({ isActive }) =>
        [
          'rounded-md px-3 py-1.5 text-sm transition-colors',
          isActive
            ? 'bg-slate-100 font-medium text-slate-900'
            : 'text-slate-500 hover:bg-slate-50 hover:text-slate-800',
        ].join(' ')
      }
    >
      {children}
    </NavLink>
  )
}

export default function AppHeader({ title }) {
  const { session, logout } = useAuth()
  const navigate = useNavigate()

  const handleLogout = () => {
    logout()
    navigate('/giris', { replace: true })
  }

  return (
    <header className="border-b border-slate-200 bg-white">
      <div className="mx-auto flex max-w-5xl items-center gap-3 px-4 py-3">
        <img src={logo} alt="" className="h-9 w-9" />
        <span className="font-semibold text-slate-800">{title}</span>

        {/* Yonetici gezinme baglantilari; aday tarafinda tek sayfa oldugu icin gosterilmez. */}
        {session?.isAdmin && (
          <nav className="ml-6 hidden items-center gap-1 sm:flex">
            <HeaderLink to="/admin">Sınav ve Sonuçlar</HeaderLink>
            <HeaderLink to="/admin/denetim">Denetim Kayıtları</HeaderLink>
          </nav>
        )}

        <div className="ml-auto flex items-center gap-4">
          <span className="hidden text-sm text-slate-500 sm:inline">
            {session?.tcNo} · {session?.isAdmin ? 'Yönetici' : 'Aday'}
          </span>
          <Button variant="subtle" color="gray" size="sm" onClick={handleLogout}>
            Çıkış
          </Button>
        </div>
      </div>
    </header>
  )
}
