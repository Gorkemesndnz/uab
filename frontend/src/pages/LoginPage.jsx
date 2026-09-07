import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Alert, Button, PasswordInput, TextInput } from '@mantine/core'
import { useForm } from '@mantine/form'
import { useAuth } from '../auth/useAuth'
import { errorMessage } from '../api/client'
import logo from '../assets/logo'

export default function LoginPage() {
  const navigate = useNavigate()
  const { login } = useAuth()
  const [submitting, setSubmitting] = useState(false)
  const [serverError, setServerError] = useState(null)

  const form = useForm({
    initialValues: { tcNo: '', password: '' },
    validate: {
      tcNo: (value) => {
        if (!value.trim()) return 'TC kimlik numarası boş olamaz'
        if (!/^\d{11}$/.test(value)) return 'TC kimlik numarası 11 haneli olmalıdır'
        return null
      },
      password: (value) => (value ? null : 'Şifre boş olamaz'),
    },
  })

  const handleSubmit = async (values) => {
    setServerError(null)
    setSubmitting(true)
    try {
      const session = await login(values.tcNo.trim(), values.password)
      // Rol ayrımı: admin ve aday farklı panellere düşer.
      navigate(session.isAdmin ? '/admin' : '/sonuclarim', { replace: true })
    } catch (error) {
      setServerError(errorMessage(error, 'Giriş yapılamadı'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className="flex min-h-full items-center justify-center bg-slate-100 px-4 py-10">
      <div className="w-full max-w-sm">
        <div className="rounded-2xl bg-white p-8 shadow-sm ring-1 ring-slate-200">
          <div className="flex flex-col items-center">
            <img
              src={logo}
              alt="T.C. Ulaştırma ve Altyapı Bakanlığı"
              className="h-24 w-24"
            />
            <h1 className="mt-4 text-center text-base font-semibold text-slate-800">
              Sınav Sonuç Görüntüleme Sistemi
            </h1>
            <p className="mt-1 text-center text-sm text-slate-500">
              Devam etmek için giriş yapın
            </p>
          </div>

          <form onSubmit={form.onSubmit(handleSubmit)} className="mt-8 flex flex-col gap-4">
            <TextInput
              label="TC Kimlik No"
              placeholder="11 haneli TC kimlik numaranız"
              inputMode="numeric"
              maxLength={11}
              autoComplete="username"
              size="md"
              {...form.getInputProps('tcNo')}
              onChange={(event) => {
                // Rakam dışındaki her şeyi engelle -- backend zaten \d{11} bekliyor.
                const digitsOnly = event.currentTarget.value.replace(/\D/g, '')
                form.setFieldValue('tcNo', digitsOnly)
              }}
            />

            <PasswordInput
              label="Şifre"
              placeholder="Şifreniz"
              autoComplete="current-password"
              size="md"
              {...form.getInputProps('password')}
            />

            {serverError && (
              <Alert color="red" variant="light" radius="md" title="Giriş başarısız">
                {serverError}
              </Alert>
            )}

            <Button
              type="submit"
              size="md"
              loading={submitting}
              className="mt-2"
              color="uabRed"
            >
              Giriş Yap
            </Button>
          </form>
        </div>

        <p className="mt-6 text-center text-xs text-slate-400">
          T.C. Ulaştırma ve Altyapı Bakanlığı
        </p>
      </div>
    </main>
  )
}
