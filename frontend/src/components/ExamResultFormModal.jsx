import { useEffect, useState } from 'react'
import { Alert, Button, Modal, Select, Textarea, TextInput } from '@mantine/core'
import { useForm } from '@mantine/form'
import { createExamResult, updateExamResult } from '../api/endpoints'
import { errorMessage } from '../api/client'
import { useKucukEkran } from '../hooks/useKucukEkran'

const STATUS_OPTIONS = [
  { value: 'PENDING', label: 'Değerlendiriliyor' },
  { value: 'APPROVED', label: 'Başarılı' },
  { value: 'REJECTED', label: 'Başarısız' },
]

/**
 * Sonuç oluşturma/düzenleme formu.
 *
 * Not: Backend'in update endpoint'i sınavı ve TC no'yu değiştirmez -- sadece
 * ad, durum ve açıklamayı günceller. Bu yüzden düzenleme modunda o iki alan
 * salt okunur gösterilir.
 */
export default function ExamResultFormModal({ opened, result, exams, onClose, onSaved }) {
  const isEdit = Boolean(result)
  const kucukEkran = useKucukEkran()
  const [submitting, setSubmitting] = useState(false)
  const [serverError, setServerError] = useState(null)

  const form = useForm({
    initialValues: {
      examId: '',
      candidateTcNo: '',
      candidateFullName: '',
      status: 'PENDING',
      explanation: '',
    },
    validate: {
      examId: (v) => (isEdit || v ? null : 'Sınav seçilmeli'),
      candidateTcNo: (v) => {
        if (isEdit) return null
        if (!v.trim()) return 'TC no boş olamaz'
        if (!/^\d{11}$/.test(v)) return 'TC no 11 haneli ve sadece rakam olmalı'
        return null
      },
      candidateFullName: (v) =>
        !v.trim() ? 'Aday adı boş olamaz' : v.length > 200 ? 'En fazla 200 karakter' : null,
    },
  })

  useEffect(() => {
    if (!opened) return
    setServerError(null)
    form.setValues(
      result
        ? {
            examId: result.examId ?? '',
            candidateTcNo: result.candidateTcNo ?? '',
            candidateFullName: result.candidateFullName ?? '',
            status: result.status ?? 'PENDING',
            explanation: result.explanation ?? '',
          }
        : {
            examId: '',
            candidateTcNo: '',
            candidateFullName: '',
            status: 'PENDING',
            explanation: '',
          },
    )
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [opened, result])

  const handleSubmit = async (values) => {
    setServerError(null)
    setSubmitting(true)
    try {
      const payload = isEdit
        ? {
            candidateFullName: values.candidateFullName.trim(),
            status: values.status,
            explanation: values.explanation.trim() || null,
          }
        : {
            examId: values.examId,
            candidateTcNo: values.candidateTcNo.trim(),
            candidateFullName: values.candidateFullName.trim(),
            status: values.status,
            explanation: values.explanation.trim() || null,
          }

      const saved = isEdit
        ? await updateExamResult(result.id, payload)
        : await createExamResult(payload)
      onSaved(saved, isEdit)
      onClose()
    } catch (err) {
      setServerError(errorMessage(err, 'Sonuç kaydedilemedi'))
    } finally {
      setSubmitting(false)
    }
  }

  const examOptions = exams.map((e) => ({
    value: e.id,
    label: `${e.examName} (${e.examCode})`,
  }))

  return (
    <Modal
      opened={opened}
      onClose={onClose}
      title={isEdit ? 'Sonucu Düzenle' : 'Yeni Sonuç'}
      centered
      radius="md"
      fullScreen={kucukEkran}
    >
      <form onSubmit={form.onSubmit(handleSubmit)} className="flex flex-col gap-4">
        {isEdit ? (
          <TextInput label="Sınav" value={result.examName ?? ''} readOnly disabled />
        ) : (
          <Select
            label="Sınav"
            placeholder="Sınav seçin"
            data={examOptions}
            searchable
            withAsterisk
            {...form.getInputProps('examId')}
          />
        )}

        <TextInput
          label="Aday TC No"
          placeholder="11 haneli TC kimlik no"
          // Duzenlemede TC degistirilemiyor ve maskeli geliyor (*********01).
          // Aciklama olmadan bu, bozuk veri gibi gorunurdu.
          description={isEdit ? 'TC no maskeli gösterilir ve değiştirilemez.' : undefined}
          inputMode="numeric"
          maxLength={11}
          withAsterisk={!isEdit}
          readOnly={isEdit}
          disabled={isEdit}
          {...form.getInputProps('candidateTcNo')}
          onChange={(event) => {
            if (isEdit) return
            form.setFieldValue('candidateTcNo', event.currentTarget.value.replace(/\D/g, ''))
          }}
        />

        <TextInput
          label="Aday Adı Soyadı"
          placeholder="Örn. Ahmet Yılmaz"
          withAsterisk
          {...form.getInputProps('candidateFullName')}
        />

        <Select
          label="Durum"
          data={STATUS_OPTIONS}
          allowDeselect={false}
          {...form.getInputProps('status')}
        />

        <Textarea
          label="Açıklama"
          placeholder="Adaya gösterilecek açıklama (isteğe bağlı)"
          autosize
          minRows={2}
          maxRows={5}
          {...form.getInputProps('explanation')}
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
