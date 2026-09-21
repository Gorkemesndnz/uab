# Loglama ve Audit

Üç ayrı kayıt var — amaçları farklı, karıştırılmamalı:

1. **Uygulama logu (konsol)**: geliştirici/operasyon için — hata ayıklama,
   exception stack trace'leri.
2. **Denetim kaydı dosyası (`logs/audit.log`)**: "kim, ne zaman, ne yaptı"nın
   dosyaya düşen, 1 yıl saklanan kopyası.
3. **Denetim kaydı tablosu (`audit_logs`)**: aynı bilginin sorgulanabilir hali —
   yönetim panelinden filtrelenir.

Dosya ve tablonun ikisinin de olmasının gerekçesi
[ADR-0007](adr/0007-dual-logging-file-and-db-audit.md)'de.

## 1. Teknik Loglama (SLF4J + Logback)

### 1.1 `logback-spring.xml`

- Uygulama logu **konsola** yazılıyor; Spring Boot'un kendi varsayılan konsol
  biçimi `defaults.xml` + `console-appender.xml` ile içe aktarılıyor. Container
  ortamında logun doğru yeri stdout: dosyaya yazmak, container silindiğinde
  kaybolacak bir yere yazmak demek.
- Denetim kaydı **ayrı** bir dosyaya gidiyor: `${LOG_DIR}/audit.log`,
  `RollingFileAppender` ile günlük döndürülüp gzip'leniyor, 365 gün ve 1 GB
  tavanıyla. Boyut tavanı var ki disk dolup uygulamayı durdurmasın.

  ```
  %d{yyyy-MM-dd HH:mm:ss} | %msg%n
  ```

- `AUDIT` logger'ı `additivity="false"` ile tanımlı: denetim satırları yalnızca
  kendi dosyasına yazılıyor, ayrıca konsola tekrar düşmüyor. Aksi halde aynı
  kayıt iki yerde görünür, "hangisi asıl" sorusu doğardı.
- Encoder'da `UTF-8` açıkça belirtilmiş — yoksa Windows'ta Türkçe karakterler
  cp1254 ile bozuluyor.

Log satırlarında istek bazlı bir korelasyon kimliği (MDC `requestId`) **yok**.
Tek örnekli bir kurulumda zaman damgası isteği bulmaya yetiyor; dağıtık bir
kuruluma geçilirse eklenmesi gereken ilk şey bu olur.

### 1.2 Loglama seviyeleri kullanım kuralı

| Seviye | Ne zaman |
|---|---|
| DEBUG | Geliştirme sırasında detaylı akış izleme (SQL parametreleri, method giriş/çıkış) |
| INFO | Önemli iş olayları (sınav oluşturuldu, kullanıcı login oldu, Excel import tamamlandı) |
| WARN | Beklenen ama dikkat gerektiren durumlar (4xx hatalar, geçersiz login denemesi) |
| ERROR | Beklenmeyen sistem hataları (5xx, exception stack trace) |

### 1.3 Request/Response loglama

Her isteği tek tek loglayan bir filtre **yazılmadı**. Planda vardı; vazgeçildi
çünkü iki sakıncası birden var:

- Gövdeyi loglamak, şifre ve TC kimlik numarasını düz metin olarak diske yazmak
  demek. Maskeleme eklenebilirdi ama o maskelemenin her yeni alanda güncel
  tutulması gerekirdi — unutulduğu gün sessizce sızdırırdı.
- Loglanmaya değer olaylar (giriş, silme, toplu yükleme) zaten denetim kaydına
  düşüyor. Her isteğin ayrıca loglanması, aynı bilgiyi gürültüyle birlikte ikinci
  kez yazmak olurdu.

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
