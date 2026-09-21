# ADR-0008: Audit Tetikleme — CRUD için AOP, Security Olayları için Event

**Status:** Accepted
**Date:** 2026-08-26
**Faz:** Faz 4 (Audit ve Event Altyapısı)

## Context

`AuditLogRepository` kaydının servis katmanından tetiklenmesi gerekiyor. İki farklı
senaryo var: (1) servis metodunun kendisinin çağırdığı düzenli CRUD işlemleri
(sınav oluşturma, sonuç güncelleme), (2) servis katmanının doğrudan
tetiklemediği, Spring Security'nin kendi ürettiği olaylar (login
success/failure). Aynı mekanizmayı her ikisine de zorla uygulamak ya AOP'yi
security filter zincirine karmaşık şekilde bağlamayı ya da event sistemini
her CRUD metoduna elle eklemeyi gerektirir.

## Decision

İki farklı mekanizma, iki farklı senaryo için kullanılıyor:
- **AOP (`@Audited` annotation + `AuditAspect`)**: Servis katmanının doğrudan
  çağırdığı, tekdüze CRUD operasyonları için (`docs/05-LOGGING-AUDIT.md` §2.2).
- **Application Event (`ApplicationEventPublisher` + `@EventListener`)**:
  Servis katmanının kontrolü dışındaki olaylar (Spring Security
  `AuthenticationSuccessEvent`/`AuthenticationFailureBadCredentialsEvent`) ve
  ileride birden fazla listener'ın tepki verebileceği iş olayları
  (`ExamResultCreatedEvent`, `ExcelImportCompletedEvent`) için
  (`docs/06-EVENTS.md`).

Event listener'lar **senkron** çalışır (varsayılan `@EventListener`) —
asenkron yapılmıyor çünkü audit kaydının işlemin bir parçası olarak güvenilir
şekilde yazılması gerekiyor.

> **Gerçekleşen (not, 2026-09-21):** İki mekanizmalı ayrım uygulandı, ama event
> tarafı yalnızca Spring Security olaylarıyla sınırlı kaldı. `ExamResultCreatedEvent`
> gibi kendi event sınıflarımız yazılmadı: her birinin tek dinleyicisi denetim
> kaydı olacaktı ve `@Audited` aynı işi servis metodunun tepesinde görünür
> biçimde yapıyordu. Listener'ın gerçek adı `AuthAuditEventListener`.
> Ayrıntı: [06-EVENTS.md](../06-EVENTS.md).

## Alternatives Considered

| Alternatif | Neden seçilmedi |
|---|---|
| Sadece AOP, security event'leri de AOP ile yakalamaya çalışmak | Spring Security'nin authentication filter zinciri servis katmanının dışında çalışır; `@Audited` gibi bir annotation'ı oraya bağlamak filter/AOP karmaşıklığını gereksiz artırır, Spring'in kendi event mekanizması bu iş için zaten var |
| Sadece Event, CRUD işlemlerini de event ile tetiklemek | Her CRUD metoduna elle `eventPublisher.publishEvent(...)` satırı eklemek AOP'nin sağladığı "cross-cutting concern, kod tekrarı yok" avantajını kaybettirir |
| Audit'i tamamen asenkron (`@Async` / `@TransactionalEventListener`) yapmak | İlk sürümde asenkron event kaybı riski (uygulama çöker/exception olursa audit kaydı hiç yazılmayabilir) audit'in "güvenilir iz" amacını zedeler; basitlik ve güvenilirlik önceliklendirildi |

## Consequences

- **Olumlu:** İki farklı Spring mekanizması (AOP ve pub/sub event) ayrı ayrı,
  doğru bağlamlarında öğreniliyor ve karşılaştırılabiliyor; kod tekrarı yok.
- **Olumsuz / trade-off:** Audit tetikleme mantığı iki farklı yerde
  (`AuditAspect` ve `AuditEventListener`) yaşıyor — yeni birinin projeye
  bakıp "hangi durumda hangisini kullanmalıyım" sorusuna bu ADR'ye bakarak
  cevap bulması gerekiyor.
- **İleride gözden geçirilecek durum:** Performans ihtiyacı doğarsa
  `@TransactionalEventListener(phase = AFTER_COMMIT)` ile "sadece commit
  başarılıysa audit yaz" garantisine geçiş ayrı bir ADR olabilir
  (`docs/06-EVENTS.md` §3'te not edildi).
