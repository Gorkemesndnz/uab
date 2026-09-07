# ADR-0003: Tek User Entity, Role Enum ile ADMIN/CANDIDATE Ayrımı

**Status:** Accepted (kısmen güncellendi, bkz. [ADR-0011](0011-tc-no-only-login-no-registration.md))
**Date:** 2026-08-26
**Faz:** Faz 1 (Domain)

> **Not (2026-08-26):** Bu ADR'de aşağıda listelenen `username` alanı
> [ADR-0011](0011-tc-no-only-login-no-registration.md) kararıyla kaldırıldı —
> TC no tek kimlik/login alanı oldu. Tek entity + role enum kararının kendisi
> hâlâ geçerli, sadece alan seti değişti.

## Context

Platformda iki rol var: sınav sonucu görüntüleyen aday (CANDIDATE) ve sonuçları
yöneten yetkili (ADMIN). Bu iki rolün ayrı entity'ler mi yoksa tek entity mi
olacağı, hem veri modelini hem Spring Security entegrasyonunu doğrudan etkiliyor.

## Decision

Tek `User` entity'si, `Role` enum alanı (`ADMIN`, `CANDIDATE`) ile ayrılıyor.
Ortak alanlar (`tcNo`, `username`, `passwordHash`, `firstName`, `lastName`,
`active`) tüm kullanıcılarda aynı tabloda tutuluyor. Bkz. `docs/01-DOMAIN-MODEL.md` §2.1.

## Alternatives Considered

| Alternatif | Neden seçilmedi |
|---|---|
| Ayrı `Admin` ve `Candidate` entity/tablo | Alanların çoğu (username, şifre, ad-soyad) ortak; ayrı tablo `UserDetailsService` implementasyonunu iki farklı repository'yi birleştirmeye zorlar, Spring Security ile entegrasyon gereksiz karmaşıklaşır |
| Tek `User` + ayrı `AdminProfile`/`CandidateProfile` (joined table inheritance) | Şu an admin ve aday için rol dışında farklılaşan alan yok; JPA inheritance stratejisi (SINGLE_TABLE/JOINED) öğrenme değeri katsa da bu projenin kapsamını aşan bir karmaşıklık |

## Consequences

- **Olumlu:** `UserDetailsServiceImpl` tek repository üzerinden çalışır;
  `@PreAuthorize("hasRole('ADMIN')")` gibi standart Spring Security örnekleri
  doğrudan uygulanabilir; kayıt/login akışı tek bir path.
- **Olumsuz / trade-off:** İleride admin'e özgü alanlar (örn. yetki
  departmanı) eklenmek istenirse `User` tablosu admin'e özgü nullable
  kolonlarla şişebilir.
- **İleride gözden geçirilecek durum:** Admin'e özgü alan sayısı artarsa
  `AdminProfile` gibi 1-1 ilişkili ayrı bir tabloya taşınabilir (ayrı ADR ile).
