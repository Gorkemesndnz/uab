import { beforeEach, describe, expect, it, vi } from 'vitest'
import { renderWithProviders, screen, userEvent, waitFor } from '../test/renderWithProviders'
import ExcelImportModal from './ExcelImportModal'
import { importExamResults } from '../api/endpoints'

vi.mock('../api/endpoints', () => ({
  importExamResults: vi.fn(),
}))

/**
 * Dosya secimini taklit eder. FileInput gizli bir <input type="file">
 * kullaniyor.
 *
 * applyAccept: input'taki accept=".xlsx,.xls" filtresine uyulsun mu?
 * Varsayilan false, cunku accept tarayicida yalnizca bir on filtredir --
 * kullanici dosya secicide "Tum dosyalar"i secip PDF gonderebiliyor.
 * Bizim test etmek istedigimiz sey tam olarak o durumda uygulamanin ne
 * yaptigi. userEvent.upload ise accept'e uymayan dosyayi hic secmiyor,
 * bu yuzden filtreyi gecici olarak kaldiriyoruz.
 */
async function dosyaSec(
  name,
  { size = 1024, type = 'application/vnd.ms-excel', applyAccept = false } = {},
) {
  const file = new File(['x'], name, { type })
  // File.size salt okunur; testte boyut taklidi icin tanimliyoruz.
  Object.defineProperty(file, 'size', { value: size })

  const input = document.querySelector('input[type="file"]')
  const accept = input.getAttribute('accept')
  if (!applyAccept) input.removeAttribute('accept')

  await userEvent.upload(input, file)

  if (!applyAccept && accept !== null) input.setAttribute('accept', accept)
  return file
}

function ac(props = {}) {
  return renderWithProviders(
    <ExcelImportModal opened onClose={() => {}} onImported={() => {}} {...props} />,
  )
}

beforeEach(() => {
  importExamResults.mockReset()
})

describe('ExcelImportModal - dosya dogrulama', () => {
  /**
   * Bu kontroller backend'dekinin (ExcelFileGuard) kopyasi degil, onunla
   * ayni sinirlarin erken uygulanmasi: kullanici 5 MB'lik dosyayi yukleyip
   * bekledikten sonra reddedilmesin, secer secmez ogrensin. Asil karar
   * yine backend'in.
   */
  it('Excel olmayan uzantiyi reddeder ve yukleme yaptirmaz', async () => {
    ac()
    await dosyaSec('rapor.pdf')

    expect(
      await screen.findByText('Yalnızca Excel dosyası yükleyebilirsiniz (.xlsx veya .xls).'),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Yükle' })).toBeDisabled()
  })

  /**
   * Ilk savunma katmani tarayicinin kendi filtresi: dosya secici varsayilan
   * olarak yalnizca Excel gosterir. Kullanici "Tum dosyalar"i secerse bu
   * filtre devre disi kalir, o yuzden ustteki test de gerekli.
   */
  it('dosya secicide yalnizca Excel uzantilarini onerir', () => {
    ac()
    expect(document.querySelector('input[type="file"]')).toHaveAttribute(
      'accept',
      '.xlsx,.xls',
    )
  })

  it('bos dosyayi reddeder', async () => {
    ac()
    await dosyaSec('bos.xlsx', { size: 0 })

    expect(await screen.findByText('Seçilen dosya boş.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Yükle' })).toBeDisabled()
  })

  it('5 MB ustu dosyayi boyutunu soyleyerek reddeder', async () => {
    ac()
    await dosyaSec('buyuk.xlsx', { size: 6 * 1024 * 1024 })

    // Mesaj hem secilen boyutu hem siniri sayiyla soylemeli.
    expect(await screen.findByText(/Dosya çok büyük \(6\.0 MB\)/)).toBeInTheDocument()
    expect(screen.getByText(/En fazla 5\.0 MB/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Yükle' })).toBeDisabled()
  })

  it('gecerli dosyada yukleme butonu acilir', async () => {
    ac()
    await dosyaSec('sonuclar.xlsx')

    await waitFor(() =>
      expect(screen.getByRole('button', { name: 'Yükle' })).toBeEnabled(),
    )
  })
})

describe('ExcelImportModal - sonuc raporu', () => {
  it('tamamen basarili yuklemede ozet gosterir', async () => {
    importExamResults.mockResolvedValue({
      totalRows: 3,
      successCount: 3,
      failureCount: 0,
      errors: [],
    })

    ac()
    await dosyaSec('sonuclar.xlsx')
    await userEvent.click(screen.getByRole('button', { name: 'Yükle' }))

    expect(await screen.findByText('Yükleme tamamlandı')).toBeInTheDocument()
    expect(screen.getByText(/3 başarılı/)).toBeInTheDocument()
  })

  /**
   * Ice aktarma satir bazli: bir satirin hatasi digerlerini dusurmuyor.
   * Kullanici hangi satirin neden atlandigini gorebilmeli, yoksa dosyayi
   * duzeltemez.
   */
  it('kismi basarida hatali satirlari sebebiyle listeler', async () => {
    importExamResults.mockResolvedValue({
      totalRows: 3,
      successCount: 2,
      failureCount: 1,
      errors: [{ rowNumber: 4, reason: 'TC no 11 haneli olmali' }],
    })

    ac()
    await dosyaSec('sonuclar.xlsx')
    await userEvent.click(screen.getByRole('button', { name: 'Yükle' }))

    expect(
      await screen.findByText('Yükleme tamamlandı, bazı satırlar atlandı'),
    ).toBeInTheDocument()
    expect(screen.getByText('4')).toBeInTheDocument()
    expect(screen.getByText('TC no 11 haneli olmali')).toBeInTheDocument()
  })

  it('hicbir satir kaydedilemediginde bunu ayrica belirtir', async () => {
    importExamResults.mockResolvedValue({
      totalRows: 2,
      successCount: 0,
      failureCount: 2,
      errors: [
        { rowNumber: 3, reason: 'Sinav kodu bulunamadi' },
        { rowNumber: 2, reason: 'TC no bos olamaz' },
      ],
    })

    ac()
    await dosyaSec('sonuclar.xlsx')
    await userEvent.click(screen.getByRole('button', { name: 'Yükle' }))

    expect(await screen.findByText('Hiçbir satır kaydedilemedi')).toBeInTheDocument()
  })

  /**
   * Hatalar backend'den geldigi sirada degil, satir numarasina gore
   * siralanmali: kullanici dosyasini yukaridan asagi duzeltiyor.
   */
  it('hatalari satir numarasina gore siralar', async () => {
    importExamResults.mockResolvedValue({
      totalRows: 3,
      successCount: 0,
      failureCount: 3,
      errors: [
        { rowNumber: 9, reason: 'Ucuncu' },
        { rowNumber: 2, reason: 'Birinci' },
        { rowNumber: 5, reason: 'Ikinci' },
      ],
    })

    ac()
    await dosyaSec('sonuclar.xlsx')
    await userEvent.click(screen.getByRole('button', { name: 'Yükle' }))

    await screen.findByText('Hiçbir satır kaydedilemedi')
    const satirlar = screen.getAllByRole('row').slice(1) // basligi atla
    expect(satirlar.map((r) => r.textContent)).toEqual([
      '2Birinci',
      '5Ikinci',
      '9Ucuncu',
    ])
  })

  /**
   * Backend dosyanin tamamini reddettiginde (yanlis imza, satir siniri,
   * bos sayfa) mesaji ekranda gormeli; sessizce "0 satir" demek en kotu
   * davranis olurdu.
   */
  it('sunucu dosyayi tumden reddederse mesajini gosterir', async () => {
    importExamResults.mockRejectedValue({
      response: {
        status: 400,
        data: { message: 'Bu dosya bir Excel dosyasi degil.' },
      },
    })

    ac()
    await dosyaSec('sahte.xlsx')
    await userEvent.click(screen.getByRole('button', { name: 'Yükle' }))

    expect(await screen.findByText('Bu dosya bir Excel dosyasi degil.')).toBeInTheDocument()
  })
})
