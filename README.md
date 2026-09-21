# UAB — Sınav Sonuç Görüntüleme Platformu

[![CI](https://github.com/Gorkemesndnz/uab/actions/workflows/ci.yml/badge.svg)](https://github.com/Gorkemesndnz/uab/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Java](https://img.shields.io/badge/Java-25-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.1-6DB33F)
![React](https://img.shields.io/badge/React-19-61DAFB)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791)

Adayların kendi sınav sonuçlarını görüntüleyebildiği, yöneticilerin sınav ve
sonuç kayıtlarını (Excel toplu yükleme dahil) yönettiği bir web platformu.

Sistem her adayın **TC kimlik numarasını** tuttuğu için proje, bir CRUD
uygulamasından çok **kişisel veriyi koruma** problemine dönüştü. Aşağıdaki
"öne çıkanlar" bu problemin nasıl çözüldüğünü anlatıyor.

<details>
<summary><b>English summary</b></summary>

An exam-results platform where candidates view their own results and admins
manage exams and results, including bulk Excel import. Because every record
holds a Turkish national ID number, the project is built around protecting
that data: IDs are never stored in plaintext (searchable HMAC-SHA256
fingerprint + AES-256-GCM ciphertext under two separate keys), never written
to logs or the audit trail, masked in list views, and readable in full only
through a separate endpoint that is rate-limited and audited.

Java 25 / Spring Boot 4.1.1 / PostgreSQL 16 / React 19. 203 backend tests
(JUnit 5 + Testcontainers against a real PostgreSQL) and 48 frontend tests
(Vitest), re-run on Linux for every push and pull request. Architecture
decisions are recorded as ADRs under [`docs/adr/`](docs/adr/README.md).
</details>

---

## Ekran Görüntüleri

<table>
  <tr>
    <td width="50%" valign="top">
      <img src="docs/images/01-giris.png" alt="Giriş ekranı: TC kimlik numarası ve şifre alanları">
      <p align="center"><sub><b>Giriş</b> — TC kimlik no + şifre. Beş hatalı denemeden sonra hesap geçici olarak kilitlenir.</sub></p>
    </td>
    <td width="50%" valign="top">
      <img src="docs/images/03-excel-toplu-yukleme.png" alt="Excel ile toplu sonuç yükleme penceresi ve yükleme raporu">
      <p align="center"><sub><b>Excel ile toplu yükleme</b> — satır bazlı işlenir; hatalı satır diğerlerini durdurmaz, sebebiyle raporlanır.</sub></p>
    </td>
  </tr>
</table>

<p align="center">
  <img src="docs/images/02-yonetim-paneli.png" alt="Yönetim paneli: sınav ve sonuç tabloları, TC numaraları maskeli">
  <br>
  <sub><b>Yönetim paneli</b> — sınav ve sonuç yönetimi. Listede TC numaraları maskeli gelir; tamamını görmek ayrı bir uçtan geçer ve denetim kaydına yazılır.</sub>
</p>

<p align="center">
  <img src="docs/images/04-aday-sonuclari.png" alt="Aday ekranı: sınav sonuçları başarılı, başarısız ve değerlendiriliyor durumlarıyla listelenmiş">
  <br>
  <sub><b>Aday ekranı</b> — aday yalnızca kendi sonuçlarını görür. Hangi TC'nin sorgulanacağı istemciden gelmez, doğrulanmış token'dan okunur.</sub>
</p>

<sub>Görüntülerdeki aday ve sınav bilgileri gösterim için üretilmiş örnek verilerdir; depo boş bir veritabanıyla gelir.</sub>

---

## Ne yapıyor

| Rol | Yapabildikleri |
|---|---|
| **Aday** | Yalnızca kendi sınav sonuçlarını görüntüler — hiç yazma ucu yok |
| **Yönetici** | Sınav ve sonuç kayıtlarında CRUD, Excel ile toplu içe aktarma, denetim kaydını görüntüleme |
| **Sistem** | Her giriş, çıkış, görüntüleme ve değişikliği denetim kaydına yazar |

---

## Öne çıkanlar

#### TC kimlik numarası veritabanında açık durmaz

İki sütuna ayrılır: aranabilir bir parmak izi (HMAC-SHA256) ve gösterim için
geri çözülebilen şifreli hali (AES-256-GCM) — iki **ayrı** anahtarla, ki
birinin sızması diğerini açmasın. Şifre gibi BCrypt kullanılamıyor, çünkü
BCrypt her çağrıda farklı sonuç verir ve aranamaz; oysa giriş yapan aday kendi
kaydını TC ile buluyor.
→ [Ayrıntı](docs/10-SECURITY.md#tc-kimlik-numarası-koruması)

#### Yetkilendirmenin göremediği açık: hız sınırı

Yönetici uçları zaten yetki ister; dışarıdan gelen biri giremez. Kapatılan açık
bu değil. Senaryo şu: bir yönetici oturumu **ele geçerse** saldırganın yetkisi
"geçerli" olduğu için ne kimlik doğrulama ne yetkilendirme onu durdurur — ikisi
de *"bu kişi yetkili mi"* diye sorar, *"bu hızda çalışması normal mi"* diye
sormaz. TC açma ucu bu yüzden dakikada 60 ile sınırlı.
→ [Ayrıntı](docs/10-SECURITY.md#hız-sınırı-yetkili-çağrılar)

#### Refresh token rotasyonu ve hırsızlık tespiti

Her yenilemede token değişir. Kullanılmış bir token ikinci kez gelirse bu tek
bir şey demektir: birinde kopyası var. O anda hangisinin hırsız olduğu ayırt
edilemeyeceği için `family_id` ile bağlı **bütün zincir** kapatılır — gerçek
kullanıcı tekrar giriş yapar, saldırgan yapamaz.
→ [Ayrıntı](docs/10-SECURITY.md#hırsızlık-tespiti-rotasyon--zincir)

#### Testler kasıtlı kırılarak doğrulandı

Her koruma için önce ilgili testin **kırmızıya döndüğü** görüldü, sonra koruma
geri kondu. Yeşil yanan ama hiçbir şeyi korumayan test, olmayan testten daha
tehlikelidir — çünkü koruma var sanılır.
→ [Test stratejisi](docs/08-TEST-STRATEGY.md)

#### Her mimari karar gerekçesiyle kayıtlı

11 ADR (Architecture Decision Record): "neden böyle yapıldı" sorusunun cevabı
kodun içinden tahmin edilmeye bırakılmadı. Plandan sapılan yerler de
[gerekçeleriyle not edildi](docs/00-ARCHITECTURE.md#3-klasör-yapısı) — MapStruct
neden kullanılmadı, `service/impl` neden yok.
→ [docs/adr/](docs/adr/README.md)

---

## Teknoloji Yığını

| Katman | Teknoloji |
|---|---|
| Backend | Java 25, Spring Boot 4.1.1, Spring Security (JWT), Spring Data JPA, Flyway, Apache POI |
| Veritabanı | PostgreSQL 16 (Docker) |
| Frontend | React 19, Vite, Tailwind CSS 4, Mantine 9, React Router 7, Axios |
| Test | JUnit 5, Mockito, Testcontainers · Vitest, Testing Library |
| CI | GitHub Actions — her push ve PR'da Linux'ta tam test + derleme + `docker compose` ile uçtan uca kontrol |
| API dokümantasyonu | springdoc-openapi (Swagger UI, üretimde kapalı) |

---

## Hızlı Başlangıç

İki yol var: **tek komutla hepsini ayağa kaldırmak** (denemek için) ya da
**geliştirme modu** (kod değiştirecekseniz).

Her ikisinde de önce anahtarlar gerekir — onlarsız backend açılmaz:

```bash
cd backend && cp .env.example .env
```

`.env` içindeki üç anahtarı doldurun: `JWT_SECRET`, `TC_SEARCH_KEY`,
`TC_CIPHER_KEY`. Üretme komutları
[11-DEPLOYMENT.md](docs/11-DEPLOYMENT.md) içinde.

### 1. Tek komut — üç katman birlikte

**Gerekenler:** yalnızca Docker Desktop.

```bash
docker compose up -d
```

Arayüz **http://localhost:5173** adresinde açılır. Veritabanı, backend ve
frontend aynı anda kalkar ve birbirini doğru sırada bekler; makinede JDK ya
da Node.js kurulu olmasına gerek yoktur — ikisi de kabın içinde, sabitlenmiş
sürümleriyle çalışır.

İlk çalıştırma birkaç dakika sürer (Maven ve npm bağımlılıkları iner),
sonrakiler saniyeler alır. Kodu değiştirdiyseniz `docker compose up -d --build`
ile yeniden derletin. Durdurmak: `docker compose down` — **veriler korunur.**

### 2. Geliştirme modu — kod değiştirecekseniz

**Gerekenler:** Docker Desktop, JDK 25, Node.js 22+

Kap içinde çalışan kod anında yenilenmez: bir satır değiştirip sonucu görmek
için imajı baştan derlemek gerekir. Geliştirirken bu yüzden yalnızca
veritabanı Docker'da kalır, backend ve frontend doğrudan makinede çalışır.

```bash
docker compose up -d postgres
```

```bash
cd backend && ./mvnw spring-boot:run
```

```bash
cd frontend && npm install && npm run dev
```

Arayüz `http://localhost:5173`, API `http://localhost:8080`, Swagger UI
`http://localhost:8080/swagger-ui.html` (yalnızca geliştirmede açık).

> **Windows kısayolu:** kök dizindeki `baslat.cmd` üçünü de sırayla açar,
> `durdur.cmd` kapatır.

> **İki yol aynı anda çalışmaz:** her ikisi de 8080 portunu kullanıyor.
> Geçiş yaparken önce çalışanı kapatın (`docker compose down` ya da
> `durdur.cmd`).

**Üretime alma ayrı bir konudur.** Yukarıdaki compose dosyası yerel kullanım
içindir: HTTPS yoktur, `prod` profili kapalıdır ve veritabanı parolası dosyada
durur. Zorunlu ortam değişkenleri, anahtar üretimi ve kontrol listesi:
**[docs/11-DEPLOYMENT.md](docs/11-DEPLOYMENT.md)**.

---

## Demo Kullanıcıları

Kayıt ekranı yok; iki kullanıcı Flyway seed migration'ı ile geliyor
(bkz. [ADR-0011](docs/adr/0011-tc-no-only-login-no-registration.md)).

| Rol | TC No | Şifre |
|---|---|---|
| Yönetici | `11111111111` | `111111111` |
| Aday | `12345678901` | `123456789` |

> Bunlar **yalnızca yerel geliştirme** içindir ve kasıtlı olarak depoda durur.
> Gerçek sırların hiçbiri depoya girmez — hepsi ortam değişkenlerinden okunur,
> `.env` dosyası `.gitignore`'dadır. Üretimde giriş e-devlet üzerinden
> yapılacaktır.

Veritabanı örnek sınav/sonuç verisiyle gelmez, **boş başlar.** Ekranları
doldurmak için yönetici hesabıyla girip kayıt ekleyebilir ya da Excel ile
toplu yükleyebilirsiniz. Hazır iki dosya var:
[`docs/ornek-veri/`](docs/ornek-veri/README.md) — biri sorunsuz yüklenir,
diğeri kasıtlı hatalı satırlar içerir (hatalı satır diğerlerini durdurmuyor).

---

## Testler

```bash
cd backend && ./mvnw test
```

```bash
cd frontend && npm test
```

**203 backend + 48 frontend testi.** Backend integration testleri gerçek bir
PostgreSQL 16 container'ına karşı çalışır (Docker açık olmalı) — in-memory
veritabanı kullanılmadı, çünkü üretimde olmayan bir veritabanına karşı geçen
test yanlış güven verir.

Aynı testler her push ve PR'da **temiz bir Linux makinesinde** baştan koşar
([`.github/workflows/ci.yml`](.github/workflows/ci.yml)). Geliştirme Windows'ta
yapıldı; dosya izni, satır sonu ve büyük/küçük harf farkları Windows'ta hiç
görünmez, ancak başkasının makinesinde ortaya çıkar.

---

## Proje Yapısı

```
uab/
├── docker-compose.yaml            Üç katmanı birlikte ayağa kaldırır
├── .github/workflows/ci.yml       Linux'ta test + derleme
├── backend/
│   ├── Dockerfile                 JDK ile derler, JRE ile çalıştırır
│   └── src/main/java/com/uab/backend/
│       ├── controller/            REST uçları
│       ├── service/               İş mantığı + Excel import
│       ├── repository/ entity/ dto/
│       ├── security/              JWT, refresh token, hız sınırı, giriş deneme sayacı
│       ├── crypto/                TcNoProtector — TC parmak izi + şifreleme
│       ├── edevlet/               E-devlet giriş sınır katmanı
│       ├── audit/                 AOP + event tabanlı denetim kaydı
│       ├── exception/             GlobalExceptionHandler
│       └── config/                SecurityConfig, CorsConfig, OpenApiConfig
├── frontend/
│   ├── Dockerfile                 npm ile derler, nginx ile sunar
│   ├── nginx.conf                 Statik dosyalar + /api'yi backend'e iletir
│   └── src/                       React (api, auth, components, pages)
└── docs/                          Mimari dokümanlar + ADR'ler
```

Ayrıntılı yapı ve plandan sapmaların gerekçeleri:
[docs/00-ARCHITECTURE.md](docs/00-ARCHITECTURE.md)

---

## Dokümantasyon

| Dosya | İçerik |
|---|---|
| [00-ARCHITECTURE.md](docs/00-ARCHITECTURE.md) | Genel mimari, klasör yapısı, plandan sapmalar |
| [01-DOMAIN-MODEL.md](docs/01-DOMAIN-MODEL.md) | Entity'ler, ilişkiler, enum'lar |
| [02-API-CONTROLLER-DTO.md](docs/02-API-CONTROLLER-DTO.md) | REST sözleşmesi |
| [03-SERVICE-SECURITY.md](docs/03-SERVICE-SECURITY.md) | Service katmanı ve Spring Security tasarımı |
| [04-EXCEPTION-HANDLING.md](docs/04-EXCEPTION-HANDLING.md) | Hata hiyerarşisi ve merkezi yönetim |
| [05-LOGGING-AUDIT.md](docs/05-LOGGING-AUDIT.md) | Logback + denetim kaydı tasarımı |
| [06-EVENTS.md](docs/06-EVENTS.md) | Application event'ler |
| [07-EXCEL-IMPORT.md](docs/07-EXCEL-IMPORT.md) | Apache POI ile toplu yükleme akışı |
| [08-TEST-STRATEGY.md](docs/08-TEST-STRATEGY.md) | Test yapısı, neyin nasıl sınandığı |
| [09-ROADMAP.md](docs/09-ROADMAP.md) | Faz faz geliştirme sırası ve **ulaşılan durum** |
| **[10-SECURITY.md](docs/10-SECURITY.md)** | **Güvenlik tasarımı ve her kararın gerekçesi** |
| **[11-DEPLOYMENT.md](docs/11-DEPLOYMENT.md)** | **Kurulum, ortam değişkenleri, üretim kontrol listesi** |
| [adr/](docs/adr/README.md) | 11 mimari karar kaydı |
| [ornek-veri/](docs/ornek-veri/README.md) | Toplu yükleme için hazır örnek Excel dosyaları |

---

## Durum

Çalışır ve testlerle korunur durumda. Bilinçli olarak **yapılmayan** tek iş:

> **Gerçek e-devlet entegrasyonu.** Sınır katmanı (`EDevletAuthProvider`)
> yazıldı ve testlendi; sınırın üzerindeki her şey — TC koruması, kullanıcı
> eşleştirme, yetkilendirme, denetim kaydı — gerçek ve çalışır durumda. Eksik
> olan, e-devletin gerçek servisine bağlanan sağlayıcı; entegrasyon
> dokümantasyonu olmadan yazılamıyor. Doküman geldiğinde **tek bir sınıf**
> yazılır, geri kalan kod değişmez.
>
> Geliştirmede yerine `StubEDevletAuthProvider` var ve üretimde çalışması iki
> katmanla engelleniyor: prod profilinde bean hiç oluşmaz, buna rağmen aktifse
> **uygulama hiç açılmaz.** Sessizce çalışan bir sahte doğrulayıcı, kimlik
> doğrulamanın tamamen ortadan kalkması demek olurdu.

Kalan maddeler: [09-ROADMAP.md](docs/09-ROADMAP.md)

---

## Bu proje neden var

Backend, Spring Boot ve Spring Security'yi sıfırdan öğrenmek için adım adım
elle yazıldı — kopyalanan değil, her kararı tartışılarak yazılan kod. Bu yüzden
depoda alışılmadık miktarda "neden" yazısı var: ADR'ler, kod içi yorumlar ve
plandan sapmaların açıkça not edildiği bölümler.

## Lisans

[MIT](LICENSE) © Görkem Esendeniz
