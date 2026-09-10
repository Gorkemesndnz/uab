import { describe, expect, it, vi, beforeEach, afterEach } from 'vitest'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { api, TOKEN_STORAGE_KEY } from '../api/client'
import { AuthProvider } from './AuthContext'
import { useAuth } from './useAuth'

/**
 * Cikis akisinin istemci tarafi.
 *
 * Backend tarafi LogoutIntegrationTest'te sinaniyor: "iptal edilen token
 * gercekten reddediliyor mu". Buradaki soru onun oncesi: tarayici o iptali
 * BASLATIYOR mu. Baslatmazsa backend'deki koruma hic devreye girmez --
 * token tarayicidan silinir, sunucuda gecerli kalir; tam da kapatmaya
 * calistigimiz acigin sessiz hali.
 */

const SESSION_STORAGE_KEY = 'uab.session'

/** Cikis dugmesini ve oturum durumunu gosteren kucuk bir test ekrani. */
function TestEkrani() {
  const { session, logout } = useAuth()
  return (
    <div>
      <span data-testid="durum">{session ? 'acik' : 'kapali'}</span>
      <button onClick={() => logout()}>Çıkış</button>
    </div>
  )
}

function ekranaBas() {
  return render(
    <AuthProvider>
      <TestEkrani />
    </AuthProvider>,
  )
}

/** Gecerli gorunen (suresi dolmamis) bir token uretir. */
function tokenUret() {
  const claims = { sub: '11111111111', exp: Math.floor(Date.now() / 1000) + 3600 }
  const payload = btoa(JSON.stringify(claims))
  return `basliksiz.${payload}.imza`
}

function oturumKur() {
  localStorage.setItem(TOKEN_STORAGE_KEY, tokenUret())
  localStorage.setItem(
    SESSION_STORAGE_KEY,
    JSON.stringify({ tcNo: '11111111111', role: 'ROLE_ADMIN', isAdmin: true }),
  )
}

describe('AuthContext cikis akisi', () => {
  beforeEach(() => {
    localStorage.clear()
    vi.restoreAllMocks()
  })

  afterEach(() => {
    localStorage.clear()
  })

  /**
   * ASIL TEST: cikis backend'e haber vermeli.
   *
   * Bu istek atilmazsa token sunucuda gecerli kalir ve "cikis yaptim"
   * diyen kullanici aslinda korunmamis olur.
   */
  it('cikista backend iptal ucuna istek atar', async () => {
    oturumKur()
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: null })

    ekranaBas()
    await userEvent.click(screen.getByRole('button', { name: 'Çıkış' }))

    await waitFor(() => expect(post).toHaveBeenCalledWith('/api/auth/logout'))
  })

  /**
   * Istek basarisiz olsa bile yerel oturum silinmeli.
   *
   * Kullanici cikmak istedi; ag hatasi yuzunden ekranda oturumu acik
   * birakmak onu daha kotu bir yerde birakirdi. Token sunucuda gecerli
   * kalir -- ama bu zaten degisiklikten onceki davranis, kotulesen bir sey yok.
   */
  it('istek basarisiz olsa da yerel oturumu siler', async () => {
    oturumKur()
    vi.spyOn(api, 'post').mockRejectedValue(new Error('ag hatasi'))

    ekranaBas()
    expect(screen.getByTestId('durum')).toHaveTextContent('acik')

    await userEvent.click(screen.getByRole('button', { name: 'Çıkış' }))

    await waitFor(() => expect(screen.getByTestId('durum')).toHaveTextContent('kapali'))
    expect(localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull()
    expect(localStorage.getItem(SESSION_STORAGE_KEY)).toBeNull()
  })

  it('basarili cikista yerel oturumu siler', async () => {
    oturumKur()
    vi.spyOn(api, 'post').mockResolvedValue({ data: null })

    ekranaBas()
    await userEvent.click(screen.getByRole('button', { name: 'Çıkış' }))

    await waitFor(() => expect(screen.getByTestId('durum')).toHaveTextContent('kapali'))
    expect(localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull()
  })
})
