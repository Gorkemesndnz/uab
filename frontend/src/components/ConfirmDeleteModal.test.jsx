import { describe, expect, it, vi } from 'vitest'
import { renderWithProviders, screen, userEvent, waitFor } from '../test/renderWithProviders'
import ConfirmDeleteModal from './ConfirmDeleteModal'

/**
 * Silme onayinin ekrandaki davranisi.
 *
 * Buradaki asil derdimiz "silme calisiyor mu" degil -- o backend tarafinda
 * sinaniyor. Burada sorulan sey su: BIR KAYITTA olusan hata mesaji, BASKA
 * bir kayit icin acilan pencerede hala duruyor mu?
 */
describe('ConfirmDeleteModal', () => {
  it('hata mesaji, pencere yeniden acildiginda temizlenir', async () => {
    const user = userEvent.setup()

    // Birinci kayit: silme basarisiz olacak.
    const basarisizSilme = vi.fn().mockRejectedValue(new Error('olmadi'))

    const { rerender } = renderWithProviders(
      <ConfirmDeleteModal
        opened
        title="Sonucu Sil"
        itemLabel="A Kaydi"
        onConfirm={basarisizSilme}
        onClose={() => {}}
      />,
    )

    await user.click(screen.getByRole('button', { name: 'Sil' }))

    // On kosul: hata gercekten ekranda olmali, yoksa test bir sey kanitlamaz.
    await waitFor(() => {
      expect(screen.getByText(/Silme işlemi başarısız/i)).toBeInTheDocument()
    })

    // Pencere kapaniyor...
    rerender(
      <ConfirmDeleteModal
        opened={false}
        title="Sonucu Sil"
        itemLabel="A Kaydi"
        onConfirm={basarisizSilme}
        onClose={() => {}}
      />,
    )

    // ...ve BASKA bir kayit icin yeniden aciliyor.
    rerender(
      <ConfirmDeleteModal
        opened
        title="Sınavı Sil"
        itemLabel="B Kaydi"
        onConfirm={vi.fn()}
        onClose={() => {}}
      />,
    )

    /*
     * ASIL KONTROL: B kaydi icin henuz hicbir sey denenmedi; eski hatanin
     * burada gorunmesi kullaniciya yanlis bilgi verir. Silme geri
     * alinamadigi icin bu yanlis bilgi kotu: kullanici ya tekrar tekrar
     * denemeye kalkar ya da gercekte silinmis olan kaydi silinmedi sanir.
     */
    await waitFor(() => {
      expect(screen.queryByText(/Silme işlemi başarısız/i)).not.toBeInTheDocument()
    })
  })
})
