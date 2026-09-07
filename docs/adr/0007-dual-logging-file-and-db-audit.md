# ADR-0007: İkili Loglama — Dosya (Logback) + DB Audit Tablosu

**Status:** Accepted
**Date:** 2026-08-26
**Faz:** Faz 2 (Exception ve Loglama Altyapısı) / Faz 4 (Audit)

## Context

Proje gereksinimi: log kayıtları tutulacak ve takip edilecek, zaman damgasıyla
saklanacak. İki farklı ihtiyaç var: (1) geliştirici/operasyonun hata ayıklaması
için teknik log, (2) admin'in "kim, ne zaman, ne yaptı" sorusunu UI üzerinden
sorgulayabilmesi için kalıcı, yapılandırılmış iz kaydı.

## Decision

İki ayrı, birbirini tekrarlamayan loglama katmanı kuruluyor:
1. **SLF4J + Logback → dosya**: request/response, exception stack trace,
   genel akış logları. Rotation ile 30 gün saklanır, kalıcı değildir.
2. **AuditLog entity → PostgreSQL**: iş olayları (CRUD, login/logout, Excel
   import) için kalıcı, sorgulanabilir kayıt. Admin panelinden filtrelenebilir.

Bkz. `docs/05-LOGGING-AUDIT.md`.

## Alternatives Considered

| Alternatif | Neden seçilmedi |
|---|---|
| Sadece dosya log, audit için de aynı dosyaları kullanmak | Dosya logları rotate/silinir, admin UI'dan yapılandırılmış sorgu (örn. "bu kullanıcının son 10 işlemi") yapmak text log üzerinde pratik değil |
| Sadece DB audit, ayrı teknik log yok | Stack trace gibi büyük, yapılandırılmamış veriyi DB'ye yazmak performans ve okunabilirlik açısından kötü; teknik debug için dosya/console log daha uygun araç |
| Harici log altyapısı (ELK, Grafana Loki) | Proje kapsamı ve altyapı öğrenme hedefiyle orantısız; Docker'da sadece PostgreSQL çalıştırma kararıyla (bkz. ADR-0002 ortam kararı) çelişir |

## Consequences

- **Olumlu:** İki katmanın sorumluluğu net ayrışıyor (`docs/05-LOGGING-AUDIT.md`
  §3 karşılaştırma tablosu); admin UI, audit tablosunu sorgulayarak iş
  izlenebilirliği sağlıyor, dosya loglarına dokunmadan.
- **Olumsuz / trade-off:** İki ayrı mekanizma bakım yükü demek — audit kaydı
  eklenirken hem "bu bir AuditLog mu yoksa sadece bir log satırı mı" kararı
  her seferinde verilmeli (bkz. ADR-0008, AOP vs Event tetikleme kararı bu
  ayrımı biraz daha netleştiriyor).
- **İleride gözden geçirilecek durum:** Audit tablosu çok büyürse
  arşivleme/partitioning stratejisi ayrı bir ADR ile ele alınabilir.
