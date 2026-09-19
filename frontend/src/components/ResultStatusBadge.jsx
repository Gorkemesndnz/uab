import { Badge } from '@mantine/core'

/**
 * Backend'in ResultStatus enum'u: PENDING | APPROVED | REJECTED.
 * Kullanıcıya Türkçe ve renkli gösterilir.
 */
const STATUS_MAP = {
  PENDING: { label: 'Değerlendiriliyor', color: 'yellow' },
  APPROVED: { label: 'Başarılı', color: 'green' },
  REJECTED: { label: 'Başarısız', color: 'red' },
}

export default function ResultStatusBadge({ status, size = 'md', className }) {
  const meta = STATUS_MAP[status] ?? { label: status ?? 'Bilinmiyor', color: 'gray' }

  return (
    <Badge color={meta.color} variant="light" size={size} radius="sm" className={className}>
      {meta.label}
    </Badge>
  )
}
