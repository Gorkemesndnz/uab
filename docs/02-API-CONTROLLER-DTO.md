# API / Controller / DTO

Bu belge **kodda ne varsa onu** anlatır. Ayakta bir kurulumda aynı listeyi
Swagger'dan da görebilirsiniz: `http://localhost:8080/swagger-ui.html`.

## 1. Genel Kurallar

- Base path: **`/api`** (sürüm öneki yok — aşağıda gerekçesi var).
- Controller'lar sadece DTO alır/döner; entity dışarı sızmaz.
- Validation `jakarta.validation` ile request DTO'larında (`@NotBlank`,
  `@Pattern`, `@Size`).
- Hatalar `ErrorResponse` formatında döner — bkz.
  [04-EXCEPTION-HANDLING.md](04-EXCEPTION-HANDLING.md).
- **Başarılı yanıtlar sarmalayıcısızdır**: ucun DTO'su doğrudan gövdedir.

**Neden `ApiResponse<T>` sarmalayıcısı yok?**
Planda her yanıt `{success, data, message}` içine konulacaktı. Vazgeçildi:
HTTP zaten bir durum kodu taşıyor, `success` alanı onu ikinci kez söylüyordu.
İstemci hem `response.status`'a hem `body.success`'e bakmak zorunda kalınca
"hangisi doğru" sorusu doğuyor. Hata durumunda `ErrorResponse` zaten ayrı bir
şekil; başarı durumunda fazladan bir katman sarmak istemciye iş çıkarıyordu.

**Neden `/api/v1` değil `/api`?**
Sürüm öneki, eski sürümü yayında tutmayı göze aldığınızda işe yarar. Tek
istemcisi bu depodaki arayüz olan bir serviste `v1`, hiç `v2` olmayacak bir
etiket; taşıdığı tek şey her URL'de fazladan dört karakter.

## 2. Auth — `/api/auth`

| Method | Uç | Açıklama | Yetki |
|---|---|---|---|
| POST | `/login` | TC no + şifre ile giriş | Public |
| POST | `/edevlet/login` | e-Devlet yetki kodu ile giriş (şu an stub sağlayıcı) | Public |
| POST | `/refresh` | Çerezdeki refresh token ile yeni access token | Public |
| POST | `/logout` | Refresh token'ı iptal eder, çerezi siler | Authenticated |

```java
public class LoginRequest {
    private String tcNo;       // 11 hane
    private String password;
}

public class LoginResponse {
    private String token;      // access token (JWT)
    private String tcNo;
    private String role;       // "ADMIN" | "CANDIDATE"
}

public class EDevletLoginRequest {
    private String authorizationCode;
}
```

**Refresh token yanıt gövdesinde dönmez.** `HttpOnly` çerez olarak set edilir,
böylece sayfadaki JavaScript ona erişemez — XSS ile access token çalınsa bile
saldırgan oturumu yenileyemez. `/refresh` çerezi kendisi okur, o yüzden isteğin
gövdesi boştur. Ayrıntı:
[10-SECURITY.md](10-SECURITY.md#hırsızlık-tespiti-rotasyon--zincir).

Kayıt (register) ucu **yok** — bkz.
[ADR-0011](adr/0011-tc-no-only-login-no-registration.md).

## 3. Aday — `/api/candidate`

| Method | Uç | Açıklama | Yetki |
|---|---|---|---|
| GET | `/results` | Giriş yapan adayın kendi sonuçları | `ROLE_CANDIDATE` |

Aday, hangi TC'nin sonuçlarını istediğini **söylemez**; TC, doğrulanmış
token'dan okunur. İstemciden gelen bir aday kimliğine güvenilseydi, aday
başkasının numarasını yazıp onun sonuçlarını görebilirdi.

Sayfalama yok: bir adayın sonuç sayısı tek ekrana sığacak mertebede.

## 4. Admin — Sınavlar — `/api/admin/exams`

| Method | Uç | Açıklama |
|---|---|---|
| GET | `/` | Sayfalı, aranabilir sınav listesi |
| GET | `/{id}` | Tek sınav |
| POST | `/` | Yeni sınav → **201** |
| PUT | `/{id}` | Sınav güncelle |
| DELETE | `/{id}` | Sınav sil → **204** |

Liste parametreleri: `search`, `status`, `page` (0), `size` (20),
`sort` (`examDate`), `direction` (`desc`).

```java
public class ExamRequest {
    @NotBlank @Size(max = 255) private String examName;
    @NotBlank @Size(max = 50)  private String examCode;
    @NotNull                   private LocalDate examDate;
    private String status;     // bos birakilabilir -> ACTIVE
}

public class ExamResponse {
    private UUID id;
    private String examName;
    private String examCode;
    private LocalDate examDate;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String auditChanges;   // denetim kaydi icin; JSON'a yazilmaz
}
```

## 5. Admin — Sonuçlar — `/api/admin/exam-results`

| Method | Uç | Açıklama |
|---|---|---|
| GET | `/` | Sayfalı, filtreli sonuç listesi (TC **maskeli**) |
| GET | `/{id}` | Tek sonuç (TC **maskeli**) |
| GET | `/{id}/tc-no` | Açık TC kimlik numarası — **denetim kaydına düşer** |
| POST | `/` | Tekil sonuç → **201** |
| PUT | `/{id}` | Sonuç güncelle |
| DELETE | `/{id}` | Sonuç sil → **204** |
| POST | `/import` | Excel dosyası yükle, toplu işle |

Liste parametreleri: `search`, `status`, `examId`, `page` (0), `size` (20),
`sort` (`createdAt`), `direction` (`desc`).

```java
public class ExamResultRequest {
    @NotNull                      private UUID examId;
    @NotBlank @Pattern("\\d{11}") private String candidateTcNo;
    @NotBlank @Size(max = 200)    private String candidateFullName;
    private String status;        // bos birakilabilir -> PENDING
    private String explanation;
}

public class ExamResultResponse {
    private UUID id;
    private UUID examId;
    private String examName;
    private String examCode;
    private LocalDate examDate;
    private String candidateTcNo;      // listede maskeli
    private String candidateFullName;
    private String status;
    private String explanation;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

// Sadece /{id}/tc-no ucundan doner.
public class TcNoRevealResponse {
    private UUID id;
    private String candidateTcNo;      // tam numara
    private String candidateFullName;
}
```

**TC'nin neden ayrı bir ucu var?** Liste ekranı, bir yöneticinin gün boyu açık
tuttuğu ekran; oraya yüzlerce açık TC basmak omuz üstünden bakan herkese veri
sızdırmak demek. Tam numarayı görmek ayrı ve bilinçli bir tıklama gerektiriyor,
o tıklama da kaydediliyor. Bu uç dakikada 60 istekle sınırlı — yoksa "tek tek
çağır, listeyi yeniden kur" yöntemiyle maskeleme boşa çıkardı.

```java
public class ExcelImportResponse {
    private int totalRows;
    private int successCount;
    private int failureCount;
    private List<ExcelImportRowError> errors;   // {rowNumber, reason}
}
```

Bozuk bir satır dosyanın tamamını reddetmez; hangi satırın neden düştüğü
raporlanır — bkz. [ADR-0009](adr/0009-excel-row-level-error-handling.md) ve
[07-EXCEL-IMPORT.md](07-EXCEL-IMPORT.md).

## 6. Admin — Denetim Kaydı — `/api/admin/audit-logs`

| Method | Uç | Açıklama |
|---|---|---|
| GET | `/` | Sayfalı, filtreli denetim kaydı listesi |

Parametreler: `actorUsername`, `action`, `entityType`, `from`, `to`,
`page` (0), `size` (20), `sort` (`occurredAt`), `direction` (`desc`).

```java
public class AuditLogResponse {
    private UUID id;
    private UUID actorUserId;
    private String actorUsername;
    private String action;
    private String entityType;
    private String entityId;
    private String detail;
    private LocalDateTime occurredAt;
    private String ipAddress;
}
```

Yazma ucu yok: denetim kaydını yalnızca sistemin kendisi üretir. Ayrıntı:
[05-LOGGING-AUDIT.md](05-LOGGING-AUDIT.md).

## 7. Kullanıcı Yönetimi Ucu Yok

Planda `/api/admin/users` vardı; yazılmadı. Kullanıcılar (1 admin, 1 aday)
veritabanı göçüyle sabit geliyor ve kayıt ucu bulunmadığı için yönetilecek bir
kullanıcı akışı oluşmadı. Gerçek e-Devlet entegrasyonu geldiğinde adaylar ilk
girişte kendiliğinden oluşacak — bu uç o noktada yeniden değerlendirilir
([09-ROADMAP.md](09-ROADMAP.md)).

## 8. Yetkilendirme Matrisi

`SecurityConfig` içindeki kurallar; yukarıdan aşağı, ilk eşleşen kazanır:

| Kural | Erişim |
|---|---|
| `OPTIONS /**` | Public (CORS ön uçuşu) |
| `POST /api/auth/login`, `/api/auth/edevlet/login`, `/api/auth/refresh` | Public |
| `POST /api/auth/logout` | Authenticated |
| `/swagger-ui/**`, `/v3/api-docs/**` | Public |
| `GET /api/candidate/**` | `ROLE_CANDIDATE` |
| `/api/admin/**` | `ROLE_ADMIN` |
| Diğer her şey | Authenticated |

## 9. Sayfalama

Liste dönen uçlar `PagedResponse<T>` kullanır:

```java
public class PagedResponse<T> {
    private List<T> content;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
    private boolean first;
    private boolean last;
}
```

Spring'in `Page` nesnesi doğrudan JSON'a çevrilebiliyor; kullanılmadı, çünkü iç
yapısı Spring sürümüne göre değişiyor. Arayüz bir çerçeve yükseltmesiyle
sessizce bozulmasın diye kendi sabit şeklimizi döndürüyoruz.
