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
| Frontend | React 19 (Vite), Node.js 22+ |
| IDE'ler | Backend → IntelliJ IDEA, Frontend → VS Code |

Not: Başlangıçta authentication ikincil bir hedefti — asıl amaç Spring
Security'nin genel kullanımıydı (role-based access control, method security,
filter chain, exception handling entegrasyonu). Proje ilerledikçe bu değişti:
sistem her adayın **TC kimlik numarasını** tuttuğu için güvenlik işin merkezine
oturdu. Ulaşılan durum [10-SECURITY.md](10-SECURITY.md) altında anlatılıyor.

## 3. Klasör Yapısı

> Bu bölüm **kodun gerçek halini** anlatır; ilk plandan sapılan yerler
> aşağıda not düşüldü.

```
uab/
├── docker-compose.yaml             Üç servis: postgres + backend + frontend
├── .github/workflows/ci.yml        Linux'ta test + derleme
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/uab/backend/
│       │   ├── BackendApplication.java
│       │   ├── config/             SecurityConfig, CorsConfig, OpenApiConfig, FlywayCryptoConfig
│       │   ├── controller/         REST controller'lar
│       │   ├── dto/                İstek/cevap kayıtları (record)
│       │   ├── entity/             JPA entity'ler + enum'lar
│       │   ├── repository/         Spring Data JPA repository'ler
│       │   ├── service/            İş mantığı + Excel import
│       │   ├── security/           JWT, refresh token, hız sınırı, giriş deneme sayacı
│       │   ├── crypto/             TcNoProtector — TC parmak izi + şifreleme
│       │   ├── edevlet/            E-devlet giriş sınırı
│       │   ├── audit/              AuditService + AOP aspect + event listener
│       │   ├── exception/          Custom exception'lar + GlobalExceptionHandler
│       │   └── migration/          Java tabanlı Flyway migration'ı (V7)
│       ├── main/resources/
│       │   ├── application.yaml
│       │   ├── application-prod.yaml
│       │   ├── logback-spring.xml
│       │   └── db/migration/       Flyway SQL migration'ları (V1…V10)
│       └── test/java/com/uab/backend/
│                                   Test sınıfları ilgili paketin yanında durur
│                                   (unit/integration diye ayrı klasör yok)
├── frontend/
│   ├── package.json
│   ├── vite.config.js
│   └── src/
│       ├── api/                    axios client, endpoint fonksiyonları
│       ├── auth/                   AuthContext, useAuth
│       ├── components/
│       ├── pages/                  LoginPage, CandidateResultsPage, AdminDashboardPage
│       └── utils/
└── docs/                           mimari dokümanları + ADR'ler
```

**Plandan sapmalar ve gerekçeleri:**

| Planlanan | Gerçekleşen | Neden |
|---|---|---|
| `mapper/` (MapStruct) | Yok | Entity↔DTO dönüşümü servisin kendi private `toResponse()` metodunda yapıldı; ayrı bir kütüphanenin getirdiği derleme adımı bu boyuttaki projede kazanç getirmiyordu. TC maskeleme gibi alan adı eşleşmesiyle yapılamayacak bir adım zaten elle yazmayı gerektiriyordu |
| `service/impl/` | Yok | Tek gerçekleştirimi olan arayüz yazmak, dosya sayısını iki katına çıkarıp hiçbir şeyi değiştirilebilir kılmıyor |
| `dto/request/` + `dto/response/` | Düz `dto/` | 15 dosya için iki alt klasör gezinmeyi kolaylaştırmıyordu |
| `event/` paketi | `audit/` içinde | Tek kullanıcısı audit olan event'leri ayrı pakete koymak katman değil, klasör üretiyordu |
| `test/unit` + `test/integration` | Paket yanında | Test, test ettiği sınıfın yanında durunca ikisi birlikte taşınıyor ve eksik test göze çarpıyor |
| `application-dev.yml` | Yok | Varsayılan `application.yaml` zaten geliştirme ayarı; üretim farkları `application-prod.yaml`'da |

## 4. Docker

`docker-compose.yaml` üç servisi birlikte ayağa kaldırır:

| Servis | İmaj | Dışarıya açılan port |
|---|---|---|
| `postgres` | `postgres:16` | 5433 |
| `backend` | `backend/Dockerfile` — JDK ile derle, JRE ile çalıştır | 8080 |
| `frontend` | `frontend/Dockerfile` — npm ile derle, nginx ile sun | 5173 |

`docker compose up -d` üçünü birlikte başlatır; geliştirirken
`docker compose up -d postgres` ile yalnızca veritabanı kaldırılır (kap
içindeki kod anında yenilenmediği için backend ve frontend doğrudan
makinede çalıştırılır).

### Kap imajları neden iki aşamalı

Her iki `Dockerfile` da derleme ile çalıştırmayı ayırır. Sebebi aynı:
derlemek için gereken araçların çalıştırmak için gereği yok.

| | Derleme aşaması | Çalışma aşaması |
|---|---|---|
| Backend | `eclipse-temurin:25-jdk` + Maven + kaynak kod | `eclipse-temurin:25-jre-alpine` + tek jar |
| Frontend | `node:24-alpine` + npm + kaynak kod | `nginx:alpine` + statik dosyalar |

Tek aşamalı yazılsaydı derleyici ve kaynak kod da imaja girerdi: sunucuya
taşınan paket birkaç kat büyür ve içinde çalışma anında hiç kullanılmayan
bir derleyici taşırdı. Backend kabı ayrıca **root olarak çalışmaz** —
kapta bir açık bulunursa saldırgan hiçbir şeye yetkisi olmayan bir
kullanıcıyla başlar.

### Frontend'in önündeki nginx

Derlenmiş React yalnızca statik dosyadır; sunmak için Node gerekmez. nginx
ayrıca `/api` isteklerini backend'e iletir, böylece tarayıcı açısından her
şey tek adresten gelir: CORS hiç devreye girmez, oturum çerezi sorunsuz
taşınır ve backend'in adresi derleme anında imaja gömülmek zorunda kalmaz.

İki ayrıntı sessiz hataları önlüyor:

- `client_max_body_size 6m` — nginx'in varsayılanı 1 MB, oysa Excel içe
  aktarma 5 MB'a kadar kabul ediyor. Bu satır olmasa 1 MB'ı aşan dosya
  backend'e hiç ulaşmadan 413 ile geri dönerdi ve hata backend
  loglarında **hiç görünmezdi**.
- `X-Forwarded-For $remote_addr` — `$proxy_add_x_forwarded_for` değil.
  İkincisi istemcinin gönderdiği başlığın üzerine ekler, backend ise
  zincirin ilk halkasını gerçek istemci sayar; yani istemci uydurduğu bir
  adresi başa yazıp IP bazlı giriş kilidini atlayabilirdi. Backend bu
  başlığa yalnızca `TRUSTED_PROXIES` ile verilen sabit nginx adresinden
  geldiğinde güvenir (bkz. `ClientIpResolver`).

### Yerel parolalar ve proje adı

```yaml
name: uab
services:
  postgres:
    image: postgres:16
    environment:
      POSTGRES_DB: examresult
      POSTGRES_USER: examresult_app
      POSTGRES_PASSWORD: examresult_pass
    ports:
      - "5433:5432"          # host 5433 -- yerelde kurulu bir PostgreSQL varsa cakismasin
```

Buradaki parola **yalnızca yerel geliştirme** içindir ve kasıtlı olarak
depoda durur; üretimde veritabanı bilgileri `DB_URL` / `DB_USERNAME` /
`DB_PASSWORD` ortam değişkenlerinden okunur (bkz. [11-DEPLOYMENT.md](11-DEPLOYMENT.md)).
JWT ve TC anahtarları hiçbir zaman compose dosyasında durmaz: `backend/.env`
dosyasından okunur ve o dosya `.dockerignore` ile imajın dışında bırakılır —
imaja kopyalansa katmanların içinde kalıcı olarak dururdu.

`name: uab` satırı proje adını sabitler. Verilmezse Compose adı bulunduğu
klasörden türetir; git worktree'leriyle çalışırken her dal ayrı bir volume
— yani ayrı bir veritabanı — oluşturuyordu.

## 5. Diğer Doküman Dosyaları

- [01-DOMAIN-MODEL.md](01-DOMAIN-MODEL.md) — Entity'ler, ilişkiler, enum'lar
- [02-API-CONTROLLER-DTO.md](02-API-CONTROLLER-DTO.md) — REST endpoint'ler, DTO'lar
- [03-SERVICE-SECURITY.md](03-SERVICE-SECURITY.md) — Service katmanı, Spring Security tasarımı
- [04-EXCEPTION-HANDLING.md](04-EXCEPTION-HANDLING.md) — Exception hiyerarşisi, hata kodları
- [05-LOGGING-AUDIT.md](05-LOGGING-AUDIT.md) — Logback + AuditLog tasarımı
- [06-EVENTS.md](06-EVENTS.md) — Application event'ler
- [07-EXCEL-IMPORT.md](07-EXCEL-IMPORT.md) — Apache POI ile toplu Excel yükleme akışı
- [08-TEST-STRATEGY.md](08-TEST-STRATEGY.md) — Test planı ve edge-case senaryoları
- [09-ROADMAP.md](09-ROADMAP.md) — Faz faz geliştirme sırası ve ulaşılan durum
- [10-SECURITY.md](10-SECURITY.md) — Güvenlik tasarımı ve gerekçeleri
- [11-DEPLOYMENT.md](11-DEPLOYMENT.md) — Kurulum, ortam değişkenleri, üretim kontrol listesi
- [adr/](adr/README.md) — Mimari karar kayıtları
