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

/** Uzeri cizili goz: acik TC'yi tekrar gizlemek icin. */
function EyeOffIcon() {
  return (
    <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
      <path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24" />
      <line x1="1" y1="1" x2="23" y2="23" />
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
 * ACILAN NUMARA GERI KAPATILABILIR. Onceden kapatilamiyordu: acilan TC
 * sayfa yenilenene kadar ekranda kaliyordu ve kullanicinin onu gizlemek
 * icin yapabilecegi hicbir sey yoktu. Bu, "omuz ustunden bakma"ya karsi
 * korunmayi amaclayan tasarimin kendi amacini bozuyordu -- bir kere
 * bakilan numara, isi bitince de ekranda duruyordu.
 *
 * Kapatmak yeni bir istek ATMAZ, sadece ekrandan kaldirir; tekrar acmak
 * yeni bir istek atar ve denetim kaydina yeniden dusur. Bu dogru olan:
 * kayit "numaraya kac kez bakildi" sorusunu cevaplamali.
 *
 * Acilan numara bilincli olarak SAKLANMIYOR: sayfa yenilendiginde ya da
 * liste degistiginde tekrar maskeli hale doner.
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

  /** Ekrandan kaldirir. Sunucuya gitmez -- gosterilen sey zaten elimizde. */
  const hide = () => {
    setOpenTcNo(null)
    setError(null)
  }

  const acik = openTcNo !== null

  return (
    <div className="flex items-center gap-1">
      {acik ? (
        <span
          className="font-medium tabular-nums text-slate-800"
          title="Bu görüntüleme denetim kaydına yazıldı"
        >
          {openTcNo}
        </span>
      ) : (
        <span className="tabular-nums text-slate-600">{maskedTcNo}</span>
      )}

      <Tooltip
        label={acik ? 'TC no\'yu gizle' : 'TC no\'yu göster (denetim kaydına yazılır)'}
        withArrow
      >
        <ActionIcon
          variant="subtle"
          color="gray"
          size="sm"
          loading={loading}
          aria-label={
            acik
              ? `${candidateFullName} TC no'sunu gizle`
              : `${candidateFullName} TC no'sunu göster`
          }
          onClick={acik ? hide : reveal}
        >
          {acik ? <EyeOffIcon /> : <EyeIcon />}
        </ActionIcon>
      </Tooltip>

      {error && <span className="text-xs text-red-600">{error}</span>}
    </div>
  )
}
