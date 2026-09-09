import { Button } from '@mantine/core'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import logo from '../assets/logo'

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
