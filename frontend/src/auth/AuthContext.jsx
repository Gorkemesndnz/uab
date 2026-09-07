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

  const logout = useCallback(() => {
    localStorage.removeItem(TOKEN_STORAGE_KEY)
    localStorage.removeItem(SESSION_STORAGE_KEY)
    setSession(null)
  }, [])

  /**
   * Token süresi dolduğu için 401 gelirse oturumu düşürür.
   * Login isteğinin kendisi hariç -- orada 401 "şifre yanlış" demektir,
   * oturum zaten yok.
   */
  useEffect(() => {
    const id = api.interceptors.response.use(
      (response) => response,
      (error) => {
        const url = error?.config?.url ?? ''
        if (error?.response?.status === 401 && !url.includes('/api/auth/login')) {
          logout()
        }
        return Promise.reject(error)
      },
    )
    return () => api.interceptors.response.eject(id)
  }, [logout])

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
