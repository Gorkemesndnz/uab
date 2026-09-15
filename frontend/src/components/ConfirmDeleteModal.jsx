import { useEffect, useState } from 'react'
import { Alert, Button, Modal } from '@mantine/core'
import { errorMessage } from '../api/client'

/**
 * Silme onayı. Silme geri alınamadığı için ne silineceği açıkça yazılır.
 */
export default function ConfirmDeleteModal({ opened, title, itemLabel, onConfirm, onClose }) {
  const [submitting, setSubmitting] = useState(false)
  const [serverError, setServerError] = useState(null)

  /*
   * Hata mesaji modal her acildiginda temizlenmeli.
   *
   * Olmazsa sunu yasiyoruz: A kaydinin silinmesi basarisiz oluyor, kirmizi
   * uyari kaliyor. Kullanici modali kapatip B kaydini silmek icin tekrar
   * aciyor -- karsisinda hala "Silme islemi basarisiz" yaziyor, oysa B icin
   * henuz hicbir sey denenmedi. Silme geri alinamayan bir islem oldugu icin
   * bu yanlis uyari kotu: kullanici ya islemi tekrar tekrar deniyor ya da
   * gercekte SILINMIS olan kaydi silinmedi saniyor.
   */
  useEffect(() => {
    if (opened) {
      setServerError(null)
    }
  }, [opened])

  const handleConfirm = async () => {
    setServerError(null)
    setSubmitting(true)
    try {
      await onConfirm()
      onClose()
    } catch (err) {
      setServerError(errorMessage(err, 'Silme işlemi başarısız'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <Modal opened={opened} onClose={onClose} title={title} centered radius="md">
      <p className="text-slate-700">
        <span className="font-medium">{itemLabel}</span> kaydını silmek istediğinize emin misiniz?
      </p>
      <p className="mt-1 text-sm text-slate-500">Bu işlem geri alınamaz.</p>

      {serverError && (
        <Alert color="red" variant="light" radius="md" className="mt-4">
          {serverError}
        </Alert>
      )}

      <div className="mt-6 flex justify-end gap-2">
        <Button variant="default" onClick={onClose} disabled={submitting}>
          Vazgeç
        </Button>
        <Button color="red" loading={submitting} onClick={handleConfirm}>
          Sil
        </Button>
      </div>
    </Modal>
  )
}
