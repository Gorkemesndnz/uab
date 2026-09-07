import { useState } from 'react'
import { Alert, Button, FileInput, Modal, Table } from '@mantine/core'
import { importExamResults } from '../api/endpoints'
import { errorMessage } from '../api/client'

/**
 * Excel ile toplu sonuç yükleme.
 *
 * Backend satır bazlı çalışır: bir satır hatalıysa diğerleri yüklenmeye devam
 * eder ve her hatalı satır sebebiyle birlikte raporlanır. Bu yüzden burada
 * "başarılı/başarısız" ikilisi yerine özet + hata tablosu gösteriyoruz.
 */
export default function ExcelImportModal({ opened, onClose, onImported }) {
  const [file, setFile] = useState(null)
  const [submitting, setSubmitting] = useState(false)
  const [serverError, setServerError] = useState(null)
  const [report, setReport] = useState(null)

  const reset = () => {
    setFile(null)
    setServerError(null)
    setReport(null)
  }

  const handleClose = () => {
    // Yükleme yapıldıysa liste tazelensin diye kapanışta haber ver.
    if (report?.successCount > 0) onImported()
    reset()
    onClose()
  }

  const handleUpload = async () => {
    if (!file) return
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

  return (
    <Modal
      opened={opened}
      onClose={handleClose}
      title="Excel ile Toplu Sonuç Yükleme"
      centered
      radius="md"
      size="lg"
    >
      <div className="rounded-lg bg-slate-50 p-3 text-sm text-slate-600 ring-1 ring-slate-200">
        <p className="font-medium text-slate-700">Beklenen sütun sırası</p>
        <p className="mt-1">
          A: Sınav Kodu · B: TC No · C: Aday Adı · D: Durum (isteğe bağlı) · E: Açıklama (isteğe
          bağlı)
        </p>
        <p className="mt-1 text-slate-500">
          İlk satır başlık kabul edilir, veriler 2. satırdan okunur. Durum boş bırakılırsa
          &quot;Değerlendiriliyor&quot; atanır.
        </p>
      </div>

      <FileInput
        label="Excel dosyası"
        placeholder="Dosya seçin (.xlsx / .xls)"
        accept=".xlsx,.xls"
        value={file}
        onChange={setFile}
        clearable
        className="mt-4"
      />

      {serverError && (
        <Alert color="red" variant="light" radius="md" className="mt-4">
          {serverError}
        </Alert>
      )}

      {report && (
        <div className="mt-4">
          <Alert
            color={report.failureCount > 0 ? 'yellow' : 'green'}
            variant="light"
            radius="md"
            title="Yükleme tamamlandı"
          >
            Toplam {report.totalRows} satır okundu · {report.successCount} başarılı ·{' '}
            {report.failureCount} hatalı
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
                  {report.errors.map((rowError) => (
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
        <Button onClick={handleUpload} loading={submitting} disabled={!file}>
          Yükle
        </Button>
      </div>
    </Modal>
  )
}
