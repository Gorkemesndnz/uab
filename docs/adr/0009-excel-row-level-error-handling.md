# ADR-0009: Excel Import — Satır Bazlı Hata Yönetimi (All-or-Nothing Değil)

**Status:** Accepted
**Date:** 2026-08-26
**Faz:** Faz 7 (Excel Import)

## Context

Admin, Excel dosyasıyla toplu sınav sonucu yükleyecek (yüzlerce satır
olabilir). Bir dosyadaki tek bir satırın hatalı olması (örn. geçersiz TC no,
bilinmeyen sınav kodu) durumunda tüm dosyanın reddedilmesi mi, yoksa geçerli
satırların işlenip sadece hatalı olanların raporlanması mı gerektiği karara
bağlanmalı.

## Decision

Excel import **all-or-nothing değil, satır bazlı bağımsız işleme** ile
çalışır. Her satır kendi içinde validate edilir ve işlenir; bir satırın hatası
diğer satırları etkilemez. Response, `totalRows`/`successCount`/
`failedCount` ve satır numarası + sebep içeren `errors[]` listesi döner.
Dosyanın kendisi açılamıyorsa (bozuk format, `.xlsx` değil) hiçbir satır
işlenmez ve `ExcelProcessingException` (422) fırlatılır. Bkz.
`docs/07-EXCEL-IMPORT.md` §3.

## Alternatives Considered

| Alternatif | Neden seçilmedi |
|---|---|
| All-or-nothing (tek satır hatalıysa tüm transaction rollback) | 500 satırlık bir dosyada 1 satır hatalıysa admin'in 499 doğru satırı da elle tek tek girmesi gerekir — pratik değil, kullanıcı deneyimini ciddi bozar |
| Sessizce hatalı satırları atlamak, sadece sayıyı bildirmek | Admin hangi satırın neden başarısız olduğunu bilmeden düzeltme yapamaz; şeffaflık ilkesine aykırı |

## Consequences

- **Olumlu:** Admin, kısmi başarıyı görüp sadece hatalı satırları düzeltip
  tekrar dener — gerçek dünya toplu veri yükleme araçlarının standart
  davranışı bu şekilde.
- **Olumsuz / trade-off:** Her satır için ayrı validation + kaydetme mantığı
  (satır bazlı mini-transaction) yazmak, tek büyük `@Transactional` bloğuna
  göre daha fazla kod ve dikkat gerektirir (bkz. `docs/07-EXCEL-IMPORT.md` §4
  — `REQUIRES_NEW` benzeri satır bazlı commit).
- **İleride gözden geçirilecek durum:** Çok büyük dosyalarda (10.000+ satır)
  performans sorun olursa batch insert + toplu validation stratejisine
  geçilebilir, bu durumda satır bazlı hata raporlama mekanizması yeniden
  tasarlanmalı.
