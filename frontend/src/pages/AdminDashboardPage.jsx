import { useCallback, useEffect, useState } from 'react'
import { ActionIcon, Alert, Button, Loader, Table, TextInput, Tooltip } from '@mantine/core'
import AppHeader from '../components/AppHeader'
import ResultStatusBadge from '../components/ResultStatusBadge'
import ExamFormModal from '../components/ExamFormModal'
import ExamResultFormModal from '../components/ExamResultFormModal'
import ExcelImportModal from '../components/ExcelImportModal'
import ConfirmDeleteModal from '../components/ConfirmDeleteModal'
import TablePagination from '../components/TablePagination'
import TcNoCell from '../components/TcNoCell'
import { deleteExam, deleteExamResult, fetchExamResults, fetchExams } from '../api/endpoints'
import { errorMessage } from '../api/client'
import { formatDate } from '../utils/format'

/** Kalem ve cop kutusu ikonlari: ayri bir ikon paketi eklememek icin satir ici SVG. */
function EditIcon() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
      <path d="M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4Z" />
    </svg>
  )
}

function DeleteIcon() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
      <path d="M3 6h18M8 6V4h8v2M19 6l-1 14H6L5 6M10 11v6M14 11v6" />
    </svg>
  )
}

export default function AdminDashboardPage() {
  const emptyPage = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }

  const [exams, setExams] = useState(emptyPage)
  const [results, setResults] = useState(emptyPage)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  // Arama artik backend'de yapiliyor; kullanici yazdikca istek atmamak icin
  // yazilan metin (search) ile sorgulanan metin (appliedSearch) ayri tutuluyor.
  const [search, setSearch] = useState('')
  const [appliedSearch, setAppliedSearch] = useState('')
  const [examPaging, setExamPaging] = useState({ page: 0, size: 20 })
  const [resultPaging, setResultPaging] = useState({ page: 0, size: 20 })

  // Sinav formundaki sinav secimi icin tum sinavlarin listesi gerekiyor;
  // sayfali liste yalnizca o sayfayi verdiginden ayrica cekiliyor.
  const [allExams, setAllExams] = useState([])

  // Acik olan modal ve uzerinde calisilan kayit.
  const [examModal, setExamModal] = useState({ open: false, exam: null })
  const [resultModal, setResultModal] = useState({ open: false, result: null })
  const [importOpen, setImportOpen] = useState(false)
  const [deleteTarget, setDeleteTarget] = useState(null)

  const load = useCallback(
    async ({ initial = false } = {}) => {
      if (!initial) setLoading(true)
      setError(null)
      try {
        const [examPage, resultPage, allExamPage] = await Promise.all([
          fetchExams({ ...examPaging }),
          fetchExamResults({ ...resultPaging, search: appliedSearch }),
          // Formdaki sinav secimi tum sinavlari gormeli; ust sinir olan 200 isteniyor.
          fetchExams({ page: 0, size: 200 }),
        ])
        setExams(examPage)
        setResults(resultPage)
        setAllExams(allExamPage.content)
      } catch (err) {
        setError(errorMessage(err, 'Veriler yüklenemedi'))
      } finally {
        setLoading(false)
      }
    },
    [examPaging, resultPaging, appliedSearch],
  )

  // Sayfalama veya arama degisince yeniden yukle.
  useEffect(() => {
    load({ initial: exams.totalElements === 0 && loading })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [examPaging, resultPaging, appliedSearch])

  /**
   * Arama artik sunucuda: her tusa basista istek atmamak icin 400 ms bekleyip
   * kullanici yazmayi birakinca sorguluyoruz (debounce).
   */
  useEffect(() => {
    const timer = setTimeout(() => {
      if (search.trim() !== appliedSearch) {
        setAppliedSearch(search.trim())
        setResultPaging((prev) => ({ ...prev, page: 0 }))
      }
    }, 400)
    return () => clearTimeout(timer)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [search])

  /**
   * Sinav silinince ona bagli sonuclar da listeden dusmeli; ayrica backend
   * bagli sonuc varsa hata dondurebilir. Iki durumu da dogru yansitmak icin
   * silme sonrasi listeyi bastan cekiyoruz.
   */
  const handleDelete = async () => {
    if (deleteTarget.type === 'exam') {
      await deleteExam(deleteTarget.item.id)
    } else {
      await deleteExamResult(deleteTarget.item.id)
    }
    await load()
  }

  return (
    <div className="min-h-full bg-slate-100">
      <AppHeader title="Yönetim Paneli" />

      <main className="mx-auto max-w-5xl px-4 py-8">
        {loading && (
          <div className="flex justify-center py-16">
            <Loader color="uabRed" />
          </div>
        )}

        {!loading && error && (
          <Alert color="red" variant="light" radius="md" title="Veriler yüklenemedi">
            <p>{error}</p>
            <Button variant="light" color="red" size="xs" className="mt-3" onClick={() => load()}>
              Tekrar dene
            </Button>
          </Alert>
        )}

        {!loading && !error && (
          <div className="flex flex-col gap-8">
            {/* --- Sinavlar --- */}
            <section>
              <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
                <h2 className="font-semibold text-slate-800">
                  Sınavlar <span className="text-slate-400">({exams.totalElements})</span>
                </h2>
                <Button size="sm" onClick={() => setExamModal({ open: true, exam: null })}>
                  Yeni Sınav
                </Button>
              </div>

              <div className="overflow-x-auto rounded-xl bg-white ring-1 ring-slate-200">
                <Table striped highlightOnHover verticalSpacing="sm" miw={640}>
                  <Table.Thead>
                    <Table.Tr>
                      <Table.Th>Sınav Adı</Table.Th>
                      <Table.Th>Kod</Table.Th>
                      <Table.Th>Tarih</Table.Th>
                      <Table.Th>Durum</Table.Th>
                      <Table.Th w={90}>İşlem</Table.Th>
                    </Table.Tr>
                  </Table.Thead>
                  <Table.Tbody>
                    {exams.content.length === 0 && (
                      <Table.Tr>
                        <Table.Td colSpan={5} className="text-center text-slate-500">
                          Kayıtlı sınav yok
                        </Table.Td>
                      </Table.Tr>
                    )}
                    {exams.content.map((exam) => (
                      <Table.Tr key={exam.id}>
                        <Table.Td className="font-medium text-slate-800">{exam.examName}</Table.Td>
                        <Table.Td className="text-slate-600">{exam.examCode}</Table.Td>
                        <Table.Td className="text-slate-600">{formatDate(exam.examDate)}</Table.Td>
                        <Table.Td>
                          <span
                            className={exam.status === 'ACTIVE' ? 'text-green-700' : 'text-slate-400'}
                          >
                            {exam.status === 'ACTIVE' ? 'Aktif' : 'Pasif'}
                          </span>
                        </Table.Td>
                        <Table.Td>
                          <div className="flex gap-1">
                            <Tooltip label="Düzenle" withArrow>
                              <ActionIcon
                                variant="subtle"
                                color="gray"
                                aria-label={`${exam.examName} sınavını düzenle`}
                                onClick={() => setExamModal({ open: true, exam })}
                              >
                                <EditIcon />
                              </ActionIcon>
                            </Tooltip>
                            <Tooltip label="Sil" withArrow>
                              <ActionIcon
                                variant="subtle"
                                color="red"
                                aria-label={`${exam.examName} sınavını sil`}
                                onClick={() =>
                                  setDeleteTarget({ type: 'exam', item: exam, label: exam.examName })
                                }
                              >
                                <DeleteIcon />
                              </ActionIcon>
                            </Tooltip>
                          </div>
                        </Table.Td>
                      </Table.Tr>
                    ))}
                  </Table.Tbody>
                </Table>
              </div>

              <TablePagination
                page={exams.page}
                size={exams.size}
                totalElements={exams.totalElements}
                totalPages={exams.totalPages}
                onChange={setExamPaging}
              />
            </section>

            {/* --- Sonuclar --- */}
            <section>
              <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
                <h2 className="font-semibold text-slate-800">
                  Sınav Sonuçları <span className="text-slate-400">({results.totalElements})</span>
                </h2>
                <div className="flex flex-wrap items-center gap-2">
                  <TextInput
                    placeholder="Ad, sınav veya tam TC no ara"
                    // TC artik veritabaninda parmak izi olarak duruyor ve parmak
                    // izinin parcasi aranamiyor; bu yuzden TC ile arama 11 hanenin
                    // tamamini ister. Ad ve sinav adinda kismi arama eskisi gibi.
                    description="Ad ve sınavda parça arama yapılır; TC ile aramak için 11 hanenin tamamı girilmeli."
                    value={search}
                    onChange={(e) => setSearch(e.currentTarget.value)}
                    size="sm"
                    className="w-full sm:w-72"
                  />
                  <Button variant="default" size="sm" onClick={() => setImportOpen(true)}>
                    Excel Yükle
                  </Button>
                  <Button
                    size="sm"
                    disabled={allExams.length === 0}
                    onClick={() => setResultModal({ open: true, result: null })}
                  >
                    Yeni Sonuç
                  </Button>
                </div>
              </div>

              <div className="overflow-x-auto rounded-xl bg-white ring-1 ring-slate-200">
                <Table striped highlightOnHover verticalSpacing="sm" miw={720}>
                  <Table.Thead>
                    <Table.Tr>
                      <Table.Th>Aday</Table.Th>
                      <Table.Th>TC No</Table.Th>
                      <Table.Th>Sınav</Table.Th>
                      <Table.Th>Durum</Table.Th>
                      <Table.Th w={90}>İşlem</Table.Th>
                    </Table.Tr>
                  </Table.Thead>
                  <Table.Tbody>
                    {results.content.length === 0 && (
                      <Table.Tr>
                        <Table.Td colSpan={5} className="text-center text-slate-500">
                          {appliedSearch ? 'Aramaya uygun sonuç yok' : 'Kayıtlı sonuç yok'}
                        </Table.Td>
                      </Table.Tr>
                    )}
                    {results.content.map((result) => (
                      <Table.Tr key={result.id}>
                        <Table.Td className="font-medium text-slate-800">
                          {result.candidateFullName}
                        </Table.Td>
                        <Table.Td>
                          <TcNoCell
                            resultId={result.id}
                            maskedTcNo={result.candidateTcNo}
                            candidateFullName={result.candidateFullName}
                          />
                        </Table.Td>
                        <Table.Td className="text-slate-600">{result.examName}</Table.Td>
                        <Table.Td>
                          <ResultStatusBadge status={result.status} size="sm" />
                        </Table.Td>
                        <Table.Td>
                          <div className="flex gap-1">
                            <Tooltip label="Düzenle" withArrow>
                              <ActionIcon
                                variant="subtle"
                                color="gray"
                                aria-label={`${result.candidateFullName} sonucunu düzenle`}
                                onClick={() => setResultModal({ open: true, result })}
                              >
                                <EditIcon />
                              </ActionIcon>
                            </Tooltip>
                            <Tooltip label="Sil" withArrow>
                              <ActionIcon
                                variant="subtle"
                                color="red"
                                aria-label={`${result.candidateFullName} sonucunu sil`}
                                onClick={() =>
                                  setDeleteTarget({
                                    type: 'result',
                                    item: result,
                                    label: `${result.candidateFullName} — ${result.examName}`,
                                  })
                                }
                              >
                                <DeleteIcon />
                              </ActionIcon>
                            </Tooltip>
                          </div>
                        </Table.Td>
                      </Table.Tr>
                    ))}
                  </Table.Tbody>
                </Table>
              </div>

              <TablePagination
                page={results.page}
                size={results.size}
                totalElements={results.totalElements}
                totalPages={results.totalPages}
                onChange={setResultPaging}
              />
            </section>
          </div>
        )}
      </main>

      <ExamFormModal
        opened={examModal.open}
        exam={examModal.exam}
        onClose={() => setExamModal({ open: false, exam: null })}
        onSaved={() => load()}
      />

      <ExamResultFormModal
        opened={resultModal.open}
        result={resultModal.result}
        exams={allExams}
        onClose={() => setResultModal({ open: false, result: null })}
        onSaved={() => load()}
      />

      <ExcelImportModal
        opened={importOpen}
        onClose={() => setImportOpen(false)}
        onImported={() => load()}
      />

      <ConfirmDeleteModal
        opened={deleteTarget !== null}
        title={deleteTarget?.type === 'exam' ? 'Sınavı Sil' : 'Sonucu Sil'}
        itemLabel={deleteTarget?.label ?? ''}
        onConfirm={handleDelete}
        onClose={() => setDeleteTarget(null)}
      />
    </div>
  )
}
