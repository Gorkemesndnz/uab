import { describe, expect, it } from 'vitest'
import { formatDate, formatDateTime } from './format'

/**
 * Bicimleyicilerin asil isi, backend'den gelen ham tarihi kullaniciya
 * okunur hale getirmek. Testlerin cogu "bozuk veri geldiginde ne oluyor"
 * sorusuna bakiyor: ekranda "Invalid Date" gormek istemiyoruz.
 */
describe('formatDate', () => {
  it('backend tarihini Turkce okunur bicime cevirir', () => {
    expect(formatDate('2026-03-14')).toBe('14 Mart 2026')
  })

  it('deger yoksa tire gosterir', () => {
    expect(formatDate(null)).toBe('—')
    expect(formatDate(undefined)).toBe('—')
    expect(formatDate('')).toBe('—')
  })

  /**
   * Cevrilemeyen deger oldugu gibi gosteriliyor. Boylece ekranda
   * "Invalid Date" yerine hic olmazsa ham veri gorunuyor -- yoneticiye
   * "burada bir tuhaflik var" demenin en ucuz yolu.
   */
  it('gecersiz tarihi oldugu gibi birakir', () => {
    expect(formatDate('tarih-degil')).toBe('tarih-degil')
  })
})

describe('formatDateTime', () => {
  it('saat bilgisini de gosterir', () => {
    const formatted = formatDateTime('2026-09-07T21:00:02.643726')

    // Tam metni sabitlemiyoruz: gun/ay/yil ve saat ayraclari calisma
    // ortamina gore degisebiliyor. Onemli olan parcalarin hepsinin olmasi.
    expect(formatted).toContain('07')
    expect(formatted).toContain('09')
    expect(formatted).toContain('2026')
    expect(formatted).toContain('21')
  })

  it('deger yoksa tire gosterir', () => {
    expect(formatDateTime(null)).toBe('—')
  })

  it('gecersiz degeri oldugu gibi birakir', () => {
    expect(formatDateTime('bozuk')).toBe('bozuk')
  })
})
