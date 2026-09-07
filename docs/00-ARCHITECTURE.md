# Sınav Sonuç Platformu — Mimari Genel Bakış

## 1. Amaç

Adayların sınav sonuçlarını görüntüleyebildiği, yetkili (admin) kullanıcıların ise sınav
sonuçlarını tekil olarak veya Excel toplu yükleme ile girip yönetebildiği bir web
platformu. Projenin asıl amacı **Spring Boot ile katmanlı mimari, Spring Security,
merkezi hata yönetimi, loglama/audit ve test stratejilerini öğrenmek**.

## 2. Teknoloji Seçimleri (zorunlu / kararlaştırılmış)

| Katman | Teknoloji |
|---|---|
| Backend dili | Java 25 |
| Backend framework | Spring Boot 4.1.1 |
| Build aracı | Maven |
| Veritabanı | PostgreSQL (Docker container) |
| Güvenlik | Spring Security (form/JSON login, role-based authorization) |
| Excel işleme | Apache POI |
| Loglama | SLF4J + Logback (dosya) + DB tabanlı AuditLog (JPA) |
| Frontend | React (Vite), Node.js 24.19.0 |
| IDE'ler | Backend → IntelliJ IDEA, Frontend → VS Code |

Not: Authentication'ın kendisi (login akışının güvenlik detayları) proje amacı
açısından ikincil — asıl öğrenme hedefi Spring Security'nin genel kullanımı
(role-based access control, method security, filter chain, exception handling
entegrasyonu). Yine de üretim kalitesinde temel bir JWT tabanlı stateless auth
kuracağız çünkü React SPA + Spring Boot REST API kombinasyonunda en doğal çözüm bu.

## 3. Klasör Yapısı

```
C:\Projelerim\uab\
├── backend\                        (IntelliJ ile açılır)
│   ├── pom.xml
│   └── src\
│       ├── main\java\com\uab\examresult\
│       │   ├── ExamResultApplication.java
│       │   ├── config\             (SecurityConfig, JacksonConfig, OpenApiConfig, WebConfig)
│       │   ├── controller\         (REST controller'lar)
│       │   ├── dto\
│       │   │   ├── request\
│       │   │   └── response\
│       │   ├── entity\             (JPA entity'ler)
│       │   ├── repository\         (Spring Data JPA repository'ler — DAO katmanı)
│       │   ├── service\
│       │   │   └── impl\
│       │   ├── mapper\             (Entity <-> DTO dönüşümleri, MapStruct)
│       │   ├── security\           (JWT filter, UserDetailsService, JwtProvider)
│       │   ├── exception\          (custom exception'lar + GlobalExceptionHandler)
│       │   ├── event\              (ApplicationEvent'ler + listener'lar)
│       │   ├── audit\              (AuditLog entity, AuditService, AOP aspect)
│       │   └── excel\              (Apache POI import/export servisleri)
│       ├── main\resources\
│       │   ├── application.yml
│       │   ├── application-dev.yml
│       │   ├── application-prod.yml
│       │   ├── logback-spring.xml
│       │   └── db\migration\       (Flyway SQL migration dosyaları)
│       └── test\java\com\uab\examresult\
│           ├── unit\               (service/mapper unit testleri, Mockito)
│           ├── integration\        (controller + repository, @SpringBootTest / Testcontainers)
│           └── edgecases\          ("bu fonksiyon nasıl bozulur" odaklı negative testler)
├── frontend\                       (VS Code ile açılır)
│   ├── package.json                (Node 24.19.0)
│   ├── vite.config.ts
│   └── src\
│       ├── api\                    (axios client, endpoint fonksiyonları)
│       ├── components\
│       ├── pages\                  (Login, Register, CandidateDashboard, AdminDashboard)
│       ├── context\                (AuthContext)
│       └── types\
├── docker-compose.yml              (PostgreSQL servisi)
├── docs\                           (bu klasör — mimari dokümanları)
└── README.md
```

## 4. Docker / PostgreSQL

`docker-compose.yml` sadece PostgreSQL container'ı çalıştırır (backend IntelliJ'den
lokal olarak çalıştırılacağı için backend'i container'a almıyoruz — geliştirme
sürecinde debug/hot-reload kolaylığı için). İleride istenirse backend de
containerize edilebilir.

```yaml
services:
  postgres:
    image: postgres:16
    environment:
      POSTGRES_DB: examresult
      POSTGRES_USER: examresult_app
      POSTGRES_PASSWORD: <env dosyasından>
    ports:
      - "5432:5432"
    volumes:
      - pgdata:/var/lib/postgresql/data
volumes:
  pgdata:
```

## 5. Diğer Doküman Dosyaları

- [01-DOMAIN-MODEL.md](01-DOMAIN-MODEL.md) — Entity'ler, ilişkiler, enum'lar
- [02-API-CONTROLLER-DTO.md](02-API-CONTROLLER-DTO.md) — REST endpoint'ler, DTO'lar
- [03-SERVICE-SECURITY.md](03-SERVICE-SECURITY.md) — Service katmanı, Spring Security tasarımı
- [04-EXCEPTION-HANDLING.md](04-EXCEPTION-HANDLING.md) — Exception hiyerarşisi, hata kodları
- [05-LOGGING-AUDIT.md](05-LOGGING-AUDIT.md) — Logback + AuditLog tasarımı
- [06-EVENTS.md](06-EVENTS.md) — Application event'ler
- [07-EXCEL-IMPORT.md](07-EXCEL-IMPORT.md) — Apache POI ile toplu Excel yükleme akışı
- [08-TEST-STRATEGY.md](08-TEST-STRATEGY.md) — Test planı ve edge-case senaryoları
- [09-ROADMAP.md](09-ROADMAP.md) — Adım adım geliştirme sırası (öğrenme akışı)
