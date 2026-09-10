import { useCallback, useEffect, useMemo, useState } from 'react'
import { api, TOKEN_STORAGE_KEY } from '../api/client'
import { AuthContext } from './authContextObject'

const SESSION_STORAGE_KEY = 'uab.session'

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

function isExpired(token) {
  const claims = decodeToken(token)
  if (!claims?.exp) return true
  return claims.exp * 1000 <= Date.now()
}

/** Sayfa yenilendiğinde localStorage'daki oturumu geri yükler. */
function readStoredSession() {
  const token = localStorage.getItem(TOKEN_STORAGE_KEY)
  const raw = localStorage.getItem(SESSION_STORAGE_KEY)
  if (!token || !raw || isExpired(token)) {
    localStorage.removeItem(TOKEN_STORAGE_KEY)
    localStorage.removeItem(SESSION_STORAGE_KEY)
    return null
  }
  try {
    return JSON.parse(raw)
  } catch {
    return null
  }
}

export function AuthProvider({ children }) {
  const [session, setSession] = useState(readStoredSession)

  /** Yerel oturum izlerini siler. Backend'e haber vermez. */
  const clearLocalSession = useCallback(() => {
    localStorage.removeItem(TOKEN_STORAGE_KEY)
    localStorage.removeItem(SESSION_STORAGE_KEY)
    setSession(null)
  }, [])

  /**
   * Çıkış: token'ı backend'de de iptal ettirir.
   *
   * Eskiden token yalnızca tarayıcıdan siliniyordu; backend onu süresi
   * dolana kadar (varsayılan 1 saat) kabul etmeye devam ediyordu. Token
   * bir yerden ele geçmişse çıkış yapmak saldırganı durdurmuyordu.
   *
   * İstek başarısız olsa bile yerel oturum her hâlükârda siliniyor:
   * kullanıcı çıkmak istedi, ağ hatası yüzünden ekranda oturumu açık
   * bırakmak onu daha kötü bir yerde bırakırdı. Bu durumda token sunucuda
   * geçerli kalır -- ama zaten bugünkü davranış bu; kötüleşen bir şey yok.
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
   * Token süresi dolduğu için 401 gelirse oturumu düşürür.
   *
   * Burada logout() DEĞİL clearLocalSession() çağrılıyor: token zaten
   * geçersiz, backend'e çıkış isteği atmanın iptal edecek bir şeyi yok.
   * Üstelik o istek de 401 dönerdi ve kendini tetikleyen bir döngüye
   * yol açardı.
   *
   * İki uç dışarıda:
   *   - /api/auth/login  -> 401 "şifre yanlış" demektir, oturum zaten yok.
   *   - /api/auth/logout -> çıkış akışı oturumu kendisi zaten siliyor.
   */
  useEffect(() => {
    const id = api.interceptors.response.use(
      (response) => response,
      (error) => {
        const url = error?.config?.url ?? ''
        const kimlikUcu =
          url.includes('/api/auth/login') || url.includes('/api/auth/logout')
        if (error?.response?.status === 401 && !kimlikUcu) {
          clearLocalSession()
        }
        return Promise.reject(error)
      },
    )
    return () => api.interceptors.response.eject(id)
  }, [clearLocalSession])

  const login = useCallback(async (tcNo, password) => {
    const { data } = await api.post('/api/auth/login', { tcNo, password })

    // Backend rolü "ROLE_ADMIN" / "ROLE_CANDIDATE" biçiminde döner.
    const nextSession = {
      tcNo: data.tcNo,
      role: data.role,
      isAdmin: data.role === 'ROLE_ADMIN',
    }

    localStorage.setItem(TOKEN_STORAGE_KEY, data.token)
    localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(nextSession))
    setSession(nextSession)

    return nextSession
  }, [])

  const value = useMemo(
    () => ({ session, login, logout, isAuthenticated: session !== null }),
    [session, login, logout],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
