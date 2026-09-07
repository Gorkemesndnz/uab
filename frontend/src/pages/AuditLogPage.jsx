import { useCallback, useEffect, useState } from 'react'
import { Alert, Badge, Button, Loader, Select, Table, TextInput } from '@mantine/core'
import AppHeader from '../components/AppHeader'
import TablePagination from '../components/TablePagination'
import { fetchAuditLogs } from '../api/endpoints'
import { errorMessage } from '../api/client'
import { formatDateTime } from '../utils/format'

/** Eylem adlarının Türkçe karşılığı ve rengi. Bilinmeyen eylem ham hâliyle gösterilir. */
const ACTION_LABELS = {
  CREATE: { label: 'Oluşturma', color: 'green' },
  UPDATE: { label: 'Güncelleme', color: 'blue' },
  DELETE: { label: 'Silme', color: 'red' },
  LOGIN_SUCCESS: { label: 'Giriş', color: 'gray' },
  LOGIN_FAILURE: { label: 'Başarısız Giriş', color: 'orange' },
}

const ENTITY_LABELS = {
  Exam: 'Sınav',
  ExamResult: 'Sınav Sonucu',
  User: 'Kullanıcı',
}

function ActionBadge({ action }) {
  const known = ACTION_LABELS[action]
  return (
    <Badge color={known?.color ?? 'gray'} variant="light" size="sm">
      {known?.label ?? action}
    </Badge>
  )
}

export default function AuditLogPage() {
  const [data, setData] = useState({
    content: [],
    page: 0,
    size: 20,
    totalElements: 0,
    totalPages: 0,
  })
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  // Filtreler ayrı tutuluyor: her değişimde sorgu yenilenir ve ilk sayfaya dönülür.
  const [filters, setFilters] = useState({ actorUsername: '', action: '', entityType: '' })
  const [paging, setPaging] = useState({ page: 0, size: 20 })

  const load = useCallback(
    async ({ initial = false } = {}) => {
      if (!initial) setLoading(true)
      setError(null)
      try {
        const result = await fetchAuditLogs({ ...filters, ...paging })
        setData(result)
      } catch (err) {
        setError(errorMessage(err, 'Denetim kayıtları yüklenemedi'))
      } finally {
        setLoading(false)
      }
    },
    [filters, paging],
  )

  useEffect(() => {
    load({ initial: data.totalElements === 0 && loading })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [filters, paging])

  /** Filtre değişince ilk sayfaya dönülür; 5. sayfada filtreleyip boş liste görmemek için. */
  const updateFilter = (key, value) => {
    setFilters((prev) => ({ ...prev, [key]: value ?? '' }))
    setPaging((prev) => ({ ...prev, page: 0 }))
  }

  const clearFilters = () => {
    setFilters({ actorUsername: '', action: '', entityType: '' })
    setPaging({ page: 0, size: 20 })
  }

  const hasFilter = Object.values(filters).some(Boolean)

  return (
    <div className="min-h-full bg-slate-100">
      <AppHeader title="Yönetim Paneli" />

      <main className="mx-auto max-w-5xl px-4 py-8">
        <div className="mb-4">
          <h2 className="font-semibold text-slate-800">Denetim Kayıtları</h2>
          <p className="mt-1 text-sm text-slate-500">
            Sistemde yapılan her değişiklik burada iz bırakır. Kayıtlar salt okunurdur.
          </p>
        </div>

        {/* --- Filtreler --- */}
        <div className="mb-4 flex flex-wrap items-end gap-3 rounded-xl bg-white p-4 ring-1 ring-slate-200">
          <TextInput
            label="Kullanıcı"
            placeholder="TC no"
            size="sm"
            className="w-full sm:w-44"
            value={filters.actorUsername}
            onChange={(e) => updateFilter('actorUsername', e.currentTarget.value)}
          />
          <Select
            label="Eylem"
            placeholder="Tümü"
            size="sm"
            className="w-full sm:w-44"
            clearable
            data={Object.entries(ACTION_LABELS).map(([value, { label }]) => ({ value, label }))}
            value={filters.action || null}
            onChange={(value) => updateFilter('action', value)}
          />
          <Select
            label="Kayıt Türü"
            placeholder="Tümü"
            size="sm"
            className="w-full sm:w-40"
            clearable
            data={Object.entries(ENTITY_LABELS).map(([value, label]) => ({ value, label }))}
            value={filters.entityType || null}
            onChange={(value) => updateFilter('entityType', value)}
          />
          {hasFilter && (
            <Button variant="subtle" color="gray" size="sm" onClick={clearFilters}>
              Filtreleri temizle
            </Button>
          )}
        </div>

        {loading && (
          <div className="flex justify-center py-16">
            <Loader color="uabRed" />
          </div>
        )}

        {!loading && error && (
          <Alert color="red" variant="light" radius="md" title="Kayıtlar yüklenemedi">
            <p>{error}</p>
            <Button variant="light" color="red" size="xs" className="mt-3" onClick={() => load()}>
              Tekrar dene
            </Button>
          </Alert>
        )}

        {!loading && !error && (
          <>
            <div className="overflow-x-auto rounded-xl bg-white ring-1 ring-slate-200">
              <Table striped highlightOnHover verticalSpacing="sm" miw={720}>
                <Table.Thead>
                  <Table.Tr>
                    <Table.Th>Tarih</Table.Th>
                    <Table.Th>Kullanıcı</Table.Th>
                    <Table.Th>Eylem</Table.Th>
                    <Table.Th>Kayıt Türü</Table.Th>
                    <Table.Th>Kayıt No</Table.Th>
                  </Table.Tr>
                </Table.Thead>
                <Table.Tbody>
                  {data.content.length === 0 && (
                    <Table.Tr>
                      <Table.Td colSpan={5} className="text-center text-slate-500">
                        {hasFilter ? 'Filtreye uyan kayıt yok' : 'Henüz denetim kaydı yok'}
                      </Table.Td>
                    </Table.Tr>
                  )}
                  {data.content.map((log) => (
                    <Table.Tr key={log.id}>
                      <Table.Td className="whitespace-nowrap text-slate-600">
                        {formatDateTime(log.occurredAt)}
                      </Table.Td>
                      <Table.Td className="font-medium text-slate-800">
                        {log.actorUsername}
                      </Table.Td>
                      <Table.Td>
                        <ActionBadge action={log.action} />
                      </Table.Td>
                      <Table.Td className="text-slate-600">
                        {ENTITY_LABELS[log.entityType] ?? log.entityType}
                      </Table.Td>
                      <Table.Td
                        className="font-mono text-xs text-slate-400"
                        title={log.entityId ?? ''}
                      >
                        {/* UUID'nin tamami satiri sisirdigi icin ilk parcasi gosteriliyor,
                            tamami tooltip'te duruyor. */}
                        {log.entityId ? log.entityId.split('-')[0] : '—'}
                      </Table.Td>
                    </Table.Tr>
                  ))}
                </Table.Tbody>
              </Table>
            </div>

            <TablePagination
              page={data.page}
              size={data.size}
              totalElements={data.totalElements}
              totalPages={data.totalPages}
              onChange={setPaging}
            />
          </>
        )}
      </main>
    </div>
  )
}
