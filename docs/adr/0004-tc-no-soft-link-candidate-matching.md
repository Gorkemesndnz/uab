# ADR-0004: TC Kimlik No ile Soft-Link Aday Eşleştirmesi (FK Değil)

**Status:** Accepted
**Date:** 2026-08-26
**Faz:** Faz 1 (Domain)

## Context

Aday, sınav sonucunu görüntüleyebilmek için bir şekilde `ExamResultRepository` kaydıyla
eşleşmeli. Ancak admin bir sonucu, ilgili aday henüz sisteme kayıt olmadan da
girebilir (örn. sınav bitti, sonuçlar Excel ile toplu yüklendi ama aday daha
hesap açmadı) — kayıt sırası garanti değil.

## Decision

`ExamResult.candidateTcNo` alanı `User` tablosuna gerçek bir JPA `@ManyToOne`
FK ilişkisi olarak değil, düz bir `String` kolon (soft-link) olarak tutulur.
Aday login olduğunda, servis katmanında `ExamResult.candidateTcNo ==
User.tcNo` eşleşmesiyle sorgu yapılır. Bkz. `docs/01-DOMAIN-MODEL.md` §2.3.

## Alternatives Considered

| Alternatif | Neden seçilmedi |
|---|---|
| `ExamResult.candidate` → `User` üzerine zorunlu `@ManyToOne` FK | Admin, henüz kayıt olmamış bir adayın sonucunu giremez hale gelir — gerçek kullanım senaryosuyla (Excel toplu yükleme, sonuç önce hazır olur) çelişir |
| FK nullable yapıp aday kayıt olunca sonradan bağlamak (reconciliation job) | Ekstra bir arka plan işi/job gerektirir, bu projenin kapsamı için gereksiz karmaşıklık; sorgu zamanında eşleştirme aynı sonucu daha basit verir |

## Consequences

- **Olumlu:** Admin, aday kayıt sırasından bağımsız olarak sonuç girebilir/
  Excel yükleyebilir; aday sisteme kayıt olduğu an geçmiş sonuçlarını otomatik
  görür (ekstra "bağlama" adımı gerekmez).
- **Olumsuz / trade-off:** Veritabanı seviyesinde referential integrity yok —
  `candidateTcNo` yanlış yazılırsa (typo) veritabanı bunu yakalamaz, uygulama
  validasyonuna (`@Pattern` regex + admin formundaki kontrol) güvenilir.
  Ayrıca bir adayın TC'si değişirse (gerçek hayatta neredeyse hiç olmaz ama
  teorik olarak) geçmiş kayıtlarla bağlantı kopar.
- **İleride gözden geçirilecek durum:** İlerde veri bütünlüğü önemli
  olursa, kayıt sırasında (`UserRegisteredEvent`) o TC no'ya ait bekleyen
  `ExamResultRepository` kayıtlarını bulup doğrulayan bir job eklenebilir.
