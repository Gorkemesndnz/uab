package com.uab.backend.exception;

import com.uab.backend.dto.ErrorResponse;
import com.uab.backend.edevlet.EDevletAuthenticationException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

@RestControllerAdvice //"Bu sınıf, projedeki TÜM controller'lardan fırlatılan exception'ları dinlesin/yakalasın.
// " Yani tek bir controller'a değil, tüm API'ye bağlı çalışır.
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Excel ice aktarmada dosyanin tamamini gecersiz kilan hatalar.
     * Mesaj bilincli olarak yoneticiye gosterilmek uzere yazildigi icin
     * oldugu gibi iletilir.
     */
    @ExceptionHandler(ExcelImportException.class)
    public ResponseEntity<ErrorResponse> handleExcelImport(
            ExcelImportException ex, HttpServletRequest request) {

        return badRequest(ex.getMessage(), request);
    }

    /**
     * Yuklenen dosya multipart sinirini asinca Spring bunu firlatir. Varsayilan
     * davranista istek controller'a hic ulasmadigi icin kullanici 401/500 gibi
     * alakasiz bir hata gorurdu.
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSize(
            MaxUploadSizeExceededException ex, HttpServletRequest request) {

        return badRequest("Dosya cok buyuk. Lutfen daha kucuk bir dosya secin "
                + "veya kayitlari birden fazla dosyaya bolun.", request);
    }

    @ExceptionHandler(ResourceNotFoundException.class)   //bu metoda özel bir annotation, "bu metot, spesifik olarak ResourceNotFoundException tipindeki hataları yakalasın" diyor.
    // Projenin herhangi bir yerinde throw new ResourceNotFoundException(...) çalıştığında, Spring otomatik olarak bu metodu çağırır.
    public ResponseEntity<ErrorResponse> handleResourceNotFound(
            ResourceNotFoundException ex, HttpServletRequest request) {

        ErrorResponse body = new ErrorResponse();
        body.setStatus(HttpStatus.NOT_FOUND.value());
        body.setError(HttpStatus.NOT_FOUND.getReasonPhrase());
        body.setMessage(ex.getMessage());
        body.setPath(request.getRequestURI());
        body.setTimestamp(LocalDateTime.now());

        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ErrorResponse> handleDuplicateResource(
            DuplicateResourceException ex, HttpServletRequest request) {

        ErrorResponse body = new ErrorResponse();
        body.setStatus(HttpStatus.CONFLICT.value());
        body.setError(HttpStatus.CONFLICT.getReasonPhrase());
        body.setMessage(ex.getMessage());
        body.setPath(request.getRequestURI());
        body.setTimestamp(LocalDateTime.now());

        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleInvalidCredentials(
            InvalidCredentialsException ex, HttpServletRequest request) {

        ErrorResponse body = new ErrorResponse();
        body.setStatus(HttpStatus.UNAUTHORIZED.value());
        body.setError(HttpStatus.UNAUTHORIZED.getReasonPhrase());
        body.setMessage(ex.getMessage());
        body.setPath(request.getRequestURI());
        body.setTimestamp(LocalDateTime.now());

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body);
    }

    /**
     * E-devlet dogrulamasi basarisiz.
     *
     * 401 doner: sifreli giristeki basarisiz dogrulamayla ayni anlam.
     * Mesaj EDevletAuthenticationException'dan geliyor ve o siniftaki
     * kural geregi TC, dogrulama kodu ya da e-devlet'in ham yaniti icermez.
     */
    @ExceptionHandler(EDevletAuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleEDevletAuth(
            EDevletAuthenticationException ex, HttpServletRequest request) {

        ErrorResponse body = new ErrorResponse();
        body.setStatus(HttpStatus.UNAUTHORIZED.value());
        body.setError(HttpStatus.UNAUTHORIZED.getReasonPhrase());
        body.setMessage(ex.getMessage());
        body.setPath(request.getRequestURI());
        body.setTimestamp(LocalDateTime.now());

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body);
    }

    /**
     * Ard arda cok fazla basarisiz giris denemesi.
     *
     * 401 degil 429 donuyor: istemci "sifreyi yanlis yazdim" ile "cok
     * denedim, beklemem gerekiyor" durumlarini ayirt edebilmeli. Frontend
     * de bu ikisine farkli mesaj gosteriyor.
     */
    @ExceptionHandler(TooManyLoginAttemptsException.class)
    public ResponseEntity<ErrorResponse> handleTooManyLoginAttempts(
            TooManyLoginAttemptsException ex, HttpServletRequest request) {

        ErrorResponse body = new ErrorResponse();
        body.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        body.setError(HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase());
        body.setMessage(ex.getMessage());
        body.setPath(request.getRequestURI());
        body.setTimestamp(LocalDateTime.now());

        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(body);
    }

    /**
     * Hiz siniri asildi.
     *
     * Giris siniriyla ayni durum kodunu (429) donuyor ama ayri bir
     * yakalayici: ikisi farkli seyi olcuyor ve mesajlari farkli.
     */
    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ErrorResponse> handleRateLimitExceeded(
            RateLimitExceededException ex, HttpServletRequest request) {

        ErrorResponse body = new ErrorResponse();
        body.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        body.setError(HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase());
        body.setMessage(ex.getMessage());
        body.setPath(request.getRequestURI());
        body.setTimestamp(LocalDateTime.now());

        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(body);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(
            DataIntegrityViolationException ex, HttpServletRequest request) {

        ErrorResponse body = new ErrorResponse();
        body.setStatus(HttpStatus.CONFLICT.value());
        body.setError(HttpStatus.CONFLICT.getReasonPhrase());
        body.setMessage("Bu kayıt başka kayıtlar tarafından kullanıldığı için işlem yapılamadı");
        body.setPath(request.getRequestURI());
        body.setTimestamp(LocalDateTime.now());

        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    /**
     * @Valid ile işaretlenmiş DTO'daki kısıtlar (NotBlank, Pattern, Size...) ihlal edilince.
     * Hangi alanların neden geçersiz olduğunu tek tek mesajda toplar.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationError(
            MethodArgumentNotValidException ex, HttpServletRequest request) {

        String details = ex.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .collect(Collectors.joining("; "));

        return badRequest(details.isBlank() ? "Gönderilen veri geçersiz" : details, request);
    }

    /**
     * Gövde hiç okunamadığında: bozuk JSON, geçersiz enum değeri
     * (örn. status: "BOYLE_BIR_STATUS_YOK"), yanlış tipte alan vb.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(
            HttpMessageNotReadableException ex, HttpServletRequest request) {

        return badRequest("İstek gövdesi okunamadı — JSON formatını ve alan değerlerini kontrol edin", request);
    }

    /**
     * URL'deki parametre beklenen tipe çevrilemediğinde (örn. UUID beklenen yere "abc" gelmesi).
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {

        return badRequest("'" + ex.getName() + "' parametresi geçersiz formatta", request);
    }

    /**
     * Geçersiz enum değeri servis katmanında valueOf ile çevrilmeye çalışıldığında
     * (örn. Excel import satırında hatalı status) IllegalArgumentException fırlar.
     * Java'nın ham mesajı iç paket/sınıf yolunu ifşa ettiği için ("No enum constant
     * com.uab.backend.entity.ExamStatus.X") temizlenip kullanıcıya sadeleştirilmiş
     * bir mesaj döndürülür.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(
            IllegalArgumentException ex, HttpServletRequest request) {

        String rawMessage = ex.getMessage();

        if (rawMessage != null && rawMessage.startsWith("No enum constant")) {
            String invalidValue = rawMessage.substring(rawMessage.lastIndexOf('.') + 1);
            return badRequest("Geçersiz değer: '" + invalidValue + "'", request);
        }

        return badRequest(rawMessage != null ? rawMessage : "Geçersiz değer", request);
    }

    /**
     * Zorunlu bir id null geldiğinde repository katmanı bu hatayı fırlatır
     * (örn. examId gönderilmeden sonuç oluşturma denemesi).
     */
    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    public ResponseEntity<ErrorResponse> handleInvalidDataAccess(
            InvalidDataAccessApiUsageException ex, HttpServletRequest request) {

        return badRequest("Zorunlu bir alan eksik veya geçersiz", request);
    }

    /**
     * Yakalanmamis her sey icin son durak. Yiginin ic detayini (sinif adlari,
     * dosya yollari, SQL parcalari) kullaniciya gostermek hem anlamsiz hem de
     * bilgi sizmasi; log'a tam haliyle yaziyoruz, ekrana genel mesaj veriyoruz.
     *
     * Spring'in kendi HTTP hatalari (405 Method Not Allowed, 404, desteklenmeyen
     * medya tipi...) bu yoldan GECMEZ: ErrorResponse arayuzunu uygulayan bu
     * istisnalar Spring'in kendi isleyicisi tarafindan dogru durum koduyla
     * yanitlanir. Asagidaki @ExceptionHandler(Throwable.class) daha genel oldugu
     * icin Spring once daha ozel olan kendi isleyicisini secer.
     */
    @ExceptionHandler(Throwable.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(
            Throwable ex, HttpServletRequest request) throws Throwable {

        // Spring'in kendi HTTP hatalari (405 Method Not Allowed, 404, desteklenmeyen
        // medya tipi...) ErrorResponse arayuzunu uygular ve dogru durum koduyla
        // yanitlanmalari gerekir. @ExceptionHandler daha ozel oldugu icin Spring
        // onlari da buraya yonlendiriyor; yeniden firlatarak cerceveye geri
        // veriyoruz ki 405 iken 500 gorunmesinler.
        if (ex instanceof org.springframework.web.ErrorResponse) {
            throw ex;
        }

        log.error("Beklenmeyen hata: {}", request.getRequestURI(), ex);

        ErrorResponse body = new ErrorResponse();
        body.setStatus(HttpStatus.INTERNAL_SERVER_ERROR.value());
        body.setError(HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
        body.setMessage("Beklenmeyen bir hata olustu. Sorun devam ederse sistem yoneticisine basvurun.");
        body.setPath(request.getRequestURI());
        body.setTimestamp(LocalDateTime.now());

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }

    private ResponseEntity<ErrorResponse> badRequest(String message, HttpServletRequest request) {
        ErrorResponse body = new ErrorResponse();
        body.setStatus(HttpStatus.BAD_REQUEST.value());
        body.setError(HttpStatus.BAD_REQUEST.getReasonPhrase());
        body.setMessage(message);
        body.setPath(request.getRequestURI());
        body.setTimestamp(LocalDateTime.now());

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }
}