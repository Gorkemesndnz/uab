package com.uab.backend.audit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Component
public class AuthAuditEventListener {

    private final AuditService auditService;

    public AuthAuditEventListener(AuditService auditService) {
        this.auditService = auditService;
    }

    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) {
        UserDetails principal = (UserDetails) event.getAuthentication().getPrincipal();

        auditService.record(
                null,
                principal.getUsername(),
                "LOGIN_SUCCESS",
                "User",
                principal.getUsername(),
                "Giriş başarılı",
                getClientIp()
        );
    }

    @EventListener
    public void onFailure(AbstractAuthenticationFailureEvent event) {
        String attemptedUsername = String.valueOf(event.getAuthentication().getPrincipal());

        auditService.record(
                null,
                attemptedUsername,
                "LOGIN_FAILURE",
                "User",
                attemptedUsername,
                "Giriş başarısız: " + event.getException().getMessage(),
                getClientIp()
        );
    }

    private String getClientIp() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();

        if (attrs == null) {
            return null;
        }

        HttpServletRequest request = attrs.getRequest();
        return request.getRemoteAddr();
    }
}
