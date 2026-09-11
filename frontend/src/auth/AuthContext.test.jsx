import { describe, expect, it, vi, beforeEach, afterEach } from 'vitest'
import { useEffect } from 'react'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { api, getAccessToken, setAccessToken } from '../api/client'
import { AuthProvider } from './AuthContext'
import { useAuth } from './useAuth'

/**
 * Oturum yonetiminin istemci tarafi.
 *
 * IKI AYRI KONU var:
 *
 * 1) CIKIS. Backend tarafi LogoutIntegrationTest'te sinaniyor: "iptal
 *    edilen token gercekten reddediliyor mu". Buradaki soru onun oncesi:
 *    tarayici o iptali BASLATIYOR mu. Baslatmazsa backend'deki koruma hic
 *    devreye girmez.
 *
 * 2) TOKEN NEREDE DURUYOR. Erisim token'i artik localStorage'da degil,
 *    yalnizca bellekte. Bu testlerin en kritigi budur: bir gun biri
 *    "sayfa yenilenince oturum dusuyor" diye token'i tekrar
 *    localStorage'a yazarsa, XSS'e acik hale gelir ve kimse fark etmez.
 *    Asagidaki test o gun konusur.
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

const OTURUM = { tcNo: '11111111111', role: 'ROLE_ADMIN', isAdmin: true }

/**
 * Acik bir oturum kurar.
 *
 * Token BELLEGE yaziliyor, localStorage'a degil -- gercek akista da
 * boyle oluyor.
 */
function oturumKur() {
  setAccessToken(tokenUret())
  localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(OTURUM))
}

describe('AuthContext oturum yonetimi', () => {
  beforeEach(() => {
    localStorage.clear()
    setAccessToken(null)
    vi.restoreAllMocks()
  })

  afterEach(() => {
    localStorage.clear()
    setAccessToken(null)
  })

  // --- Token nerede duruyor -------------------------------------------

  /**
   * EN KRITIK TEST: erisim token'i localStorage'a YAZILMAMALI.
   *
   * localStorage'i JavaScript okuyabilir; sayfadaki herhangi bir XSS
   * acigi token'i dogrudan calardi. Bellekteki degisken ise sekme
   * kapaninca kayboluyor, kalici bir kopya birakmiyor.
   *
   * Bu testin asil isi gelecege karsi: birinin ileride "oturum sayfa
   * yenilenince dusuyor" diye token'i localStorage'a geri koymasini
   * yakalamak. O degisiklik ekranda DOGRU gorunur, sadece guvenligi
   * sessizce kaldirir.
   */
  it('erisim tokenini localStorage yerine bellege yazar', async () => {
    const token = tokenUret()
    vi.spyOn(api, 'post').mockResolvedValue({
      data: { token, tcNo: '11111111111', role: 'ROLE_ADMIN' },
    })

    function GirisEkrani() {
      const { login } = useAuth()
      return <button onClick={() => login('11111111111', 'sifre')}>Giriş</button>
    }

    render(
      <AuthProvider>
        <GirisEkrani />
      </AuthProvider>,
    )

    await userEvent.click(screen.getByRole('button', { name: 'Giriş' }))

    await waitFor(() => expect(getAccessToken()).toBe(token))

    // localStorage'in HICBIR alaninda token gecmemeli.
    const tumDepo = JSON.stringify(localStorage)
    expect(tumDepo).not.toContain(token)
  })

  // --- Sessiz yenileme -------------------------------------------------

  /**
   * ASIL AKIS: sayfa yenilendiginde oturum cerezle geri kazanilmali.
   *
   * Token artik bellekte oldugu icin sayfa yenilenmesinde kayboluyor.
   * Bu istek atilmasaydi, oturumu acik olan her kullanici her F5'te
   * giris ekranina duserdi -- yani token'i bellege tasima degisikligi
   * kullanilamaz bir uygulama uretirdi.
   */
  it('acilista kayitli oturum varsa sessiz yenileme yapar', async () => {
    localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(OTURUM))

    const post = vi.spyOn(api, 'post').mockResolvedValue({
      data: { token: tokenUret(), tcNo: '11111111111', role: 'ROLE_ADMIN' },
    })

    ekranaBas()

    await waitFor(() => expect(post).toHaveBeenCalledWith('/api/auth/refresh'))
    await waitFor(() => expect(screen.getByTestId('durum')).toHaveTextContent('acik'))
  })

  /**
   * KRITIK: es zamanli yenileme istekleri TEK istege inmeli.
   *
   * Yenileme token'i her kullanimda degisiyor (rotasyon) ve backend,
   * kullanilmis bir token'in tekrar gelmesini HIRSIZLIK sayip oturum
   * zincirinin tamamini kapatiyor. Iki istek ayni anda giderse ikincisi
   * eski token'i tasir -- kendi kendimizi hirsiz ilan edip kullaniciyi
   * disari atariz.
   *
   * Bu tarayicida GERCEKTEN yasandi: React StrictMode acilis effect'ini
   * iki kez calistirdigi icin sayfa yenilemede iki /refresh istegi gitti.
   * Uretimde StrictMode yok ama ayni durum baska yollardan olusuyor:
   * ayni anda iki istegin 401 almasi, ya da zamanlayici ile 401'in
   * cakismasi.
   */
  it('es zamanli yenilemeleri tek istege indirger', async () => {
    localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(OTURUM))

    // Istek BILEREK askida birakiliyor: ilk yenileme surerken ikincisini
    // tetikleyecegiz. Birlestirme calismiyorsa iki ayri istek cikar.
    let cozumle
    const bekleyen = new Promise((resolve) => {
      cozumle = resolve
    })
    const post = vi.spyOn(api, 'post').mockReturnValue(bekleyen)

    /**
     * Yenilemeyi disaridan tetiklenebilir kilan test ekrani.
     *
     * Fonksiyon render sirasinda degil, effect icinde disari veriliyor:
     * render sirasinda dis degiskene yazmak yan etkidir.
     */
    const kutu = {}
    function CiftTetikleyici() {
      const { session, yenile } = useAuth()
      useEffect(() => {
        kutu.yenile = yenile
      }, [yenile])
      return <span data-testid="durum">{session ? 'acik' : 'kapali'}</span>
    }

    render(
      <AuthProvider>
        <CiftTetikleyici />
      </AuthProvider>,
    )

    // Acilis yenilemesi basladi ve ASKIDA.
    await waitFor(() => expect(post).toHaveBeenCalledTimes(1))

    // Ilk yenileme SURERKEN ikincisini tetikliyoruz. Birlestirme
    // olmasaydi bu ikinci bir /refresh acardi -- ve o istek ARTIK
    // KULLANILMIS token'i tasidigi icin backend zinciri kapatir,
    // kullanici sebepsiz disari atilirdi.
    const ikinci = kutu.yenile()

    cozumle({ data: { token: tokenUret(), tcNo: '11111111111', role: 'ROLE_ADMIN' } })
    await ikinci

    await waitFor(() => expect(screen.getByTestId('durum')).toHaveTextContent('acik'))

    // ASIL KONTROL: /refresh yalnizca BIR kez cagrilmis olmali.
    const yenilemeCagrilari = post.mock.calls.filter(
      ([url]) => url === '/api/auth/refresh',
    )
    expect(yenilemeCagrilari).toHaveLength(1)
  })

  /**
   * Kayitli oturum YOKSA yenileme denenmemeli.
   *
   * Denenirse hic giris yapmamis her ziyaretcide gereksiz bir 401
   * uretiriz; log'lari kirletir ve gercek sorunlari gizler.
   */
  it('kayitli oturum yoksa yenileme denemez', async () => {
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: null })

    ekranaBas()

    await waitFor(() => expect(screen.getByTestId('durum')).toHaveTextContent('kapali'))
    expect(post).not.toHaveBeenCalled()
  })

  /**
   * Yenileme basarisiz olursa oturum dusmeli.
   *
   * Cerez suresi dolmus ya da hirsizlik tespitinde zincir kapatilmis
   * olabilir. Bu durumda ekranda oturumu acik gostermek kullaniciyi
   * calismayan bir arayuzle bas basa birakirdi.
   */
  it('yenileme basarisiz olursa oturumu duşurur', async () => {
    localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(OTURUM))
    vi.spyOn(api, 'post').mockRejectedValue(new Error('401'))

    ekranaBas()

    await waitFor(() => expect(screen.getByTestId('durum')).toHaveTextContent('kapali'))
    expect(localStorage.getItem(SESSION_STORAGE_KEY)).toBeNull()
  })

  // --- Cikis -----------------------------------------------------------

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
   * birakmak onu daha kotu bir yerde birakirdi.
   */
  it('istek basarisiz olsa da yerel oturumu siler', async () => {
    oturumKur()
    vi.spyOn(api, 'post').mockRejectedValue(new Error('ag hatasi'))

    ekranaBas()
    await waitFor(() => expect(screen.getByTestId('durum')).toHaveTextContent('acik'))

    await userEvent.click(screen.getByRole('button', { name: 'Çıkış' }))

    await waitFor(() => expect(screen.getByTestId('durum')).toHaveTextContent('kapali'))
    expect(localStorage.getItem(SESSION_STORAGE_KEY)).toBeNull()
  })

  /** Cikista bellekteki token da temizlenmeli. */
  it('cikista bellekteki tokeni de siler', async () => {
    oturumKur()
    vi.spyOn(api, 'post').mockResolvedValue({ data: null })

    ekranaBas()
    await waitFor(() => expect(screen.getByTestId('durum')).toHaveTextContent('acik'))

    await userEvent.click(screen.getByRole('button', { name: 'Çıkış' }))

    await waitFor(() => expect(getAccessToken()).toBeNull())
  })
})
