import { useMediaQuery } from '@mantine/hooks'

/**
 * Ekran telefon genisliginde mi?
 *
 * Sinir Tailwind'in `sm` kirilim noktasiyla ayni (640px) -- `sm:` siniflari
 * neredeyse degisiyorsa JavaScript tarafi da orada degismeli. Iki taraf iki
 * farkli piksel kullanirsa, arada kalan genisliklerde yari duzen olusur:
 * ornegin modal tam ekran acilir ama icindeki siniflar hala genis ekran
 * varsayar.
 *
 * Ikinci parametre (false) ilk render icin: `matchMedia` yoksa (testler,
 * sunucu tarafi) genis ekran varsayiyoruz -- yani varsayilan davranis
 * degismiyor, mobil duzen yalnizca gercekten olculdugunde devreye giriyor.
 */
export function useKucukEkran() {
  return useMediaQuery('(max-width: 639px)', false)
}
