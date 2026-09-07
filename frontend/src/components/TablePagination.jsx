import { Group, Pagination, Select, Text } from '@mantine/core'

/**
 * Tablo altı sayfalama çubuğu.
 * Backend 0 tabanlı sayfa numarası kullanıyor, Mantine Pagination ise 1 tabanlı;
 * dönüşüm burada yapılıyor ki sayfalar bu ayrıntıyla uğraşmasın.
 */
export default function TablePagination({ page, size, totalElements, totalPages, onChange }) {
  if (totalElements === 0) return null

  const firstRow = page * size + 1
  const lastRow = Math.min((page + 1) * size, totalElements)

  return (
    <Group justify="space-between" className="mt-3 flex-wrap gap-3">
      <Text size="sm" c="dimmed">
        {totalElements} kayıttan {firstRow}-{lastRow} arası gösteriliyor
      </Text>

      <Group gap="sm">
        <Select
          size="xs"
          w={110}
          aria-label="Sayfa başına kayıt"
          data={[
            { value: '10', label: '10 / sayfa' },
            { value: '20', label: '20 / sayfa' },
            { value: '50', label: '50 / sayfa' },
            { value: '100', label: '100 / sayfa' },
          ]}
          value={String(size)}
          allowDeselect={false}
          // Boyut değişince ilk sayfaya dönülür: 5. sayfadayken boyut büyürse
          // o sayfa artık var olmayabilir.
          onChange={(value) => onChange({ page: 0, size: Number(value) })}
        />

        {totalPages > 1 && (
          <Pagination
            size="sm"
            total={totalPages}
            value={page + 1}
            onChange={(value) => onChange({ page: value - 1, size })}
            withEdges
          />
        )}
      </Group>
    </Group>
  )
}
