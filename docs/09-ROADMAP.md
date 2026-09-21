# Geliştirme Yol Haritası ve Durum

Proje faz faz, her fazda çalışan bir şey kalacak şekilde geliştirildi.
Bu dosya **hem planı hem ulaşılan durumu** gösterir: işaretli kutular
yazıldı ve test edildi, işaretsiz kutular bilinçli olarak yapılmadı —
gerekçesi yanında yazıyor.

Her fazda alınan önemli mimari kararlar [docs/adr/](adr/README.md) altında
ADR olarak kayıtlıdır — "neden böyle yaptık" sorusunun cevabı oradadır.

## Faz 0 — Ortam Kurulumu
İlgili ADR: [0002 - Katman Bazlı Paket Yapısı](adr/0002-layered-package-structure.md)
- [x] `docker-compose.yaml` ile PostgreSQL ayağa kaldırma
- [x] Backend ve frontend de kap içine alındı — `docker compose up -d` üç katmanı birlikte kaldırıyor
- [x] Backend: Spring Initializr ile `backend/` iskeleti (Java 25, Spring Boot 4.1.1, Maven)
- [x] Frontend: Vite ile `frontend/` iskeleti (React 19, Node 22+)

## Faz 1 — Domain ve Veritabanı
İlgili ADR'ler: [0003 - Tek User Entity](adr/0003-single-user-entity-with-role.md), [0004 - TC No Soft-Link](adr/0004-tc-no-soft-link-candidate-matching.md), [0011 - Sadece TC No ile Login, Kayıt Yok](adr/0011-tc-no-only-login-no-registration.md)
- [x] Entity'ler: `User`, `Exam`, `ExamResult`, `AuditLog`
- [x] Flyway migration dosyaları (`V1__init_schema.sql` … `V10__refresh_tokens.sql`)
- [x] Seed migration (`V2__seed_users.sql`) — sabit admin + aday kullanıcısı
- [x] Repository (DAO) katmanı — Spring Data JPA
- [x] `application.yaml` + `application-prod.yaml` ayarları

## Faz 2 — Exception ve Loglama Altyapısı
İlgili ADR'ler: [0006 - Global Exception Handler](adr/0006-global-exception-handler.md), [0007 - İkili Loglama](adr/0007-dual-logging-file-and-db-audit.md)
- [x] Custom exception hiyerarşisi + `GlobalExceptionHandler`
- [x] `ErrorResponse` — tek tip hata gövdesi
- [x] `logback-spring.xml` (dosya + console appender)
- [ ] `RequestLoggingFilter` — **yazılmadı.** Denetim kaydı (`audit_logs`)
      zaten "kim, neyi, ne zaman" sorusunu cevaplıyor; her isteği ayrıca
      loglamak TC'nin log dosyalarına sızma yüzeyini büyütürdü.

## Faz 3 — Auth ve Spring Security
İlgili ADR'ler: [0005 - Stateless JWT Authentication](adr/0005-jwt-stateless-authentication.md), [0011 - Sadece TC No ile Login, Kayıt Yok](adr/0011-tc-no-only-login-no-registration.md)
- [x] `UserDetailsServiceImpl` (TC no ile kullanıcı arama), `JwtService`, `JwtAuthenticationFilter`
- [x] `SecurityConfig` (filter chain, CORS, endpoint matrisi)
- [x] Login endpoint'i (TC no + şifre) — register yok
- [x] Custom `JwtAuthenticationEntryPoint` / `JwtAccessDeniedHandler`

## Faz 4 — Audit ve Event Altyapısı
İlgili ADR'ler: [0007 - İkili Loglama](adr/0007-dual-logging-file-and-db-audit.md), [0008 - AOP vs Event](adr/0008-aop-vs-event-for-audit-triggering.md)
- [x] `AuditLog` entity + `AuditLogRepository` + `AuditService`
- [x] `@Audited` annotation + `AuditAspect` (AOP)
- [x] `AuthAuditEventListener` — Spring Security event'lerini dinler
- [x] Giriş başarı/başarısızlık ve çıkış kayıtları

## Faz 5 — Exam ve ExamResult CRUD (Admin)
- [x] `ExamController` + `ExamService` + CRUD
- [x] `ExamResultController` + `ExamResultService` + CRUD
- [x] Method-level `@PreAuthorize`

## Faz 6 — Candidate Görünümü (read-only)
- [x] `CandidateController` (`/api/me/results`) — sadece `GET`, hiç yazma endpoint'i yok
- [x] TC no eşleşme sorgusu + adaya özel DTO

## Faz 7 — Excel Import
İlgili ADR: [0009 - Satır Bazlı Hata Yönetimi](adr/0009-excel-row-level-error-handling.md)
- [x] Apache POI parse servisi
- [x] Satır bazlı validation + hata toplama
- [x] `ExcelImportResponse` + audit entegrasyonu
- [x] `ExcelFileGuard` — boyut/satır/tür sınırları

## Faz 8 — Testler
İlgili ADR: [0010 - Katman Testleri + Edge-Case Paketi](adr/0010-behavior-focused-edge-case-testing.md)
- [x] Unit testler (service katmanı, Mockito)
- [x] Integration testler (Testcontainers ile gerçek PostgreSQL)
- [x] Edge-case test paketi ([08-TEST-STRATEGY.md](08-TEST-STRATEGY.md) kataloğuna göre)

## Faz 9 — Frontend
- [x] Login sayfası (register yok)
- [x] Aday dashboard (read-only sonuç listesi)
- [x] Admin dashboard (CRUD formları + Excel yükleme)
- [x] Auth context, axios interceptor (sessiz token yenileme)
- [x] Vitest + Testing Library ile bileşen testleri

## Faz 10 — Güvenlik Sertleştirmesi
Bu faz plandan sonra eklendi. Ayrıntılar: [10-SECURITY.md](10-SECURITY.md)
- [x] TC kimlik numarasının veritabanında şifrelenmesi (HMAC parmak izi + AES-256-GCM)
- [x] Denetim kaydında ve log satırlarında TC maskeleme
- [x] Giriş deneme sınırı (hesap + IP bazında)
- [x] Hassas uçlarda hız sınırı (TC açma, Excel içe aktarma)
- [x] Refresh token rotasyonu + hırsızlık tespiti (`family_id` zinciri)
- [x] Oturum sonlandırma (`jti` iptal listesi) ve çıkış denetim kaydı
- [x] Güvenlik başlıkları (CSP, X-Frame-Options, HSTS)
- [x] `prod` profili — Swagger kapalı, sırlar ortam değişkeninden

## Faz 11 — E-devlet Sınır Katmanı
- [x] `EDevletAuthProvider` arayüzü — gerçek sağlayıcının takılacağı sınır
- [x] `EDevletLoginService` — doğrulanmış kimliği kullanıcıya bağlar
- [x] `StubEDevletAuthProvider` + prod'da açılışı engelleyen kontrol
- [ ] **Gerçek e-devlet entegrasyonu** — entegrasyon dokümanı gelmediği için
      yazılamadı. Sınırın üzerindeki her şey hazır; doküman geldiğinde tek
      bir sınıf yazılır. Bkz. [10-SECURITY.md](10-SECURITY.md#e-devlet-ile-giriş)

## Faz 12 — Cilalama ve Teslim
- [x] Swagger/OpenAPI dokümantasyonu (springdoc-openapi)
- [x] README ve ortam değişkeni dokümantasyonu
- [x] GitHub Actions ile Linux'ta sürekli doğrulama
- [ ] Docker Compose'a backend'in de eklenmesi — opsiyonel; geliştirmede
      hot-reload kolaylığı için backend IDE'den çalıştırılıyor.
