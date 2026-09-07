# Application Event Planı

Spring'in `ApplicationEventPublisher` mekanizmasını öğretici şekilde kullanmak için
servis katmanındaki bazı yan etkileri (audit tetikleme, ileride e-posta/bildirim gibi
genişlemeler) event-driven şekilde ayırıyoruz — servis kodu "ne olduğunu" publish eder,
"bunun sonucunda ne yapılacağını" listener'lar bilir. Bu ayrım, servisleri ince tutar
ve yeni bir tepki eklemek (örn. ileride bildirim) mevcut servis kodunu değiştirmeden
yeni bir listener eklemekle mümkün olur.

## 1. Event Sınıfları

```java
public record ExamResultCreatedEvent(UUID resultId, UUID examId, String candidateTcNo, UUID actorId) {}
public record ExamResultStatusChangedEvent(UUID resultId, ResultStatus oldStatus, ResultStatus newStatus, UUID actorId) {}
public record ExcelImportCompletedEvent(int totalRows, int successCount, int failedCount, UUID actorId) {}
public record UserRegisteredEvent(UUID userId, String tcNo, LocalDateTime occurredAt) {}
```

Spring Security'nin kendi event'leri de dinlenecek:
- `AuthenticationSuccessEvent`
- `AbstractAuthenticationFailureEvent` (ve alt sınıfları, örn. `AuthenticationFailureBadCredentialsEvent`)

## 2. Listener'lar

```java
@Component
public class AuditEventListener {

    @EventListener
    public void onExamResultCreated(ExamResultCreatedEvent event) { /* AuditService.record(...) */ }

    @EventListener
    public void onExamResultStatusChanged(ExamResultStatusChangedEvent event) { /* ... */ }

    @EventListener
    public void onExcelImportCompleted(ExcelImportCompletedEvent event) { /* ... */ }

    @EventListener
    public void onAuthenticationSuccess(AuthenticationSuccessEvent event) { /* AuditAction.LOGIN_SUCCESS */ }

    @EventListener
    public void onAuthenticationFailure(AbstractAuthenticationFailureEvent event) { /* AuditAction.LOGIN_FAILURE */ }
}
```

## 3. Senkron mu, asenkron mu?

Varsayılan: **senkron** (`@EventListener`). Audit kaydı, işlemin bir parçası
olarak güvenilir şekilde yazılmalı — asenkron yaparsak (`@Async`) uygulama
kapanırsa/exception olursa audit kaydı kaybolabilir, bu da audit'in amacını
zedeler. İleride performans gerekirse `@TransactionalEventListener(phase =
AFTER_COMMIT)` ile "işlem başarıyla commit olduysa audit yaz" garantisine
geçilebilir — bu, transaction ile event'lerin ilişkisini öğretmek için iyi bir
sonraki adım olarak dokümante ediliyor ama ilk sürümde basit tutuyoruz.

## 4. Neden AOP (`@Audited`) yerine bazı yerlerde event?

- **AOP (`@Audited` annotation)**: CRUD gibi tekdüze, "her zaman aynı şekilde"
  kaydedilecek durumlar için (bkz. `05-LOGGING-AUDIT.md`).
- **Event**: Login/logout gibi servis katmanının doğrudan çağırmadığı,
  Spring Security'nin kendi ürettiği olaylar için — ya da ileride birden fazla
  listener'ın aynı olaya tepki vermesi istenirse (örn. hem audit hem gelecekte
  e-posta bildirimi).

İki mekanizmanın da projede bulunması bilinçli bir tercih: AOP ile
"cross-cutting concern", event ile "publish/subscribe" desenini ayrı ayrı
görüp karşılaştırabilesin.
