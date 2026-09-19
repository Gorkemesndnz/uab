import { useEffect, useState } from 'react'
import { Alert, Button, Loader } from '@mantine/core'
import AppHeader from '../components/AppHeader'
import ResultStatusBadge from '../components/ResultStatusBadge'
import { fetchMyResults } from '../api/endpoints'
import { errorMessage } from '../api/client'
import { formatDate } from '../utils/format'

/**
 * Rozetin zaten soyledigi seyi tekrarlayan aciklamalari gizler.
 * Ornek: durum APPROVED iken aciklama "Basarili" ise iki kez ayni bilgi
 * gosterilmis olur; kullaniciya bir sey katmayan satiri hic basmiyoruz.
 * Turkce karakter farki ("Basarili"/"Başarılı") ve bosluk/buyuk-kucuk
 * harf farklari sorun cikarmasin diye sadelestirip karsilastiriyoruz.
 */
const REDUNDANT_EXPLANATIONS = {
  APPROVED: ['basarili', 'gecti'],
  REJECTED: ['basarisiz', 'kaldi'],
  PENDING: ['degerlendiriliyor', 'beklemede'],
}

function simplify(text) {
  return text
    .toLocaleLowerCase('tr-TR')
    .replace(/ı/g, 'i')
    .replace(/ş/g, 's')
    .replace(/ğ/g, 'g')
    .replace(/ü/g, 'u')
    .replace(/ö/g, 'o')
    .replace(/ç/g, 'c')
    .replace(/[^a-z]/g, '')
}

function hasExtraExplanation(result) {
  const raw = result.explanation
  if (!raw || !raw.trim()) return false

  const normalized = simplify(raw)
  if (!normalized) return false

  const redundant = REDUNDANT_EXPLANATIONS[result.status] ?? []
  return !redundant.includes(normalized)
}

export default function CandidateResultsPage() {
  const [results, setResults] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  // "Tekrar dene" butonu icin sayac: her artisinda asagidaki effect yeniden
  // calisir. Yuklemeyi effect disinda bir fonksiyona tasiyip oradan cagirmak
  // yerine bunu tercih ettik; veri cekmenin tek bir yeri olsun istiyoruz.
  const [reloadKey, setReloadKey] = useState(0)

  // Yukleniyor durumunu effect icinde degil, butona basildigi anda
  // baslatiyoruz: ekranin degismesine sebep olan olay bu.
  const retry = () => {
    setLoading(true)
    setError(null)
    setReloadKey((k) => k + 1)
  }

  useEffect(() => {
    // Istek donmeden kullanici sayfadan cikarsa sokulmus bilesene state
    // yazmayalim: effect temizlenirken bu bayrak dusuyor.
    let active = true

    fetchMyResults()
      .then((data) => {
        if (active) setResults(data)
      })
      .catch((err) => {
        if (active) setError(errorMessage(err, 'Sonuçlar yüklenemedi'))
      })
      .finally(() => {
        if (active) setLoading(false)
      })

    return () => {
      active = false
    }
  }, [reloadKey])

  return (
    <div className="min-h-full bg-slate-100">
      <AppHeader title="Sınav Sonuçlarım" />

      <main className="mx-auto max-w-3xl px-4 py-6 sm:py-8">
        {loading && (
          <div className="flex justify-center py-16">
            <Loader color="uabRed" />
          </div>
        )}

        {!loading && error && (
          <Alert color="red" variant="light" radius="md" title="Sonuçlar yüklenemedi">
            <p>{error}</p>
            <Button variant="light" color="red" size="xs" className="mt-3" onClick={retry}>
              Tekrar dene
            </Button>
          </Alert>
        )}

        {!loading && !error && results.length === 0 && (
          <div className="rounded-xl bg-white p-8 text-center ring-1 ring-slate-200 sm:p-10">
            <p className="font-medium text-slate-700">Henüz açıklanmış bir sonucunuz yok</p>
            <p className="mt-1 text-sm text-slate-500">
              Sınav sonuçlarınız açıklandığında bu sayfada görünecek.
            </p>
          </div>
        )}

        {!loading && !error && results.length > 0 && (
          <ul className="flex flex-col gap-3">
            {results.map((result) => (
              <li
                key={result.id}
                className="rounded-xl bg-white p-4 ring-1 ring-slate-200 sm:p-5"
              >
                {/*
                  Telefonda rozet basligin USTUNE gecer, yaninda kalmaz.

                  Once yan yanaydi ve sinav adi uzun oldugu icin rozet
                  sikisiyordu: Mantine rozeti tasan metni ucnokta ile kesiyor,
                  ekranda "Başarılı" yerine "BAŞ...", "Değerlendiriliyor"
                  yerine "DEĞERLE..." yaziyordu. Adayin bu sayfaya bakma
                  sebebi tam da o kelime; kisaltilmasi kabul edilemez.

                  `flex-wrap-reverse` + rozetin `shrink-0`u birlikte sunu
                  saglıyor: yer varsa rozet eskisi gibi sagda durur, yer
                  yoksa tam haliyle bir ust satira cikar -- hicbir durumda
                  kesilmez.

                  `items-end` yazim hatasi degil: wrap-reverse, capraz eksenin
                  yonunu ters cevirdigi icin `items-start` rozeti sinav adinin
                  DIBINE hizaliyor. Genis ekranda rozetin baslikla ayni
                  hizada durmasi icin dogru deger `items-end`.
                */}
                <div className="flex flex-wrap-reverse items-end justify-between gap-x-4 gap-y-2">
                  <div className="min-w-0 flex-1 basis-56">
                    <h2 className="font-semibold text-slate-800">{result.examName}</h2>
                    <p className="mt-0.5 text-sm text-slate-500">
                      {formatDate(result.examDate)}
                    </p>
                  </div>
                  <ResultStatusBadge status={result.status} className="shrink-0" />
                </div>

                {hasExtraExplanation(result) && (
                  <p className="mt-3 border-t border-slate-100 pt-3 text-sm text-slate-600">
                    {result.explanation}
                  </p>
                )}
              </li>
            ))}
          </ul>
        )}
      </main>
    </div>
  )
}
