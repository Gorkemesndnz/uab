import { createContext } from 'react'

/**
 * Context nesnesi kendi dosyasında durur.
 * Sebep: bir dosya hem bileşen hem başka şeyler export ederse Vite'ın
 * fast-refresh'i (kaydedince sayfayı yenilemeden güncelleme) bozulur.
 */
export const AuthContext = createContext(null)
