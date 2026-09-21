# Service Katmanı ve Spring Security Tasarımı

## 1. Service Katmanı

```
service/
├── ExamService.java          sinav CRUD, aktif/pasif
├── ExamResultService.java    sonuc CRUD, TC maskeleme ve acma
├── ExcelImportService.java   dosyayi okur, satir satir dogrular
├── ExcelFileGuard.java       dosya gercekten .xlsx mi
├── CandidateService.java     adayin kendi sonuclari
└── AuditLogService.java      denetim kaydi listeleme (okuma)

audit/AuditService.java       denetim kaydi yazma
security/                     JwtService, RefreshTokenService,
                              LoginAttemptService, RateLimitService,
                              TokenRevocationService, UserDetailsServiceImpl
```

**Neden `interface` + `impl/` ayrımı yok?** Planda her servis için bir arayüz
ve tek bir gerçekleştirim vardı. Yazılmadı: tek gerçekleştirimi olan arayüz,
dosya sayısını ikiye katlayıp karşılığında hiçbir şeyi değiştirilebilir
kılmıyor. Testler de bunu gerektirmedi — birim testler somut sınıfı bağımlılığı
mock'layarak kuruyor. Diğer plan sapmalarıyla birlikte
[00-ARCHITECTURE.md](00-ARCHITECTURE.md#3-klasör-yapısı) içinde.

Kimlik doğrulama işini ayrı bir `AuthService` değil, `AuthController` ile
`security/` altındaki servisler paylaşıyor: token üretimi `JwtService`,
yenileme/iptal `RefreshTokenService` ve `TokenRevocationService`, başarısız
deneme sayımı `LoginAttemptService`. Bunlar tek bir "auth" sınıfında toplansaydı
o sınıf hem şifre doğrulayıp hem token rotasyonu yapıp hem kilit sayacı
tutacaktı.

### Katman kuralı
Controller → Service → Repository. Service entity ile çalışır; DTO'ya dönüşümü
kendi içindeki private `toResponse()` metoduyla yapar (MapStruct kullanılmadı —
gerekçe aşağıda §3'te). Repository katmanı Spring Data JPA
(`interface ExamRepository extends JpaRepository<Exam, UUID>`).

## 2. Spring Security Mimarisi

### 2.1 Genel akış
- Stateless JWT tabanlı authentication (SPA + REST API standart kombinasyonu).
- `SecurityFilterChain` bean'i `SecurityConfig`'de tanımlanır.
- Custom `JwtAuthenticationFilter` (`OncePerRequestFilter`) her istekte Authorization
  header'ındaki token'ı doğrular, `SecurityContextHolder`'a `Authentication` set eder.
- `UserDetailsServiceImpl` — `UserRepository` üzerinden **TC no** ile kullanıcıyı
  çekip `UserDetails`'e map'ler (authorities = `ROLE_ADMIN` / `ROLE_CANDIDATE`).
  `loadUserByUsername(String tcNo)` parametre adı Spring Security arayüzünden
  geldiği için `username` kalır ama fiilen TC no ile arama yapılır.

### 2.2 Endpoint yetkilendirme matrisi

Tam liste [02-API-CONTROLLER-DTO.md](02-API-CONTROLLER-DTO.md#8-yetkilendirme-matrisi)
içinde; özeti:

| Path | Kural |
|---|---|
| `POST /api/auth/login`, `/edevlet/login`, `/refresh` | permitAll |
| `POST /api/auth/logout` | authenticated |
| `GET /api/candidate/**` | `hasAuthority("ROLE_CANDIDATE")` |
| `/api/admin/**` | `hasAuthority("ROLE_ADMIN")` |
| `/swagger-ui/**`, `/v3/api-docs/**` | permitAll |
| diğer | authenticated |

Method-level `@PreAuthorize` **kullanılmadı**. Yetki kuralları tek bir yerde —
`SecurityConfig`'in zincirinde — duruyor. İki ayrı yerde yetki tanımlamak,
"bu uca kim erişebilir" sorusunun cevabını iki dosyaya böler; ikisi
çeliştiğinde hangisinin kazandığı da ilk bakışta görünmez.

`hasRole` yerine `hasAuthority("ROLE_...")` yazılıyor: `hasRole` verilen metnin
başına sessizce `ROLE_` ekliyor, `UserDetailsServiceImpl` ise authority'leri
zaten `ROLE_` önekiyle üretiyor. Açık yazmak, önekin nereden geldiğini okurken
tahmin etmeyi gerektirmiyor.

### 2.3 Şifre ve token
- `BCryptPasswordEncoder` (varsayılan güç: 10).
- JWT access token 15 dk (`JWT_EXPIRATION_MS`), refresh token 12 saat
  (`JWT_REFRESH_EXPIRATION_MS`).
- `JwtService`: token üretimi/doğrulama (jjwt).
- Refresh token yanıt gövdesinde dönmez, `HttpOnly` çerezle taşınır
  (`RefreshTokenCookie`) — bkz.
  [10-SECURITY.md](10-SECURITY.md#hırsızlık-tespiti-rotasyon--zincir).
- Anahtarlar `application.yaml` içinden environment variable olarak okunur
  (`.env` / OS env); repoya girmez.

### 2.4 CORS
`CorsConfigurationSource` bean'i `SecurityConfig` içinde tanımlı; izin verilen
origin `CORS_ALLOWED_ORIGINS` ile dışarıdan veriliyor (geliştirmede
`http://localhost:5173`).

Docker ile ayağa kaldırıldığında CORS **hiç devreye girmez**: nginx hem arayüzü
sunuyor hem `/api`'yi arkaya proxy'liyor, yani tarayıcı açısından tek origin
var. Ayrıntı: [00-ARCHITECTURE.md](00-ARCHITECTURE.md#4-docker).

### 2.5 Security exception entegrasyonu
`JwtAuthenticationEntryPoint` (401) ve `JwtAccessDeniedHandler` (403),
`SecurityConfig`'in `exceptionHandling` bloğuna bağlı. Amaç, bu iki durumun da
[04-EXCEPTION-HANDLING.md](04-EXCEPTION-HANDLING.md)'deki `ErrorResponse`
biçiminde dönmesi.

Bunlar olmasaydı 401/403 yanıtları Spring Security'nin kendi varsayılanından
gelirdi: gövdesi farklı biçimde, bazen tamamen boş. Arayüzün hata mesajını
okuyan kodu, hatanın nereden geldiğine göre iki ayrı biçim bilmek zorunda
kalırdı.

## 3. Entity ↔ DTO Dönüşümü

> **Plandan sapma:** Burada MapStruct kullanılacaktı, kullanılmadı.

Dönüşüm service katmanının içinde, private bir `toResponse()` metoduyla
elle yapılıyor (örn. `ExamResultService.toResponse`).

**Neden vazgeçildi:** MapStruct kodu derleme zamanında üretir; karşılığında
projeye bir annotation processor ve "üretilen kod neden bunu yaptı" diye
bakılacak bir katman daha ekler. Bu boyuttaki bir projede kazanç tarafı —
birkaç satır elle yazmaktan kurtulmak — bu bedeli karşılamıyordu.

Asıl belirleyici olan **TC kimlik numarası** oldu. Entity'de TC iki sütunda
şifreli durur; cevapta ise çözülüp maskelenerek (`*********01`) gönderilir:

```java
private ExamResultResponse toResponse(ExamResult result) {
    return new ExamResultResponse(
            ...
            // Listede TC maskeli gorunur. Tamamini gormek ayri bir uc,
            // ve o uc denetim kaydina yazar.
            TcNoProtector.mask(tcNoProtector.decrypt(result.getCandidateTcCipher())),
            ...);
}
```

Bu, alan adı eşleşmesine dayanan otomatik dönüşümün yapamayacağı bir iş.
Elle yazılan metotta maskeleme açıkça görünüyor — otomatik eşleşmede
şifreli alanın yanlışlıkla dışarı verilmesi sessizce olabilirdi.
