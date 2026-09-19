import { Button } from '@mantine/core'
import { useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import logo from '../assets/logo'

export default function AppHeader({ title }) {
  const { session, logout } = useAuth()
  const navigate = useNavigate()

  /**
   * Yönlendirmeden ÖNCE logout()'u bekliyoruz.
   *
   * Beklemeseydik ekran hemen değişir, token'ı iptal eden istek yolda
   * kalırdı; bileşen kaldırıldığında istek iptal olabilir ve token
   * sunucuda geçerli kalırdı. Düğme çalışıyor görünür, asıl işi
   * yapmazdı -- yani kapatmaya çalıştığımız açığın sessiz hâli.
   *
   * logout() kendi hatalarını yutuyor ve her hâlükârda yerel oturumu
   * siliyor, dolayısıyla buranın ayrıca hata yakalamasına gerek yok.
   */
  const handleLogout = async () => {
    await logout()
    navigate('/giris', { replace: true })
  }

  return (
    <header className="border-b border-slate-200 bg-white">
      <div className="mx-auto flex max-w-5xl items-center gap-3 px-4 py-3">
        <img src={logo} alt="" className="h-9 w-9 shrink-0" />
        {/*
          truncate: dar ekranda uzun bir baslik logoyu ve Cikis dugmesini
          ezmesin. Baslik kisalir, ikisi de yerinde kalir -- Cikis'in
          ekrandan tasmasi en kotu ihtimal, cunku kullanicinin oturumu
          kapatmak icin baska bir yolu yok.
        */}
        <span className="truncate font-semibold text-slate-800">{title}</span>

        <div className="ml-auto flex shrink-0 items-center gap-4">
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
