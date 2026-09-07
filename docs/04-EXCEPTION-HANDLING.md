# Exception Handling Planı

## 1. Hedef

Kullanıcıya **anlaşılır, tutarlı, bilgi sızdırmayan** hata mesajları göstermek;
sistemin gerçek hata detayını (stack trace, SQL hatası vb.) **sadece loglara**
yazmak. Her hata zaman damgası ile loglanır (bkz. `05-LOGGING-AUDIT.md`).

## 2. Custom Exception Hiyerarşisi

```
RuntimeException
└── ApplicationException (abstract, base)
    ├── ResourceNotFoundException        → 404
    ├── DuplicateResourceException       → 409  (örn. TC no / username / examCode zaten var)
    ├── InvalidRequestException          → 400  (iş kuralı ihlali, validation dışı)
    ├── ExcelProcessingException         → 422  (Excel formatı bozuk / satır hatası)
    ├── AuthenticationFailedException    → 401  (login başarısız)
    └── UnauthorizedActionException      → 403  (rol yetersiz — @PreAuthorize dışı manuel kontrol)
```

```java
public abstract class ApplicationException extends RuntimeException {
    private final HttpStatus status;
    private final String errorCode;   // örn. "EXAM_NOT_FOUND"

    protected ApplicationException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }
}
```

Her alt sınıf sabit bir `errorCode` ile fırlatılır → frontend hata koduna göre
davranış değiştirebilir (örn. `TC_ALREADY_REGISTERED` için özel mesaj göster).

## 3. Global Exception Handler

```java
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApplicationException.class)
    ResponseEntity<ErrorResponse> handleApplicationException(ApplicationException ex, HttpServletRequest req);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req);
    // 400 — alan bazlı hata listesi (field, message)

    @ExceptionHandler(AuthenticationException.class)   // Spring Security
    ResponseEntity<ErrorResponse> handleAuthError(AuthenticationException ex, HttpServletRequest req);
    // 401

    @ExceptionHandler(AccessDeniedException.class)     // Spring Security
    ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest req);
    // 403

    @ExceptionHandler(NoHandlerFoundException.class)
    ResponseEntity<ErrorResponse> handleNotFound(NoHandlerFoundException ex, HttpServletRequest req);
    // 404 — bilinmeyen route

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ErrorResponse> handleMethodNotAllowed(...);
    // 405

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest req);
    // 500 — beklenmeyen her şey; burada FULL stack trace ERROR seviyesinde loglanır,
    // kullanıcıya sadece "Beklenmeyen bir hata oluştu, lütfen tekrar deneyin." döner
}
```

`NoHandlerFoundException` yakalanabilmesi için `spring.mvc.throw-exception-if-no-
handler-found=true` ve `spring.web.resources.add-mappings=false` ayarlanmalı.

## 4. Standart Hata Response Formatı

```java
public record ErrorResponse(
    LocalDateTime timestamp,
    int status,
    String errorCode,
    String message,
    String path,
    List<FieldError> fieldErrors   // sadece validation hatalarında dolu
) {}

public record FieldError(String field, String message) {}
```

Örnek:
```json
{
  "timestamp": "2026-08-26T14:32:10",
  "status": 404,
  "errorCode": "EXAM_NOT_FOUND",
  "message": "Belirtilen sınav bulunamadı.",
  "path": "/api/v1/admin/exams/9c1f...",
  "fieldErrors": null
}
```

## 5. HTTP Durum Kodu Haritası

| Durum | Kullanım Senaryosu |
|---|---|
| 400 Bad Request | Validation hatası, iş kuralı ihlali |
| 401 Unauthorized | Token yok/geçersiz/süresi dolmuş |
| 403 Forbidden | Yetkisiz rol ile erişim |
| 404 Not Found | Kayıt bulunamadı / bilinmeyen route |
| 405 Method Not Allowed | Desteklenmeyen HTTP metodu |
| 409 Conflict | Duplicate kayıt (TC no, examCode, username) |
| 422 Unprocessable Entity | Excel içeriği işlenemedi |
| 500 Internal Server Error | Beklenmeyen sistem hatası |

## 6. Loglama Bağlantısı

- 4xx hatalar → `WARN` seviyesinde, kısa mesaj + errorCode.
- 5xx hatalar → `ERROR` seviyesinde, tam stack trace.
- Her log kaydı otomatik olarak zaman damgası içerir (Logback pattern'i, bkz.
  `05-LOGGING-AUDIT.md`), ayrıca MDC ile `requestId`/`username` eklenir ki
  hangi kullanıcının hangi isteğinde hata oluştuğu net anlaşılsın.
- Kullanıcıya asla stack trace, SQL mesajı veya iç sınıf adı döndürülmez.
