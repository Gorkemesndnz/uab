package com.uab.backend.audit;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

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
                joinPoint.getSignature().toShortString() + " çağrıldı",
                null
        );
    }

    private String getCurrentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return "SYSTEM";
        }
        return authentication.getName();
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
