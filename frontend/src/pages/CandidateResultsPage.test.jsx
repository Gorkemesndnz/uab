import { beforeEach, describe, expect, it, vi } from 'vitest'
import { renderWithProviders, screen, userEvent, waitFor } from '../test/renderWithProviders'
import CandidateResultsPage from './CandidateResultsPage'
import { fetchMyResults } from '../api/endpoints'

// Ag katmanini degistiriyoruz: testin konusu sayfanin davranisi, backend degil.
vi.mock('../api/endpoints', () => ({
  fetchMyResults: vi.fn(),
}))

const SONUC = {
  id: 'r1',
  examName: 'Ehliyet Sinavi',
  examDate: '2026-03-14',
  status: 'APPROVED',
  explanation: 'Tebrikler',
}

beforeEach(() => {
  fetchMyResults.mockReset()
})

describe('CandidateResultsPage', () => {
  it('acilista sonuclari cekip listeler', async () => {
    fetchMyResults.mockResolvedValue([SONUC])

    renderWithProviders(<CandidateResultsPage />)

    expect(await screen.findByText('Ehliyet Sinavi')).toBeInTheDocument()
    expect(screen.getByText('14 Mart 2026')).toBeInTheDocument()
    expect(screen.getByText('Başarılı')).toBeInTheDocument()
    expect(screen.getByText('Tebrikler')).toBeInTheDocument()
    expect(fetchMyResults).toHaveBeenCalledTimes(1)
  })

  it('sonuc yoksa bos ekran mesaji gosterir', async () => {
    fetchMyResults.mockResolvedValue([])

    renderWithProviders(<CandidateResultsPage />)

    expect(
      await screen.findByText('Henüz açıklanmış bir sonucunuz yok'),
    ).toBeInTheDocument()
  })

  it('istek basarisiz olursa hata mesajini gosterir', async () => {
    fetchMyResults.mockRejectedValue({ code: 'ERR_NETWORK' })

    renderWithProviders(<CandidateResultsPage />)

    expect(
      await screen.findByText('Sunucuya ulaşılamıyor. Backend çalışıyor mu?'),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Tekrar dene' })).toBeInTheDocument()
  })

  /**
   * Bu testin gecmisi var: veri cekme useEffect + useCallback sarmalindan
   * cikarilip effect'in icine alindi, "Tekrar dene" de bir sayaci artirarak
   * effect'i yeniden tetikliyor. Buton basildiginda gercekten yeni bir
   * istek gidiyor mu, korudugumuz sey bu.
   */
  it('tekrar dene basilinca yeniden istek atar ve ekrani duzeltir', async () => {
    fetchMyResults
      .mockRejectedValueOnce({ code: 'ERR_NETWORK' })
      .mockResolvedValueOnce([SONUC])

    renderWithProviders(<CandidateResultsPage />)

    const retry = await screen.findByRole('button', { name: 'Tekrar dene' })
    await userEvent.click(retry)

    expect(await screen.findByText('Ehliyet Sinavi')).toBeInTheDocument()
    expect(screen.queryByText('Tekrar dene')).not.toBeInTheDocument()
    expect(fetchMyResults).toHaveBeenCalledTimes(2)
  })

  /**
   * Istek donmeden sayfa kapanirsa uygulama patlamamali ve gec gelen cevap
   * ekrana bir sey basmamali.
   *
   * Durustce soylemek gerekirse bu test korumanin kendisini degil, sonucunu
   * olcuyor: effect'teki `active` bayragini kaldirsak bu test yine gecerdi.
   * Sebebi, React 18'den beri sokulmus bilesene setState'in artik ne konsola
   * uyari basmasi ne de hata firlatmasi -- sessizce yok sayiliyor. Yani
   * bayragin varligini jsdom'da dogrudan gozlemenin bir yolu yok.
   *
   * Bayrak yine de kodda duruyor cunku gec donen cevabin state'e yazilmasini
   * engellemek dogru davranis; burada en azindan sokulme aninda bir cokme
   * olmadigini garantiliyoruz.
   */
  it('istek donmeden sayfa kapanirsa cokme olmaz', async () => {
    let cevapVer
    fetchMyResults.mockReturnValue(
      new Promise((resolve) => {
        cevapVer = resolve
      }),
    )

    const { unmount } = renderWithProviders(<CandidateResultsPage />)
    await waitFor(() => expect(fetchMyResults).toHaveBeenCalledTimes(1))

    // Istek daha ucarken bileseni sok, sonra cevabi ver.
    expect(() => unmount()).not.toThrow()
    cevapVer([SONUC])
    await new Promise((r) => setTimeout(r, 50))

    expect(screen.queryByText('Ehliyet Sinavi')).not.toBeInTheDocument()
  })

  /**
   * Rozet zaten "Başarılı" diyorsa aciklamada da ayni seyi yazmanin
   * kullaniciya kattigi bir sey yok; o satiri hic basmiyoruz.
   */
  it('rozetin tekrari olan aciklamayi gostermez', async () => {
    fetchMyResults.mockResolvedValue([
      { ...SONUC, explanation: 'Başarılı' },
    ])

    renderWithProviders(<CandidateResultsPage />)

    await screen.findByText('Ehliyet Sinavi')
    // Rozet var; ayni metin ikinci kez (aciklama olarak) basilmamis olmali.
    expect(screen.getAllByText('Başarılı')).toHaveLength(1)
  })

  it('rozetten farkli aciklamayi gosterir', async () => {
    fetchMyResults.mockResolvedValue([
      { ...SONUC, status: 'REJECTED', explanation: 'Direksiyon puani yetersiz' },
    ])

    renderWithProviders(<CandidateResultsPage />)

    expect(await screen.findByText('Direksiyon puani yetersiz')).toBeInTheDocument()
  })
})
