# ADR-0010: Katman Testlerine Ek Olarak Ayrı Edge-Case Test Paketi

**Status:** Accepted
**Date:** 2026-08-26
**Faz:** Faz 8 (Testler)

## Context

Standart yaklaşım her controller/service için "happy path" testleri yazmaktır
("bir istek at, 200 dön"). Ancak proje hedefi sadece "çalışıyor mu" değil,
hataları bilinçli olarak ortaya çıkarmak — yani "bu fonksiyon nasıl bozulur"
sorusuyla test yazmak.

## Decision

Test paketi iki eksende organize edilir:
1. **Katman bazlı unit/integration testler** (`unit/`, `integration/`) —
   happy path + temel negative path içerir, standart TDD pratiği.
2. **Ayrı `edgecases/` paketi** — katmandan bağımsız, senaryo odaklı: auth/
   authorization kırılma noktaları, iş kuralı ihlalleri, Excel import
   bozulmaları, sistem/route seviyesi hatalar. Bkz.
   `docs/08-TEST-STRATEGY.md` §3 (detaylı senaryo kataloğu).

İntegration testlerde H2 yerine **Testcontainers ile gerçek PostgreSQL**
kullanılır — unique constraint, enum mapping gibi production davranışını
doğru test etmek için.

## Alternatives Considered

| Alternatif | Neden seçilmedi |
|---|---|
| Sadece katman bazlı testler (controller/service/repository), ayrı edge-case paketi olmadan | Edge-case'ler katman testlerinin içine dağılınca gözden kaçma riski yüksek; "bu fonksiyon ne yapar" sorusuyla yazılan testler genelde happy-path'e odaklanma eğiliminde olur, kırılma noktaları unutulur |
| Sadece BDD tarzı (Given-When-Then) senaryo testleri, katman testleri olmadan | Katman izolasyonunun (örn. service'i mock repository ile test etmek) öğretici değeri kaybolur; BDD tek başına yeterli granülerlikte hata yakalamaz |
| H2 in-memory DB ile integration test | Hızlı ama PostgreSQL'e özgü davranışları (constraint hata mesajları, enum/text mapping) doğru simüle etmez; production'da görülmeyen sahte "geçti" sonuçlar riski var |

## Consequences

- **Olumlu:** Edge-case kataloğu (`docs/08-TEST-STRATEGY.md` §3) somut,
  kontrol edilebilir bir checklist sağlıyor — "her custom exception en az bir
  testte fırlatılmış olmalı" kuralı net bir tamamlanma kriteri.
- **Olumsuz / trade-off:** Testcontainers, testlerin çalışması için Docker'ın
  ayakta olmasını gerektirir (CI/lokal ortamda ekstra bağımlılık); test
  süresi H2'ye göre biraz daha uzun.
- **İleride gözden geçirilecek durum:** Test süresi proje büyüdükçe
  sorun olursa, unit testlerin çoğunluğu mock'lu kalıp sadece kritik
  integration testler Testcontainers kullanacak şekilde ayrım netleştirilebilir.
