# ADR-0002: Katman Bazlı Paket Yapısı (Layered, Feature-Based Değil)

**Status:** Accepted
**Date:** 2026-08-26
**Faz:** Faz 0

## Context

Spring Boot projelerinde iki yaygın paketleme stratejisi var: katman bazlı
(`controller/`, `service/`, `entity/`, `dto/` ...) ve domain/feature bazlı
(`exam/` içinde `ExamController`, `ExamService`, `ExamEntity` birlikte).
Projenin asıl amacı Spring Boot'un katmanlarını (Controller → Service →
Repository, DTO ↔ Entity ayrımı) net şekilde öğrenmek.

## Decision

Katman bazlı paket yapısı kullanılacak: `controller/`, `dto/{request,response}/`,
`entity/`, `repository/`, `service/{impl}/`, `mapper/`, `security/`,
`exception/`, `event/`, `audit/`, `excel/`. Bkz. `docs/00-ARCHITECTURE.md` §3.

> **Gerçekleşen (not, 2026-09-21):** Katman bazlı yapı korundu; alt klasörlerin
> bir kısmı açılmadı (`service/impl/`, `mapper/`, `dto/request|response/`,
> `event/`). Her birinin gerekçesi
> [00-ARCHITECTURE.md](../00-ARCHITECTURE.md#3-klasör-yapısı) içindeki "plandan
> sapmalar" tablosunda.

## Alternatives Considered

| Alternatif | Neden seçilmedi |
|---|---|
| Feature/domain bazlı (`exam/`, `user/`, `audit/` her biri kendi controller+service+entity'siyle) | Büyük/uzun ömürlü projelerde daha sürdürülebilir, ama küçük öğrenme projesinde katmanlar arası sınırı (DTO'nun neden entity olmadığı, Controller'ın neden Repository'yi doğrudan çağırmaması gerektiği) görsel olarak bulanıklaştırır |
| Hexagonal / Clean Architecture (ports & adapters) | Öğrenme hedefiyle orantısız karmaşıklık; proje boyutu bunu gerektirmiyor |

## Consequences

- **Olumlu:** Her katmanın sorumluluğu klasör seviyesinde net görülür; Spring'in
  standart öğretim materyallerindeki yapıyla birebir örtüşüyor, dışarıdan
  kaynak/örnek bulmak kolay.
- **Olumsuz / trade-off:** Proje büyürse (örn. 10+ entity) tek bir `service/`
  klasöründe çok fazla dosya birikir; bu projede kapsam sınırlı olduğu için
  risk düşük kabul edildi.
- **İleride gözden geçirilecek durum:** Proje ciddi şekilde büyürse feature
  bazlı yapıya geçiş ayrı bir ADR ile değerlendirilebilir.
