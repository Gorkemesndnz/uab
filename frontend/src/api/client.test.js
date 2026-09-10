import { describe, expect, it } from 'vitest'
import { errorMessage } from './client'

/**
 * Her ekran hatayi bu fonksiyondan geciriyor; dolayisiyla kullanicinin
 * gordugu hata metinlerinin tek kaynagi burasi. Testler iki seyi koruyor:
 * backend'in yazdigi mesaj asla ezilmemeli, ezilirse de kullaniciya ham
 * teknik metin degil anlasilir bir cumle gitmeli.
 */
describe('errorMessage', () => {
  it('backend mesajini oldugu gibi gecirir', () => {
    const error = {
      response: { status: 400, data: { message: 'Sinav kodu bulunamadi' } },
    }

    expect(errorMessage(error)).toBe('Sinav kodu bulunamadi')
  })

  /**
   * Backend mesaji her zaman daha spesifik: durum koduna bakip genel bir
   * cumle yazmak yerine onu tercih ediyoruz.
   */
  it('backend mesaji varsa durum koduna gore yazmaz', () => {
    const error = {
      response: { status: 401, data: { message: 'Oturum suresi doldu' } },
    }

    expect(errorMessage(error)).toBe('Oturum suresi doldu')
  })

  it('mesajsiz 401 icin giris hatasi soyler', () => {
    expect(errorMessage({ response: { status: 401, data: {} } })).toBe(
      'TC no veya şifre hatalı',
    )
  })

  it('mesajsiz 403 icin yetki hatasi soyler', () => {
    expect(errorMessage({ response: { status: 403, data: {} } })).toBe(
      'Bu işlem için yetkiniz yok',
    )
  })

  /**
   * Cok fazla hatali giris denemesi (429).
   *
   * Bunun 401'den ayri bir metin olmasi onemli: kullanici "sifrem yanlis"
   * sanip denemeye devam ederse kilit suresi hic dolmaz. Beklemesi
   * gerektigini bilmeli.
   */
  it('mesajsiz 429 icin beklemesi gerektigini soyler', () => {
    expect(errorMessage({ response: { status: 429, data: {} } })).toBe(
      'Çok fazla hatalı giriş denemesi yapıldı. Lütfen bir süre sonra tekrar deneyin.',
    )
  })

  /** Backend ne kadar beklenecegini yaziyorsa o mesaj kullanilmali. */
  it('429 icin backend mesaji varsa onu gecirir', () => {
    const error = {
      response: {
        status: 429,
        data: { message: 'Çok fazla hatalı giriş denemesi yapıldı. Lütfen 15 dakika sonra tekrar deneyin.' },
      },
    }

    expect(errorMessage(error)).toContain('15 dakika')
  })

  /**
   * Backend kapaliyken axios ERR_NETWORK doner ve response hic olusmaz.
   * Kullanici "Beklenmeyen bir hata" yerine ne yapmasi gerektigini gormeli.
   */
  it('sunucuya ulasilamadiginda sebebini soyler', () => {
    expect(errorMessage({ code: 'ERR_NETWORK' })).toBe(
      'Sunucuya ulaşılamıyor. Backend çalışıyor mu?',
    )
  })

  it('taninmayan hatada cagiranin verdigi metni kullanir', () => {
    expect(errorMessage({}, 'Sonuçlar yüklenemedi')).toBe('Sonuçlar yüklenemedi')
  })

  it('hicbir sey bilinmiyorsa genel bir metin doner', () => {
    expect(errorMessage(null)).toBe('Beklenmeyen bir hata oluştu')
  })
})
