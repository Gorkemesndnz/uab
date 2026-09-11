import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { api, setAccessToken, getAccessToken } from '../api/client'
import { AuthContext } from './authContextObject'

const SESSION_STORAGE_KEY = 'uab.session'

/**
 * Token süresi dolmadan ne kadar önce yenilensin (ms).
 *
 * Tam süre dolduğunda yenilemek yarış durumu yaratırdı: yenileme isteği
 * yoldayken kullanıcının attığı bir istek süresi dolmuş token'la gider
 * ve 401 alırdı. Bir dakikalık pay bunu önlüyor.
 */
const YENILEME_PAYI_MS = 60_000

/** JWT'nin ortadaki payload parçasını çözer; bozuksa null döner. */
function decodeToken(token) {
  try {
    const payload = token.split('.')[1]
    const normalized = payload.replace(/-/g, '+').replace(/_/g, '/')
    return JSON.parse(atob(normalized))
  } catch {
    return null
  }
}

/** Token'ın kaç ms sonra yenilenmesi gerektiği; bilinemiyorsa null. */
function yenilemeyeKalanSure(token) {
  const claims = decodeToken(token)
  if (!claims?.exp) return null
  const kalan = claims.exp * 1000 - Date.now() - YENILEME_PAYI_MS
  return Math.max(0, kalan)
}

/**
 * Kullanıcı bilgisi (TC, rol) localStorage'da kalmaya devam ediyor.
 *
 * Token'ın aksine bu bir kimlik bilgisi DEĞİL -- kullanıcının kendi
 * TC'si ve rolü, ele geçiren birine oturum açma imkanı vermez. Burada
 * durmasının sebebi: sayfa yenilendiğinde sessiz yenileme tamamlanana
 * kadar ekranı doğru çizebilmek.
 */
function readStoredSession() {
  const raw = localStorage.getItem(SESSION_STORAGE_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw)
  } catch {
    return null
  }
}

export function AuthProvider({ children }) {
  const [session, setSession] = useState(readStoredSession)

  /**
   * İlk sessiz yenileme tamamlandı mı.
   *
   * Sayfa yenilendiğinde token bellekte olmaz; çerezden yeni bir tane
   * almamız gerekir. Bu bitene kadar ekranı çizmeyi bekletiyoruz --
   * aksi halde oturumu açık olan kullanıcı bir anlığına giriş ekranını
   * görür, sonra panele atlardı.
   */
  const [hazir, setHazir] = useState(false)

  /** Zamanlayıcı kimliği; oturum değişince temizlenir. */
  const zamanlayici = useRef(null)

  /** Yerel oturum izlerini siler. Backend'e haber vermez. */
  const clearLocalSession = useCallback(() => {
    localStorage.removeItem(SESSION_STORAGE_KEY)
    setAccessToken(null)
    setSession(null)
    if (zamanlayici.current) {
      clearTimeout(zamanlayici.current)
      zamanlayici.current = null
    }
  }, [])

  /** Giriş/yenileme yanıtını tek yerde işler. */
  const oturumuKur = useCallback((data) => {
    const nextSession = {
      tcNo: data.tcNo,
      role: data.role,
      isAdmin: data.role === 'ROLE_ADMIN',
    }
    setAccessToken(data.token)
    localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(nextSession))
    setSession(nextSession)
    return nextSession
  }, [])

  /**
   * Süren yenileme isteği. Eşzamanlı çağrıları tek isteğe indirger.
   *
   * NEDEN ŞART: yenileme token'ı her kullanımda değişiyor (rotasyon) ve
   * backend, kullanılmış bir token'ın tekrar gelmesini HIRSIZLIK sayıp
   * oturum zincirinin tamamını kapatıyor. İki istek aynı anda giderse
   * ikincisi eski token'ı taşır -- kendi kendimizi hırsız ilan edip
   * kullanıcıyı dışarı atarız.
   *
   * Bu üç durumda gerçekten oluyor:
   *   - React StrictMode geliştirmede effect'i iki kez çalıştırır,
   *   - aynı anda iki istek 401 alırsa ikisi de yenilemeye kalkar,
   *   - zamanlayıcı ile 401 aynı ana denk gelirse.
   */
  const surenYenileme = useRef(null)

  /**
   * Sessiz yenileme: çerezdeki yenileme token'ıyla yeni erişim token'ı alır.
   *
   * Çerez HttpOnly olduğu için buradaki kod onu GÖREMEZ; tarayıcı
   * isteğe kendisi ekliyor (withCredentials sayesinde). Yani bu fonksiyon
   * token'ı bilmeden yenilemiş oluyor -- korumanın tam olarak istediği şey.
   *
   * Zaten süren bir yenileme varsa yenisi başlatılmaz, mevcut olanın
   * sonucu paylaşılır (bkz. surenYenileme).
   */
  const sessizYenile = useCallback(async () => {
    if (surenYenileme.current) {
      return surenYenileme.current
    }

    surenYenileme.current = (async () => {
      try {
        const { data } = await api.post('/api/auth/refresh')
        return oturumuKur(data)
      } catch {
        // Çerez yok, süresi dolmuş ya da iptal edilmiş. Oturum kapanır.
        clearLocalSession()
        return null
      } finally {
        surenYenileme.current = null
      }
    })()

    return surenYenileme.current
  }, [oturumuKur, clearLocalSession])

  /**
   * Token süresi dolmadan önce yenilemeyi planlar.
   *
   * Kullanıcı 15 dakikada bir dışarı atılmasın diye arka planda çalışır;
   * ekranda hiçbir şey olmaz.
   */
  useEffect(() => {
    if (zamanlayici.current) {
      clearTimeout(zamanlayici.current)
      zamanlayici.current = null
    }
    if (!session) return

    const token = getAccessToken()
    if (!token) return

    const kalan = yenilemeyeKalanSure(token)
    if (kalan === null) return

    zamanlayici.current = setTimeout(() => {
      sessizYenile()
    }, kalan)

    return () => {
      if (zamanlayici.current) {
        clearTimeout(zamanlayici.current)
        zamanlayici.current = null
      }
    }
  }, [session, sessizYenile])

  /**
   * Açılışta bir kez: sayfa yenilenmişse oturumu geri kazan.
   *
   * Erişim token'ı artık bellekte olduğu için sayfa yenilenmesinde
   * kayboluyor. Çerez ise duruyor -- ondan yeni bir token alıyoruz.
   * Kullanıcı açısından hiçbir şey olmamış gibi görünür.
   */
  useEffect(() => {
    let iptal = false

    async function baslat() {
      if (readStoredSession()) {
        await sessizYenile()
      }
      if (!iptal) setHazir(true)
    }
    baslat()

    return () => {
      iptal = true
    }
    // Yalnızca açılışta çalışmalı.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  /**
   * Çıkış: token'ı ve yenileme zincirini backend'de de iptal ettirir.
   *
   * İstek başarısız olsa bile yerel oturum her hâlükârda siliniyor:
   * kullanıcı çıkmak istedi, ağ hatası yüzünden ekranda oturumu açık
   * bırakmak onu daha kötü bir yerde bırakırdı.
   */
  const logout = useCallback(async () => {
    try {
      await api.post('/api/auth/logout')
    } catch {
      // Bilinçli olarak yutuluyor; yukarıdaki açıklamaya bakınız.
    }
    clearLocalSession()
  }, [clearLocalSession])

  /**
   * 401 gelirse önce sessiz yenilemeyi dener, olmazsa oturumu düşürür.
   *
   * NEDEN ÖNCE YENİLEME: erişim token'ı artık 15 dakika yaşıyor. Sekmesi
   * uzun süre arka planda kalmış bir kullanıcının ilk isteği süresi
   * dolmuş token'la gidebilir. Doğrudan dışarı atmak yerine sessizce
   * yenileyip isteği TEKRARLIYORUZ -- kullanıcı hiçbir şey fark etmez.
   *
   * Sonsuz döngüye karşı: yenilenmiş istek `_yenilendi` ile işaretleniyor,
   * ikinci kez denenmiyor.
   *
   * Üç uç dışarıda:
   *   - /api/auth/login   -> 401 "şifre yanlış" demektir, oturum zaten yok.
   *   - /api/auth/logout  -> çıkış akışı oturumu kendisi zaten siliyor.
   *   - /api/auth/refresh -> yenilemenin kendisi; tekrar denemek döngü olur.
   */
  useEffect(() => {
    const id = api.interceptors.response.use(
      (response) => response,
      async (error) => {
        const istek = error?.config
        const url = istek?.url ?? ''
        const kimlikUcu =
          url.includes('/api/auth/login') ||
          url.includes('/api/auth/logout') ||
          url.includes('/api/auth/refresh')

        if (error?.response?.status !== 401 || kimlikUcu || istek?._yenilendi) {
          if (error?.response?.status === 401 && !kimlikUcu) {
            clearLocalSession()
          }
          return Promise.reject(error)
        }

        const yeniOturum = await sessizYenile()
        if (!yeniOturum) {
          return Promise.reject(error)
        }

        istek._yenilendi = true
        return api(istek)
      },
    )
    return () => api.interceptors.response.eject(id)
  }, [clearLocalSession, sessizYenile])

  const login = useCallback(
    async (tcNo, password) => {
      const { data } = await api.post('/api/auth/login', { tcNo, password })
      return oturumuKur(data)
    },
    [oturumuKur],
  )

  const value = useMemo(
    () => ({
      session,
      login,
      logout,
      hazir,
      // Sessiz yenilemeyi disariya aciyoruz: test bu sayede es zamanli
      // cagri durumunu dogrudan kurabiliyor.
      yenile: sessizYenile,
      isAuthenticated: session !== null,
    }),
    [session, login, logout, hazir, sessizYenile],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
