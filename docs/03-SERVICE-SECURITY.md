# Service Katmanı ve Spring Security Tasarımı

## 1. Service Katmanı

Her domain için interface + impl ayrımı (öğretici açıdan — DI/mocking'i net gösterir):

```
service/
├── AuthService.java              → impl/AuthServiceImpl.java
├── UserService.java              → impl/UserServiceImpl.java
├── ExamService.java              → impl/ExamServiceImpl.java
├── ExamResultService.java        → impl/ExamResultServiceImpl.java
└── AuditService.java             → impl/AuditServiceImpl.java
```

### Sorumluluklar

- **AuthService**: login, token refresh. Şifre doğrulama (`BCryptPasswordEncoder`). Register yok — kullanıcılar DB seed verisiyle sabit (bkz. [ADR-0011](adr/0011-tc-no-only-login-no-registration.md)).
- **UserService**: kullanıcı CRUD (admin), aktif/pasif toggling.
- **ExamService**: sınav CRUD, aktif/pasif toggling.
- **ExamResultService**: tekil CRUD + `findByCandidateTcNo(tcNo)` (aday görünümü için) + Excel import orkestrasyonu (parse işini `ExcelImportService`'e devreder, kaydı bu servis yapar).
- **AuditService**: `record(action, entityType, entityId, detail)` — AOP aspect veya doğrudan servis çağrısıyla tetiklenir (bkz. `05-LOGGING-AUDIT.md`).

### Katman kuralı
Controller → Service (interface) → Repository. Service, entity ile çalışır;
Controller sınırında mapper DTO'ya çevirir. Repository katmanı = Spring Data JPA
(`interface ExamRepository extends JpaRepository<Exam, UUID>`), bu proje
kapsamında "DAO katmanı" bu repository'lerdir.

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

| Path | Kural |
|---|---|
| `/api/v1/auth/**` | permitAll |
| `/api/v1/admin/**` | hasRole("ADMIN") |
| `/api/v1/candidate/**` | hasRole("CANDIDATE") |
| diğer | authenticated |

Ayrıca method-level `@PreAuthorize` örnekleri kritik operasyonlarda kullanılacak
(örn. `ExamResultServiceImpl.delete`) — hem path-level hem method-level güvenliği
öğretme amaçlı bilinçli bir tercih.

### 2.3 Şifre ve token
- `BCryptPasswordEncoder` (strength 12).
- JWT: access token (kısa ömür, ör. 15 dk) + refresh token (uzun ömür, ör. 12 saat).
- `JwtProvider`: token üretimi/doğrulama (`io.jsonwebtoken` / jjwt kütüphanesi).
- Secret key `application.yml` → environment variable'dan okunur (`.env` / OS env),
  repoya committed edilmez.

### 2.4 CORS
Frontend (Vite dev server, `http://localhost:5173`) için `CorsConfigurationSource`
bean'i `SecurityConfig` içinde tanımlanır — sadece dev origin'e izin verilir.

### 2.5 Security exception entegrasyonu
`AuthenticationEntryPoint` ve `AccessDeniedHandler` custom implementasyonları,
401/403 durumlarında da `04-EXCEPTION-HANDLING.md`'deki standart `ErrorResponse`
formatını dönecek şekilde bağlanır (aksi halde Spring Security kendi default HTML/
JSON hata sayfasını döner, tutarsızlık yaratır).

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
