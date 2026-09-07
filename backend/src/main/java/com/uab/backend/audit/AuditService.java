package com.uab.backend.audit;

import com.uab.backend.entity.AuditLog;
import com.uab.backend.repository.AuditLogRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class AuditService {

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
    }
}
