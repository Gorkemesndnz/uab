# ADR-0006: Merkezi Exception Handling (@RestControllerAdvice + Custom Hiyerarşi)

**Status:** Accepted
**Date:** 2026-08-26
**Faz:** Faz 2 (Exception ve Loglama Altyapısı)

## Context

Kullanıcıya anlaşılır, tutarlı hata mesajları göstermek; sistem detaylarını
(stack trace, SQL hatası) sızdırmamak; her hatayı zaman damgasıyla loglamak
proje gereksinimi. Her controller'da tekrar tekrar try-catch yazmak hem
tutarsızlığa hem kod tekrarına yol açar.

## Decision

Tek bir `@RestControllerAdvice` (`GlobalExceptionHandler`) tüm exception'ları
merkezi yakalar. Custom exception hiyerarşisi (`ApplicationException` base +
`ResourceNotFoundException`, `DuplicateResourceException`,
`InvalidRequestException`, `ExcelProcessingException`,
`AuthenticationFailedException`, `UnauthorizedActionException`) her biri sabit
bir HTTP status ve `errorCode` taşır. Tüm hatalar standart `ErrorResponse`
formatında döner (timestamp, status, errorCode, message, path, fieldErrors).
Bkz. `docs/04-EXCEPTION-HANDLING.md`.

> **Gerçekleşen (not, 2026-09-21):** Kararın özü — tek `@RestControllerAdvice`,
> custom exception'lar, standart `ErrorResponse` — uygulandı. İki ayrıntı
> değişti: soyut `ApplicationException` tabanı yazılmadı (exception'lar
> doğrudan `RuntimeException`'dan türüyor) ve `errorCode` / `fieldErrors`
> alanları kullanılmadı. Gerekçeleriyle birlikte güncel liste
> [04-EXCEPTION-HANDLING.md](../04-EXCEPTION-HANDLING.md)'de.

## Alternatives Considered

| Alternatif | Neden seçilmedi |
|---|---|
| Her controller'da try-catch + manuel `ResponseEntity` | Kod tekrarı, tutarsız hata formatı riski (bir controller 404 için farklı JSON şekli dönebilir) |
| Sadece Spring'in default exception handling'i (whitelabel error page) | HTML/JSON tutarsızlığı, API tüketen frontend için öngörülemez; hata kodları (errorCode) gibi frontend'in davranış değiştirebileceği bir mekanizma sunmaz |
| Problem Details (RFC 7807, Spring 6+ built-in `ProblemDetail`) | Daha standart bir format ama proje kapsamında öğretici açıdan custom `ErrorResponse` + custom exception hiyerarşisi kurgusu daha fazla Spring mekanizması (exception hierarchy design, `@ExceptionHandler` sırası) gösteriyor; ileride `ProblemDetail`'e geçiş ayrı bir öğrenme adımı olarak bırakıldı |

## Consequences

- **Olumlu:** Tüm hata response'ları tek formatta; yeni bir exception türü
  eklemek tek bir yerde (`GlobalExceptionHandler`) yeni bir `@ExceptionHandler`
  metodu eklemek kadar basit; 4xx/5xx log seviyesi ayrımı merkezi yönetiliyor.
- **Olumsuz / trade-off:** Exception hiyerarşisi büyüdükçe
  `GlobalExceptionHandler` dosyası da büyür; belli bir noktadan sonra
  gruplama (örn. ayrı `SecurityExceptionHandler`) gerekebilir.
- **İleride gözden geçirilecek durum:** RFC 7807 `ProblemDetail`'e geçiş,
  Spring'in modern standardını öğrenmek için ayrı bir faz/ADR olabilir.
