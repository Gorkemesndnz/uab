/** Backend LocalDate'i "2026-03-14" biçiminde string döner. */
export function formatDate(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleDateString('tr-TR', {
    day: '2-digit',
    month: 'long',
    year: 'numeric',
  })
}

/**
 * Backend LocalDateTime'ı "2026-09-07T21:00:02.643726" biçiminde döner.
 * Denetim kayıtlarında saat de önemli olduğu için ayrı bir biçimleyici.
 */
export function formatDateTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleString('tr-TR', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}
