import { useState } from 'react'
import { ActionIcon, Tooltip } from '@mantine/core'
import { revealExamResultTcNo } from '../api/endpoints'
import { errorMessage } from '../api/client'

/** Goz ikonu: ayri bir ikon paketi eklememek icin satir ici SVG. */
function EyeIcon() {
  return (
    <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
      <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8Z" />
      <circle cx="12" cy="12" r="3" />
    </svg>
  )
}

/**
 * Listede TC kimlik numarasi hucresi.
 *
 * Varsayilan olarak maskeli gorunur (*********01) -- backend zaten maskeli
 * gonderiyor, acik numara yanitta hic bulunmuyor. Yonetici tamamini gormek
 * isterse ayri bir istek atiliyor ve o istek sunucuda denetim kaydina dusuyor.
 *
 * Bu ayrimin sebebi: gunluk kullanimda (liste tarama, ad dogrulama) TC'nin
 * tamamina gerek yok. Peşinen gostermek, herkesin omzundan bakabilecegi bir
 * ekranda butun adaylarin kimlik numarasini surekli acikta birakirdi.
 *
 * Acilan numara bilincli olarak SAKLANMIYOR: sayfa yenilendiginde ya da
 * liste degistiginde tekrar maskeli hale doner. Boylece "bir kere actim,
 * ekran acik kaldi" durumu olusmuyor.
 */
export default function TcNoCell({ resultId, maskedTcNo, candidateFullName }) {
  const [openTcNo, setOpenTcNo] = useState(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)

  const reveal = async () => {
    setLoading(true)
    setError(null)
    try {
      const data = await revealExamResultTcNo(resultId)
      setOpenTcNo(data.candidateTcNo)
    } catch (err) {
      setError(errorMessage(err, 'TC no görüntülenemedi'))
    } finally {
      setLoading(false)
    }
  }

  if (openTcNo) {
    return (
      <span className="font-medium text-slate-800" title="Bu görüntüleme denetim kaydına yazıldı">
        {openTcNo}
      </span>
    )
  }

  return (
    <div className="flex items-center gap-1">
      <span className="text-slate-600">{maskedTcNo}</span>
      <Tooltip label="TC no'yu göster (denetim kaydına yazılır)" withArrow>
        <ActionIcon
          variant="subtle"
          color="gray"
          size="sm"
          loading={loading}
          aria-label={`${candidateFullName} TC no'sunu göster`}
          onClick={reveal}
        >
          <EyeIcon />
        </ActionIcon>
      </Tooltip>
      {error && <span className="text-xs text-red-600">{error}</span>}
    </div>
  )
}
