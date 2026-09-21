# Exception Handling

## 1. Hedef

Kullanıcıya **anlaşılır, tutarlı, bilgi sızdırmayan** hata mesajı göstermek;
gerçek hata detayını (stack trace, SQL mesajı, iç sınıf adı) **sadece loglara**
yazmak. Bkz. [05-LOGGING-AUDIT.md](05-LOGGING-AUDIT.md).

## 2. Custom Exception'lar

```
RuntimeException
├── ResourceNotFoundException       → 404  kayit bulunamadi
├── DuplicateResourceException      → 409  ayni examCode / ayni (sinav, TC) ikilisi
├── InvalidCredentialsException     → 401  TC no veya sifre hatali
├── TooManyLoginAttemptsException   → 429  hesap/IP kilitli
├── RateLimitExceededException      → 429  dakikalik istek siniri asildi
├── ExcelImportException            → 400  dosya okunamadi / bicim bozuk
└── EDevletAuthenticationException  → 401  (edevlet paketinde)
```

**Neden ortak bir `ApplicationException` tabanı yok?** Planda soyut bir taban
sınıf ve her hatada sabit bir `errorCode` vardı. İkisi de yazılmadı:

- Taban sınıf, tek bir `@ExceptionHandler` yazma kolaylığı sağlıyordu; ama
  bunun karşılığında her hata aynı gövdeden geçtiği için hataya özel mesaj
  üretmek zorlaşıyordu. Yedi tane exception için yedi küçük handler yazmak,
  hepsini tek bir if/else zincirine sıkıştırmaktan daha okunur çıktı.
- `errorCode` alanı, arayüzün koda göre davranış değiştirmesi içindi. Arayüz
  hiçbir yerde koda bakmadı — durum kodu ve mesaj yetti. Kullanılmayan bir
  alanı her exception'da taşımak, onu doğru tutma yükümlülüğü getiriyordu.

## 3. GlobalExceptionHandler

`@RestControllerAdvice` ile tek noktadan yakalanıyor. Custom exception'ların
yanında, kullanıcıya alakasız bir hata gösterecek çerçeve hataları da
karşılanıyor:

| Yakalanan | Kod | Neden özel olarak ele alındı |
|---|---|---|
| `MethodArgumentNotValidException` | 400 | Alan hataları `alan: mesaj` biçiminde birleştirilip döner |
| `HttpMessageNotReadableException` | 400 | Bozuk JSON veya geçersiz enum değeri |
| `MethodArgumentTypeMismatchException` | 400 | URL'de UUID beklenen yere `abc` gelmesi |
| `IllegalArgumentException` | 400 | Java'nın ham mesajı (`No enum constant com.uab.backend.entity...`) iç paket yolunu ifşa ediyordu; temizlenip `Geçersiz değer: 'X'` olarak dönüyor |
| `InvalidDataAccessApiUsageException` | 400 | Zorunlu bir id null geldiğinde repository bunu fırlatıyor |
| `MaxUploadSizeExceededException` | 400 | Dosya sınırı aşılınca istek controller'a **hiç ulaşmıyor**; yakalanmasaydı kullanıcı 401/500 gibi alakasız bir hata görürdü |
| `DataIntegrityViolationException` | 409 | Yarış durumunda kontrolü atlatan unique constraint ihlali |
| `Throwable` | 500 | Son durak: log'a tam stack trace, ekrana genel mesaj |

`Throwable` handler'ı Spring'in kendi HTTP hatalarını (405, desteklenmeyen
medya tipi) **yutmaz**; onlar kendi durum kodlarıyla yanıtlanır.

## 4. Hata Yanıt Formatı

```java
public class ErrorResponse {
    private int status;              // HTTP durum kodu
    private String error;            // kodun kisa karsiligi, orn. "Not Found"
    private String message;          // kullaniciya gosterilecek asil metin
    private String path;             // hatanin olustugu URL
    private LocalDateTime timestamp;
}
```

```json
{
  "status": 404,
  "error": "Not Found",
  "message": "Belirtilen sınav bulunamadı.",
  "path": "/api/admin/exams/9c1f...",
  "timestamp": "2026-09-21T14:32:10"
}
```

Validation hataları için ayrı bir `fieldErrors` dizisi yok; alan hataları tek
bir `message` içinde `alan: mesaj; alan: mesaj` biçiminde birleştiriliyor.

## 5. HTTP Durum Kodu Haritası

| Durum | Senaryo |
|---|---|
| 400 Bad Request | Validation, bozuk gövde, geçersiz enum, dosya çok büyük, Excel bozuk |
| 401 Unauthorized | Token yok/geçersiz/süresi dolmuş, giriş bilgisi hatalı |
| 403 Forbidden | Rolü yetmeyen kullanıcı |
| 404 Not Found | Kayıt bulunamadı |
| 409 Conflict | Yinelenen kayıt (examCode, aynı sınav + aynı TC) |
| 429 Too Many Requests | Giriş kilidi veya hız sınırı |
| 500 Internal Server Error | Beklenmeyen sistem hatası |

Excel için 422 planlanmıştı, 400 kullanıldı: 422 ile 400 arasındaki ayrım
istemci tarafında hiçbir farklı davranışa yol açmıyordu, iki kodu tutarlı
ayırmaya çalışmak ise sürekli bir karar yükü getiriyordu.

## 6. Loglama Bağlantısı

- 4xx → `WARN`, kısa mesaj.
- 5xx → `ERROR`, tam stack trace.
- Kullanıcıya asla stack trace, SQL mesajı veya iç sınıf adı dönmez.

Hata loglarında istek bazlı bir korelasyon kimliği (MDC) **yok**; tek örnekli
bir kurulumda zaman damgası + yol ikilisi isteği bulmaya yetiyor. Dağıtık bir
kuruluma geçilirse eklenmesi gereken ilk şey bu olur.
