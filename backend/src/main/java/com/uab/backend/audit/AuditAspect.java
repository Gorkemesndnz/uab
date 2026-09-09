package com.uab.backend.audit;

import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * @Audited ile işaretlenmiş her metot başarıyla (hata fırlatmadan) tamamlandığında
 * devreye girer ve otomatik olarak bir audit_logs kaydı oluşturur.
 * Servis metotlarının içine "audit kaydı yaz" kodu tekrar tekrar yazılmaz.
 */
@Aspect
@Component
public class AuditAspect {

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

        auditService.record(
                null,
                actorUsername,
                audited.action(),
                audited.entityType(),
                entityId,
                buildDetail(audited, result),
                currentIpAddress()
        );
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

    private String getCurrentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return "SYSTEM";
        }
        return authentication.getName();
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

    private String extractEntityId(Object result, Object[] args) {
        String idFromResult = tryGetId(result);
        if (idFromResult != null) {
            return idFromResult;
        }
        if (args.length > 0 && args[0] != null) {
            String idFromFirstArg = tryGetId(args[0]);
            return idFromFirstArg != null ? idFromFirstArg : args[0].toString();
        }
        return Arrays.toString(args);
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
