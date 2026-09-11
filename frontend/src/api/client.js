import axios from 'axios'

/**
 * Tüm backend istekleri buradan geçer.
 * baseURL boş bırakıldı: istekler /api/... olarak gider, Vite dev sunucusu
 * bunu localhost:8080'e proxy'ler (bkz. vite.config.js). Ayrı bir adres
 * gerekirse VITE_API_BASE_URL ile ezilebilir.
 */
export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '',
  headers: { 'Content-Type': 'application/json' },

  /**
   * Çerezlerin isteğe eklenmesi için ŞART.
   *
   * Yenileme token'ı HttpOnly çerezde taşınıyor ve frontend (5173) ile
   * backend (8080) farklı köken sayılıyor. Bu bayrak olmadan tarayıcı
   * çerezi hiç göndermez -- sessiz yenileme çalışmaz, kullanıcı 15
   * dakikada bir dışarı atılır.
   */
  withCredentials: true,
})

/**
 * Erişim token'ı SADECE BELLEKTE tutulur.
 *
 * Eskiden localStorage'daydı. Oradaki sorun: JavaScript onu okuyabilir,
 * yani sayfadaki herhangi bir XSS açığı token'ı doğrudan çalabilirdi.
 * Modül kapsamındaki bu değişken, sekme kapanınca ya da sayfa yenilenince
 * kaybolur -- kalıcı bir kopya bırakmaz.
 *
 * Sayfa yenilendiğinde oturumun kaybolmaması, yenileme çerezinden yeni
 * token alınmasıyla sağlanır (bkz. AuthContext > sessizYenile).
 */
let erisimTokeni = null

export function setAccessToken(token) {
  erisimTokeni = token
}

export function getAccessToken() {
  return erisimTokeni
}

// Her isteğe bellekteki token'ı ekler.
api.interceptors.request.use((config) => {
  if (erisimTokeni) {
    config.headers.Authorization = `Bearer ${erisimTokeni}`
  }
  return config
})

/**
 * Backend hataları {status, error, message, path, timestamp} biçiminde döner.
 * Burada okunabilir tek bir mesaja indirgiyoruz ki ekranlar her seferinde
 * aynı ayıklamayı tekrar etmesin.
 */
export function errorMessage(error, fallback = 'Beklenmeyen bir hata oluştu') {
  if (error?.response?.data?.message) {
    return error.response.data.message
  }
  if (error?.response?.status === 401) {
    return 'TC no veya şifre hatalı'
  }
  if (error?.response?.status === 403) {
    return 'Bu işlem için yetkiniz yok'
  }
  // Çok fazla hatalı giriş denemesi. Backend normalde ne kadar beklenmesi
  // gerektiğini message alanında yazıyor (yukarıda yakalanır); bu satır
  // o mesaj gelmezse kullanıcının "şifrem yanlış" sanıp denemeye devam
  // etmesini önler.
  if (error?.response?.status === 429) {
    return 'Çok fazla hatalı giriş denemesi yapıldı. Lütfen bir süre sonra tekrar deneyin.'
  }
  if (error?.code === 'ERR_NETWORK') {
    return 'Sunucuya ulaşılamıyor. Backend çalışıyor mu?'
  }
  return fallback
}
