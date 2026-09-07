# Loglama ve Audit Tasarımı

İki farklı loglama katmanı olacak — amaçları farklı, karıştırılmamalı:

1. **Teknik log (Logback → dosya)**: geliştirici/operasyon için — hata ayıklama,
   istek/yanıt izleme, exception stack trace'leri.
2. **Audit log (DB → `audit_logs` tablosu)**: iş/güvenlik açısından "kim, ne
   zaman, ne yaptı" kaydı — admin panelinden sorgulanabilir, silinemez/değiştirilemez.

## 1. Teknik Loglama (SLF4J + Logback)

### 1.1 `logback-spring.xml`
- Console appender (dev profili) + RollingFileAppender (`logs/application.log`,
  günlük rotation, 30 gün saklama).
- Pattern zaman damgası zorunlu içerir:
  ```
  %d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level %logger{36} [%X{requestId}] [%X{username}] - %msg%n
  ```
- `%X{requestId}` / `%X{username}` → MDC (Mapped Diagnostic Context) ile
  bir `RequestLoggingFilter`'da set edilir, tüm log satırlarında hangi isteğe
  ait olduğu görünür.
- Ayrı bir `error.log` dosyası sadece `ERROR` seviyesini toplar (hızlı tarama için).

### 1.2 Loglama seviyeleri kullanım kuralı

| Seviye | Ne zaman |
|---|---|
| DEBUG | Geliştirme sırasında detaylı akış izleme (SQL parametreleri, method giriş/çıkış) |
| INFO | Önemli iş olayları (sınav oluşturuldu, kullanıcı login oldu, Excel import tamamlandı) |
| WARN | Beklenen ama dikkat gerektiren durumlar (4xx hatalar, geçersiz login denemesi) |
| ERROR | Beklenmeyen sistem hataları (5xx, exception stack trace) |

### 1.3 Request/Response loglama
`OncePerRequestFilter` tabanlı `RequestLoggingFilter`: her isteğin method, path,
status code, süresi (ms) INFO seviyesinde loglanır. Hassas alanlar (şifre, token)
asla loglanmaz — DTO'larda `@ToString.Exclude` / manuel maskeleme.

## 2. Audit Log (DB)

### 2.1 Neden ayrı bir tablo (dosya log yetmez)?
- Dosya logları rotate/silinebilir; audit kaydı kalıcı ve sorgulanabilir olmalı.
- Admin panelinden "bu sonucu kim, ne zaman değiştirdi" gibi sorular DB üzerinden
  filtrelenip listelenebilmeli (bkz. `02-API-CONTROLLER-DTO.md` §7).

### 2.2 Tetikleme mekanizması: AOP

```java
@Aspect
@Component
public class AuditAspect {

    @AfterReturning(pointcut = "@annotation(Audited)", returning = "result")
    public void logAudit(JoinPoint jp, Object result) {
        // action, entityType annotation'dan; entityId result'tan reflection ile
        // actor SecurityContextHolder'dan; occurredAt = LocalDateTime.now()
    }
}

@Retention(RetentionPolicy.RUNTIME)
public @interface Audited {
    AuditAction action();
    String entityType();
}
```

Service metodlarına `@Audited(action = CREATE, entityType = "Exam")` gibi
annotation eklenir — cross-cutting concern'ü öğretme amaçlı AOP kullanımı
bilinçli bir tercih (Spring'in bu özelliğini göstermek proje hedeflerinden biri).

Login/logout gibi security event'leri ise `AuthenticationSuccessEvent` /
`AuthenticationFailureBadCredentialsEvent` listener'larından tetiklenir
(bkz. `06-EVENTS.md`).

### 2.3 Zaman damgası kuralı
`AuditLog.occurredAt` **her zaman uygulama kodunda `LocalDateTime.now()` ile
açıkça set edilir** (JPA `@CreationTimestamp`'a güvenilmez) — çünkü audit
kaydının "ne zaman gerçekleştiği" iş kuralı olarak önemli, DB insert anıyla
karışmamalı (özellikle Excel toplu import gibi batch işlemlerde tek tek satırın
işlenme anı önemli olabilir).

### 2.4 Audit kaydı içeriği örneği
```json
{
  "actorUsername": "admin1",
  "action": "UPDATE",
  "entityType": "ExamResult",
  "entityId": "9c1f...",
  "detail": "status: PENDING -> APPROVED, explanation: 'X belgesini getir' eklendi",
  "occurredAt": "2026-08-26T14:40:00",
  "ipAddress": "127.0.0.1"
}
```

## 3. Log/Audit Sorumluluk Ayrımı Özeti

| | Teknik Log | Audit Log |
|---|---|---|
| Nerede | Dosya (logs/*.log) | PostgreSQL (audit_logs) |
| Amaç | Debug, hata ayıklama | İş/güvenlik izlenebilirliği |
| Kim okur | Geliştirici | Admin (UI üzerinden) |
| Saklama | 30 gün rotation | Kalıcı |
| İçerik | Stack trace, request detayı | Kim-ne-ne zaman özet |
