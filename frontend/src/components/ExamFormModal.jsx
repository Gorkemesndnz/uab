import { useEffect, useState } from 'react'
import { Alert, Button, Modal, Select, TextInput } from '@mantine/core'
import { useForm } from '@mantine/form'
import { createExam, updateExam } from '../api/endpoints'
import { errorMessage } from '../api/client'
import { useKucukEkran } from '../hooks/useKucukEkran'

/**
 * Sınav oluşturma/düzenleme formu.
 * `exam` verilirse düzenleme, verilmezse yeni kayıt modunda çalışır.
 */
export default function ExamFormModal({ opened, exam, onClose, onSaved }) {
  const isEdit = Boolean(exam)
  const kucukEkran = useKucukEkran()
  const [submitting, setSubmitting] = useState(false)
  const [serverError, setServerError] = useState(null)

  const form = useForm({
    initialValues: { examName: '', examCode: '', examDate: '', status: 'ACTIVE' },
    validate: {
      examName: (v) =>
        !v.trim() ? 'Sınav adı boş olamaz' : v.length > 255 ? 'En fazla 255 karakter' : null,
      examCode: (v) =>
        !v.trim() ? 'Sınav kodu boş olamaz' : v.length > 50 ? 'En fazla 50 karakter' : null,
      examDate: (v) => (v ? null : 'Sınav tarihi boş olamaz'),
    },
  })

  // Modal her açıldığında formu ilgili kayda göre doldur/sıfırla.
  useEffect(() => {
    if (!opened) return
    setServerError(null)
    form.setValues(
      exam
        ? {
            examName: exam.examName ?? '',
            examCode: exam.examCode ?? '',
            examDate: exam.examDate ?? '',
            status: exam.status ?? 'ACTIVE',
          }
        : { examName: '', examCode: '', examDate: '', status: 'ACTIVE' },
    )
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [opened, exam])

  const handleSubmit = async (values) => {
    setServerError(null)
    setSubmitting(true)
    try {
      // Backend LocalDate beklediği için tarih "YYYY-MM-DD" gönderilir.
      const payload = {
        examName: values.examName.trim(),
        examCode: values.examCode.trim(),
        examDate: values.examDate,
        status: values.status,
      }
      const saved = isEdit ? await updateExam(exam.id, payload) : await createExam(payload)
      onSaved(saved, isEdit)
      onClose()
    } catch (err) {
      setServerError(errorMessage(err, 'Sınav kaydedilemedi'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <Modal
      opened={opened}
      onClose={onClose}
      title={isEdit ? 'Sınavı Düzenle' : 'Yeni Sınav'}
      centered
      radius="md"
      fullScreen={kucukEkran}
    >
      <form onSubmit={form.onSubmit(handleSubmit)} className="flex flex-col gap-4">
        <TextInput
          label="Sınav Adı"
          placeholder="Örn. Yurt İçi Eşya Taşımacılığı (K1) Sınavı"
          withAsterisk
          {...form.getInputProps('examName')}
        />
        <TextInput
          label="Sınav Kodu"
          placeholder="Örn. K1-2026-01"
          description="Her sınav için benzersiz olmalı"
          withAsterisk
          {...form.getInputProps('examCode')}
        />
        <TextInput
          label="Sınav Tarihi"
          type="date"
          withAsterisk
          {...form.getInputProps('examDate')}
        />
        <Select
          label="Durum"
          data={[
            { value: 'ACTIVE', label: 'Aktif' },
            { value: 'PASSIVE', label: 'Pasif' },
          ]}
          allowDeselect={false}
          {...form.getInputProps('status')}
        />

        {serverError && (
          <Alert color="red" variant="light" radius="md">
            {serverError}
          </Alert>
        )}

        <div className="mt-2 flex justify-end gap-2">
          <Button variant="default" onClick={onClose} disabled={submitting}>
            Vazgeç
          </Button>
          <Button type="submit" loading={submitting}>
            {isEdit ? 'Kaydet' : 'Oluştur'}
          </Button>
        </div>
      </form>
    </Modal>
  )
}
