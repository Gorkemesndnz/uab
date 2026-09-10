package com.uab.backend.audit;

import com.uab.backend.crypto.TcNoProtector;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;

/**
 * @Audited ile işaretlenmiş her metot başarıyla (hata fırlatmadan) tamamlandığında
 * devreye girer ve otomatik olarak bir audit_logs kaydı oluşturur.
 * Servis metotlarının içine "audit kaydı yaz" kodu tekrar tekrar yazılmaz.
 */
@Aspect
@Component
public class AuditAspect {

    private static final Logger log = LoggerFactory.getLogger(AuditAspect.class);

    /** Vekil sunucu arkasinda gercek istemci IP'si bu baslikta gelir. */
    private static final String FORWARDED_HEADER = "X-Forwarded-For";

    private final AuditService auditService;

    public AuditAspect(AuditService auditService) {
        this.auditService = auditService;
    }

    @AfterReturning(pointcut = "@annotation(audited)", returning = "result")
    public void logAfterMethod(JoinPoint joinPoint, Audited audited, Object result) {

        String actorUsername = getCurrentUsername();
        String entityId = extractEntityId(result, joinPoint.getArgs());

        try {
            auditService.record(
                    null,
                    actorUsername,
                    audited.action(),
                    audited.entityType(),
                    entityId,
                    buildDetail(audited, result),
                    currentIpAddress()
            );
        } catch (RuntimeException e) {
            // Denetim kaydi yazilamadi diye yoneticinin asil islemi geri
            // alinmamali: sinav kaydedildiyse kaydedilmis olarak kalsin.
            // Kaybi sessizce gecistirmiyoruz -- ayni iz uygulama log'una
            // (ve audit.log dosyasina) hata seviyesinde dusuyor.
            log.error("Denetim kaydi yazilamadi: action={} entityType={} actor={}",
                    audited.action(), audited.entityType(), actorUsername, e);
        }
    }

    /**
     * Denetim ekranında okunacak açıklama.
     *
     * Önceden buraya "ExamResultService.update(..) çağrıldı" yazılıyordu; bu,
     * yöneticiye hangi sınavın ya da hangi adayın kaydının değiştiğini
     * söylemediği için pratikte işe yaramıyordu. Artık sonuç nesnesi kendini
     * tanıtabiliyorsa (Auditable) onun etiketi kullanılıyor.
     */
    private String buildDetail(Audited audited, Object result) {
        Auditable auditable = result instanceof Auditable a ? a : null;

        String label = auditable != null ? auditable.auditLabel() : null;
        String subject = label == null || label.isBlank()
                ? entityTypeLabel(audited.entityType())
                : label;

        String detail = actionVerb(audited.action()) + ": " + subject;

        // Hangi alanin neyden neye degistigini servis hesaplayip yaniti isaretler;
        // aspect burada sadece hazir metni ekler, varlik tiplerini bilmek zorunda kalmaz.
        String changes = auditable != null ? auditable.auditChanges() : null;
        if (changes != null && !changes.isBlank()) {
            detail = detail + " | " + changes;
        }
        return detail;
    }

    private String actionVerb(String action) {
        return switch (action) {
            case "CREATE" -> "Olusturuldu";
            case "UPDATE" -> "Guncellendi";
            case "DELETE" -> "Silindi";
            case "IMPORT" -> "Ice aktarildi";
            case "VIEW_TC" -> "TC goruntulendi";
            default -> action;
        };
    }

    private String entityTypeLabel(String entityType) {
        return switch (entityType) {
            case "Exam" -> "sinav kaydi";
            case "ExamResult" -> "sinav sonucu";
            default -> entityType;
        };
    }

    /**
     * Islemi yapan yoneticinin denetim kaydina yazilacak kimligi.
     *
     * SecurityContext'teki kullanici adi TC kimlik numarasidir ve buraya ACIK
     * yazilmaz: audit_logs kalici bir tablo, her yonetici isleminde bir satir
     * uretiyor. TC acik yazilsaydi asil tablodaki sifrelemenin anlami kalmaz,
     * kimlik numaralari ayni veritabaninda sifresiz durur olurdu.
     *
     * Maskeli deger yoneticiyi ayirt etmeye yetiyor; "tam olarak kim" sorusu
     * gerektiginde users tablosundaki parmak izi uzerinden cevaplanir.
     */
    private String getCurrentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return "SYSTEM";
        }
        return maskIfTcNo(authentication.getName());
    }

    /**
     * Deger bir TC kimlik numarasi gorunumundeyse maskeler, degilse oldugu
     * gibi birakir.
     *
     * Kosul bilincli olarak dar: gercek kullanicilar TC ile giris yapiyor,
     * dolayisiyla korunmasi gereken durum bu. Testlerde ve ileride e-devlet
     * disi bir kimlik kullanilirsa (servis hesabi, sistem kullanicisi) o
     * degerler okunabilir kalmali -- hepsini yildizlamak denetim kaydini
     * kimin yaptigi belirsiz hale getirirdi.
     */
    static String maskIfTcNo(String username) {
        if (username == null || username.isBlank()) {
            return "SYSTEM";
        }
        if (username.length() != 11 || !username.chars().allMatch(Character::isDigit)) {
            return username;
        }
        return TcNoProtector.mask(username);
    }

    /**
     * İsteği yapan istemcinin IP'si. Zamanlanmış görev gibi HTTP isteği
     * olmayan bağlamlarda null döner; o durumda kayıtta IP tutulmaz.
     */
    private String currentIpAddress() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        HttpServletRequest request = attributes.getRequest();
        String forwarded = request.getHeader(FORWARDED_HEADER);
        if (forwarded != null && !forwarded.isBlank()) {
            // Baslik "istemci, vekil1, vekil2" seklinde zincir tutar; ilki gercek istemcidir.
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    /** entity_id sutununun genisligi; uzun degerler burada kesilir. */
    private static final int MAX_ENTITY_ID_LENGTH = 100;

    private String extractEntityId(Object result, Object[] args) {
        String idFromResult = tryGetId(result);
        if (idFromResult != null) {
            return truncate(idFromResult);
        }
        if (args.length > 0 && args[0] != null) {
            String idFromFirstArg = tryGetId(args[0]);
            if (idFromFirstArg != null) {
                return truncate(idFromFirstArg);
            }
            // Parametre bir id degilse (ornegin Excel ice aktarmada MultipartFile)
            // toString() cikti olarak anlamsiz, ustelik sutuna sigmayacak kadar
            // uzun olabiliyor. Boyle durumda kimlik yazmiyoruz: denetim satirinin
            // asil bilgisi zaten aciklama alaninda.
            return null;
        }
        return null;
    }

    /**
     * Denetim kaydi yazilamazsa asil islem de geri alinirdi. Bir yonetici
     * islemi, kimlik alani sutuna sigmadi diye basarisiz olmamali.
     */
    private String truncate(String value) {
        if (value == null || value.length() <= MAX_ENTITY_ID_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_ENTITY_ID_LENGTH);
    }

    /**
     * result/parametre bir UUID ise direkt onu, bir DTO ise (getId() metodu varsa)
     * onun döndürdüğü değeri kullanır. İkisi de mümkün değilse null döner.
     */
    private String tryGetId(Object candidate) {
        if (candidate == null) {
            return null;
        }
        if (candidate instanceof java.util.UUID) {
            return candidate.toString();
        }
        try {
            Method getId = candidate.getClass().getMethod("getId");
            Object id = getId.invoke(candidate);
            return id != null ? id.toString() : null;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
