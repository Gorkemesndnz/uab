# API / Controller / DTO Planı

## 1. Genel Kurallar

- Tüm response'lar `ApiResponse<T>` sarmalayıcısı ile dönülür (success, data, message, timestamp).
- Hatalar `04-EXCEPTION-HANDLING.md`'deki `ErrorResponse` formatında döner.
- Controller'lar **sadece** DTO alır/döner; entity asla dışarı sızmaz (mapper katmanı zorunlu).
- Validation: `jakarta.validation` (`@Valid`, `@NotBlank`, `@Pattern` vb.) request DTO'larında.
- Base path: `/api/v1`

```java
public record ApiResponse<T>(
    boolean success,
    T data,
    String message,
    LocalDateTime timestamp
) {}
```

## 2. Auth Controller — `/api/v1/auth`

Kayıt (register) endpoint'i **yok** — bkz. [ADR-0011](adr/0011-tc-no-only-login-no-registration.md).
Kullanıcılar (1 admin, 1 aday) DB seed verisiyle önceden tanımlı.

| Method | Endpoint | Açıklama | Yetki |
|---|---|---|---|
| POST | `/login` | TC no + şifre ile giriş, JWT döner | Public |
| POST | `/refresh` | Refresh token ile yeni access token | Public (refresh token gerekli) |

**DTO'lar:**
```java
// request
public record LoginRequest(
    @NotBlank @Pattern(regexp = "\\d{11}") String tcNo,
    @NotBlank String password
) {}

// response
public record AuthResponse(
    String accessToken,
    String refreshToken,
    String tcNo,
    Role role
) {}
```

## 3. Candidate Controller — `/api/v1/candidate`

| Method | Endpoint | Açıklama | Yetki |
|---|---|---|---|
| GET | `/me/results` | Giriş yapan adayın kendi TC'sine ait tüm sonuçları | CANDIDATE |
| GET | `/me` | Aday profil bilgisi | CANDIDATE |

**DTO:**
```java
public record ExamResultCandidateView(
    String examName,
    String examCode,
    LocalDateTime examCreatedAt,   // ekleme tarihi
    LocalDate examDate,            // sınav tarihi
    ExamStatus examStatus,         // aktif/pasif
    ResultStatus resultStatus,
    String explanation
) {}
```
Tek satırlık liste tasarımı doğrudan bu DTO'nun frontend'de tablo satırına
map'lenmesiyle sağlanır.

## 4. Admin — Exam Controller — `/api/v1/admin/exams`

| Method | Endpoint | Açıklama | Yetki |
|---|---|---|---|
| GET | `/` | Tüm sınavları listele (sayfalı, filtreli) | ADMIN |
| GET | `/{id}` | Tek sınav detay | ADMIN |
| POST | `/` | Yeni sınav oluştur | ADMIN |
| PUT | `/{id}` | Sınav güncelle | ADMIN |
| PATCH | `/{id}/status` | Aktif/pasif değiştir | ADMIN |
| DELETE | `/{id}` | Sınav sil | ADMIN |

```java
public record ExamRequest(
    @NotBlank String examName,
    @NotBlank String examCode,
    @NotNull LocalDate examDate,
    ExamStatus status
) {}

public record ExamResponse(
    UUID id, String examName, String examCode,
    LocalDate examDate, ExamStatus status,
    LocalDateTime createdAt, LocalDateTime updatedAt
) {}
```

## 5. Admin — ExamResult Controller — `/api/v1/admin/exam-results`

| Method | Endpoint | Açıklama | Yetki |
|---|---|---|---|
| GET | `/` | Tüm sonuçları listele (sayfalı, sınav/TC filtreli) | ADMIN |
| GET | `/{id}` | Tek sonuç detay | ADMIN |
| POST | `/` | Tekil sonuç oluştur (CRUD - Create) | ADMIN |
| PUT | `/{id}` | Sonuç güncelle (CRUD - Update) | ADMIN |
| DELETE | `/{id}` | Sonuç sil (CRUD - Delete) | ADMIN |
| POST | `/import-excel` | Excel dosyası yükle, toplu işle | ADMIN |

```java
public record ExamResultRequest(
    @NotNull UUID examId,
    @NotBlank @Pattern(regexp = "\\d{11}") String candidateTcNo,
    @NotBlank String candidateFullName,
    @NotNull ResultStatus status,
    String explanation
) {}

public record ExamResultResponse(
    UUID id, UUID examId, String examName,
    String candidateTcNo, String candidateFullName,
    ResultStatus status, String explanation,
    LocalDateTime createdAt, LocalDateTime updatedAt,
    String createdByAdminUsername
) {}

// Excel import sonucu — kaç satır başarılı, kaç satır hatalı, hangi satırlar neden hatalı
public record ExcelImportResponse(
    int totalRows,
    int successCount,
    int failedCount,
    List<ExcelRowError> errors
) {}

public record ExcelRowError(int rowNumber, String reason) {}
```

## 6. Admin — User Controller — `/api/v1/admin/users`

| Method | Endpoint | Açıklama | Yetki |
|---|---|---|---|
| GET | `/` | Tüm kullanıcıları listele | ADMIN |
| PATCH | `/{id}/status` | Kullanıcı aktif/pasif | ADMIN |

## 7. Audit Controller — `/api/v1/admin/audit-logs`

| Method | Endpoint | Açıklama | Yetki |
|---|---|---|---|
| GET | `/` | Audit kayıtlarını listele (filtreli: kullanıcı, tarih aralığı, action) | ADMIN |

Bu, "logları takip edeceğiz" gereksinimini admin panelinden görünür kılar.

## 8. Ortak Response Wrapper Örneği

```json
{
  "success": true,
  "data": { "...": "..." },
  "message": "İşlem başarılı",
  "timestamp": "2026-08-26T14:30:00"
}
```

## 9. Sayfalama

Liste dönen tüm endpoint'ler Spring Data `Page<T>` kullanır, response'ta:
```java
public record PageResponse<T>(
    List<T> content, int page, int size,
    long totalElements, int totalPages
) {}
```
