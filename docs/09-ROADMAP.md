# Geliştirme Yol Haritası (Öğrenme Sırası)

Bu proje birlikte, adım adım kodlanacak. Sıralama; önce temel iskeleti ayağa
kaldırıp sonra katman katman derinleşecek şekilde tasarlandı — her adımda
çalışan bir şey olacak, büyük patlamayla her şeyi bir anda yazmayacağız.

Her fazda alınan önemli mimari kararlar [docs/adr/](adr/README.md) altında
ADR olarak kayıtlıdır — "neden böyle yaptık" sorusunun cevabı oradadır.

## Faz 0 — Ortam Kurulumu
İlgili ADR: [0002 - Katman Bazlı Paket Yapısı](adr/0002-layered-package-structure.md)
- [ ] `docker-compose.yml` ile PostgreSQL ayağa kaldırma
- [ ] Backend: Spring Initializr ile `backend/` iskeleti (Java 25, Spring Boot 4.1.1, Maven)
- [ ] Frontend: Vite ile `frontend/` iskeleti (React, Node 24.19.0)
- [ ] IntelliJ'de backend, VS Code'da frontend açılışının doğrulanması

## Faz 1 — Domain ve Veritabanı
İlgili ADR'ler: [0003 - Tek User Entity](adr/0003-single-user-entity-with-role.md), [0004 - TC No Soft-Link](adr/0004-tc-no-soft-link-candidate-matching.md), [0011 - Sadece TC No ile Login, Kayıt Yok](adr/0011-tc-no-only-login-no-registration.md)
- [ ] Entity'ler: `User`, `ExamRepository`, `ExamResultRepository`, `AuditLogRepository`
- [ ] Flyway migration dosyaları (`V1__init_schema.sql` vb.)
- [ ] Seed migration (`V2__seed_users.sql`) — sabit admin + aday kullanıcısı
- [ ] Repository (DAO) katmanı — Spring Data JPA
- [ ] `application.yml` / `application-dev.yml` ayarları

## Faz 2 — Exception ve Loglama Altyapısı (önce, çünkü her şey buna dayanacak)
İlgili ADR'ler: [0006 - Global Exception Handler](adr/0006-global-exception-handler.md), [0007 - İkili Loglama](adr/0007-dual-logging-file-and-db-audit.md)
- [ ] Custom exception hiyerarşisi + `GlobalExceptionHandler`
- [ ] `ErrorResponse` / `ApiResponse` wrapper'ları
- [ ] `logback-spring.xml` (dosya + console appender, MDC pattern)
- [ ] `RequestLoggingFilter`

## Faz 3 — Auth ve Spring Security
İlgili ADR'ler: [0005 - Stateless JWT Authentication](adr/0005-jwt-stateless-authentication.md), [0011 - Sadece TC No ile Login, Kayıt Yok](adr/0011-tc-no-only-login-no-registration.md)
- [ ] `UserDetailsServiceImpl` (TC no ile kullanıcı arama), `JwtProvider`, `JwtAuthenticationFilter`
- [ ] `SecurityConfig` (filter chain, CORS, endpoint matrisi)
- [ ] Login endpoint'i (TC no + şifre) + DTO'lar + mapper — register yok
- [ ] Custom `AuthenticationEntryPoint` / `AccessDeniedHandler`

## Faz 4 — Audit ve Event Altyapısı
İlgili ADR'ler: [0007 - İkili Loglama](adr/0007-dual-logging-file-and-db-audit.md), [0008 - AOP vs Event](adr/0008-aop-vs-event-for-audit-triggering.md)
- [ ] `AuditLogRepository` entity + `AuditService`
- [ ] `@Audited` annotation + `AuditAspect` (AOP)
- [ ] Event sınıfları + `AuditEventListener`
- [ ] Security event dinleme (login success/failure)

## Faz 5 — Exam ve ExamResult CRUD (Admin)
- [ ] `ExamController` + `ExamService` + CRUD
- [ ] `ExamResultController` + `ExamResultService` + CRUD
- [ ] Method-level `@PreAuthorize` örnekleri

## Faz 6 — Candidate Görünümü (read-only)
- [ ] `CandidateController` (`/me/results`) — sadece `GET`, hiç yazma endpoint'i yok
- [ ] TC no eşleşme sorgusu, tek satır tasarımına uygun DTO

## Faz 7 — Excel Import
İlgili ADR: [0009 - Satır Bazlı Hata Yönetimi](adr/0009-excel-row-level-error-handling.md)
- [ ] Apache POI parse servisi
- [ ] Satır bazlı validation + hata toplama
- [ ] `ExcelImportResponse` + audit/event entegrasyonu

## Faz 8 — Testler (paralel ilerleyecek ama toparlama fazı burada)
İlgili ADR: [0010 - Katman Testleri + Edge-Case Paketi](adr/0010-behavior-focused-edge-case-testing.md)
- [ ] Unit testler (service katmanı)
- [ ] Integration testler (Testcontainers)
- [ ] Edge-case test paketi (`08-TEST-STRATEGY.md` kataloğuna göre)

## Faz 9 — Frontend
- [ ] Login/Register sayfaları
- [ ] Aday dashboard (tek satır liste tasarımı, read-only)
- [ ] Admin dashboard (CRUD formları + Excel yükleme + audit log görüntüleme)
- [ ] Auth context, axios interceptor (JWT refresh)

## Faz 10 — Cilalama
- [ ] Swagger/OpenAPI dokümantasyonu (springdoc-openapi)
- [ ] README, ortam değişkenleri dokümantasyonu
- [ ] Docker Compose'a backend'in de eklenmesi (opsiyonel, istenirse)

---

**Not:** Her faz kendi içinde tartışıp kod yazacağız — bu roadmap referans
noktası, katı bir sözleşme değil. Bir fazda öğrenme amaçlı daha derine
inmek istersen (örn. Spring Security'de daha fazla vakit geçirmek), sıralamayı
esnek tutacağız.
