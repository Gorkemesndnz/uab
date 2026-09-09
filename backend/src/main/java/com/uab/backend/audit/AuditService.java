package com.uab.backend.audit;

import com.uab.backend.entity.AuditLog;
import com.uab.backend.repository.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class AuditService {

    /**
     * Denetim olaylari ayri bir "AUDIT" kanalindan gecer. Boylece logback
     * tarafinda bu kanal kendi dosyasina yonlendirilebiliyor ve denetim izi
     * uygulamanin geri kalan gurultusuyle ayni dosyada kaybolmuyor.
     */
    private static final Logger auditLog = LoggerFactory.getLogger("AUDIT");

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void record(UUID actorUserId, String actorUsername, String action,
                        String entityType, String entityId, String detail, String ipAddress) {

        AuditLog log = new AuditLog();
        log.setActorUserId(actorUserId);
        log.setActorUsername(actorUsername);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetail(detail);
        log.setOccurredAt(LocalDateTime.now());
        log.setIpAddress(ipAddress);

        auditLogRepository.save(log);

        // Tabloya ek olarak dosyaya da yaziliyor: veritabanina erisimi olmayan
        // biri (sistem yoneticisi) denetim izini sunucudaki log dosyasindan
        // takip edebilsin diye. Alanlar "|" ile ayrilir, bos olanlar "-" gecer;
        // boylece satirlar sabit duzende kalir ve grep ile aranabilir.
        auditLog.info("{} | kullanici={} | kayit={} | id={} | ip={} | {}",
                action,
                blankToDash(actorUsername),
                blankToDash(entityType),
                blankToDash(entityId),
                blankToDash(ipAddress),
                blankToDash(detail));
    }

    private String blankToDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }
}
