import { describe, expect, it, vi, beforeEach } from 'vitest'
import { renderWithProviders, screen, userEvent, waitFor } from '../test/renderWithProviders'
import TcNoCell from './TcNoCell'

// Gercek istek atmiyoruz: burada test edilen sey ekranin davranisi --
// "acik TC ancak istenince gosteriliyor mu" sorusu. Sunucu tarafinin
// dogrulugu backend testlerinde (TcNoProtectionIntegrationTest) sinaniyor.
vi.mock('../api/endpoints', () => ({
  revealExamResultTcNo: vi.fn(),
}))

const { revealExamResultTcNo } = await import('../api/endpoints')

function ekranaBas() {
  return renderWithProviders(
    <TcNoCell resultId="r-1" maskedTcNo="*********01" candidateFullName="Aday Bir" />,
  )
}

describe('TcNoCell', () => {
  beforeEach(() => {
    revealExamResultTcNo.mockReset()
  })

  /**
   * Korumanin ekrandaki karsiligi: liste acildiginda TC maskeli olmali.
   * Acik numara istenmeden gorunuyorsa maskelemenin bir anlami kalmaz.
   */
  it('varsayilan olarak TC maskeli gosterilir', () => {
    ekranaBas()

    expect(screen.getByText('*********01')).toBeInTheDocument()
  })

  /**
   * Asil onemli olan: sayfa acildiginda acik TC icin istek ATILMAMALI.
   * Atilsaydi her liste goruntulemesi denetim kaydina duser, kayit anlamsiz
   * hale gelir ve TC gereksiz yere aga cikardi.
   */
  it('sayfa acilirken acik TC istegi atilmaz', () => {
    ekranaBas()

    expect(revealExamResultTcNo).not.toHaveBeenCalled()
  })

  it('goster dugmesine basilinca acik TC gorunur', async () => {
    revealExamResultTcNo.mockResolvedValue({
      id: 'r-1',
      candidateTcNo: '12345678901',
      candidateFullName: 'Aday Bir',
    })

    ekranaBas()
    await userEvent.click(screen.getByRole('button', { name: /TC no'sunu göster/i }))

    await waitFor(() => expect(screen.getByText('12345678901')).toBeInTheDocument())
    expect(revealExamResultTcNo).toHaveBeenCalledWith('r-1')
  })

  /** Sunucu reddederse (yetki yok, kayit silinmis) TC acilmamali ve hata gorunmeli. */
  it('istek basarisiz olursa TC acilmaz ve hata gosterilir', async () => {
    revealExamResultTcNo.mockRejectedValue({ response: { status: 403 } })

    ekranaBas()
    await userEvent.click(screen.getByRole('button', { name: /TC no'sunu göster/i }))

    await waitFor(() => expect(screen.getByText(/yetkiniz yok/i)).toBeInTheDocument())
    expect(screen.getByText('*********01')).toBeInTheDocument()
  })
})
