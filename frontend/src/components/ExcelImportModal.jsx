import { useState } from 'react'
import { Alert, Button, FileInput, Modal, Table } from '@mantine/core'
import { importExamResults } from '../api/endpoints'
import { errorMessage } from '../api/client'
import { useKucukEkran } from '../hooks/useKucukEkran'

/**
 * Excel ile toplu sonuç yükleme.
 *
 * Backend satır bazlı çalışır: bir satır hatalıysa diğerleri yüklenmeye devam
 * eder ve her hatalı satır sebebiyle birlikte raporlanır. Bu yüzden burada
 * "başarılı/başarısız" ikilisi yerine özet + hata tablosu gösteriyoruz.
 */

// Backend ile aynı sınır (ExcelFileGuard.MAX_FILE_SIZE_BYTES). Burada da
// bakıyoruz ki kullanıcı dosyayı yükleyip bekledikten sonra reddedilmesin --
// seçer seçmez söylüyoruz. Asıl karar yine backend'in.
const MAX_FILE_SIZE = 5 * 1024 * 1024
const ALLOWED_EXTENSIONS = ['.xlsx', '.xls']

function formatSize(bytes) {
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
  return `${Math.round(bytes / 1024)} KB`
}

function validateFile(file) {
  if (!file) return null

  const name = file.name.toLowerCase()
  if (!ALLOWED_EXTENSIONS.some((ext) => name.endsWith(ext))) {
    return 'Yalnızca Excel dosyası yükleyebilirsiniz (.xlsx veya .xls).'
  }
  if (file.size === 0) {
    return 'Seçilen dosya boş.'
  }
  if (file.size > MAX_FILE_SIZE) {
    return `Dosya çok büyük (${formatSize(file.size)}). En fazla ${formatSize(MAX_FILE_SIZE)} yükleyebilirsiniz.`
  }
  return null
}

export default function ExcelImportModal({ opened, onClose, onImported }) {
  const kucukEkran = useKucukEkran()
  const [file, setFile] = useState(null)
  const [fileError, setFileError] = useState(null)
  const [submitting, setSubmitting] = useState(false)
  const [serverError, setServerError] = useState(null)
  const [report, setReport] = useState(null)

  const reset = () => {
    setFile(null)
    setFileError(null)
    setServerError(null)
    setReport(null)
  }

  const handleClose = () => {
    // Yükleme yapıldıysa liste tazelensin diye kapanışta haber ver.
    if (report?.successCount > 0) onImported()
    reset()
    onClose()
  }

  const handleFileChange = (selected) => {
    setFile(selected)
    setFileError(validateFile(selected))
    // Yeni dosya seçilince önceki denemenin sonucu ekranda kalmasın.
    setServerError(null)
    setReport(null)
  }

  const handleUpload = async () => {
    if (!file || fileError) return
    setServerError(null)
    setReport(null)
    setSubmitting(true)
    try {
      setReport(await importExamResults(file))
    } catch (err) {
      setServerError(errorMessage(err, 'Dosya yüklenemedi'))
    } finally {
      setSubmitting(false)
    }
  }

  const allFailed = report && report.totalRows > 0 && report.successCount === 0

  return (
    <Modal
      opened={opened}
      onClose={handleClose}
      title="Excel ile Toplu Sonuç Yükleme"
      centered
      radius="md"
      size="lg"
      // Telefonda tam ekran: hata raporu bir tablo, dar bir pencerede
      // okunmuyor. Genis ekranda eskisi gibi ortalanmis pencere.
      fullScreen={kucukEkran}
      // Yükleme sürerken yanlışlıkla kapatıp "ne oldu" durumunda kalmasın.
      closeOnClickOutside={!submitting}
      closeOnEscape={!submitting}
      withCloseButton={!submitting}
    >
      <div className="rounded-lg bg-slate-50 p-3 text-sm text-slate-600 ring-1 ring-slate-200">
        <p className="font-medium text-slate-700">Beklenen sütun sırası</p>
        <p className="mt-1">
          A: Sınav Kodu · B: TC No · C: Aday Adı · D: Durum (isteğe bağlı) · E: Açıklama (isteğe
          bağlı)
        </p>
        <p className="mt-1 text-slate-500">
          İlk satır başlık kabul edilir, veriler 2. satırdan okunur. Durum boş bırakılırsa
          &quot;Değerlendiriliyor&quot; atanır; dolduracaksanız Başarılı, Başarısız veya Beklemede
          yazabilirsiniz.
        </p>
        <p className="mt-1 text-slate-500">Tek dosyada en fazla 10.000 satır ve 5 MB.</p>
      </div>

      <FileInput
        label="Excel dosyası"
        placeholder="Dosya seçin (.xlsx / .xls)"
        accept=".xlsx,.xls"
        value={file}
        onChange={handleFileChange}
        error={fileError}
        clearable
        disabled={submitting}
        className="mt-4"
      />

      {submitting && (
        <Alert color="blue" variant="light" radius="md" className="mt-4">
          Dosya yükleniyor ve satırlar işleniyor. Büyük dosyalarda bu işlem biraz sürebilir,
          lütfen pencereyi kapatmayın.
        </Alert>
      )}

      {serverError && (
        <Alert color="red" variant="light" radius="md" className="mt-4" title="Dosya yüklenemedi">
          {serverError}
        </Alert>
      )}

      {report && (
        <div className="mt-4">
          <Alert
            color={allFailed ? 'red' : report.failureCount > 0 ? 'yellow' : 'green'}
            variant="light"
            radius="md"
            title={
              allFailed
                ? 'Hiçbir satır kaydedilemedi'
                : report.failureCount > 0
                  ? 'Yükleme tamamlandı, bazı satırlar atlandı'
                  : 'Yükleme tamamlandı'
            }
          >
            Toplam {report.totalRows} satır okundu · {report.successCount} başarılı ·{' '}
            {report.failureCount} hatalı
            {report.failureCount > 0 && (
              <span className="mt-1 block text-slate-600">
                Başarılı satırlar kaydedildi. Aşağıdaki satırları düzeltip dosyayı yeniden
                yükleyebilirsiniz; daha önce kaydedilenler mükerrer olarak atlanır.
              </span>
            )}
          </Alert>

          {report.errors?.length > 0 && (
            <div className="mt-3 max-h-64 overflow-y-auto rounded-lg ring-1 ring-slate-200">
              <Table striped verticalSpacing="xs" stickyHeader>
                <Table.Thead>
                  <Table.Tr>
                    <Table.Th w={90}>Satır</Table.Th>
                    <Table.Th>Hata</Table.Th>
                  </Table.Tr>
                </Table.Thead>
                <Table.Tbody>
                  {[...report.errors]
                    .sort((a, b) => a.rowNumber - b.rowNumber)
                    .map((rowError) => (
                      <Table.Tr key={rowError.rowNumber}>
                        <Table.Td className="text-slate-600">{rowError.rowNumber}</Table.Td>
                        <Table.Td className="text-slate-700">{rowError.reason}</Table.Td>
                      </Table.Tr>
                    ))}
                </Table.Tbody>
              </Table>
            </div>
          )}
        </div>
      )}

      <div className="mt-6 flex justify-end gap-2">
        <Button variant="default" onClick={handleClose} disabled={submitting}>
          {report ? 'Kapat' : 'Vazgeç'}
        </Button>
        <Button onClick={handleUpload} loading={submitting} disabled={!file || !!fileError}>
          Yükle
        </Button>
      </div>
    </Modal>
  )
}
