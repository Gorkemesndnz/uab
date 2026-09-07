package com.uab.backend.dto;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Denetim kaydının istemciye dönen hâli.
 * Entity doğrudan döndürülmüyor: audit kayıtları salt okunur olduğu için
 * yanıt sözleşmesini veritabanı şemasından ayrı tutuyoruz.
 */
public class AuditLogResponse {

    private UUID id;
    private UUID actorUserId;
    private String actorUsername;
    private String action;
    private String entityType;
    private String entityId;
    private String detail;
    private LocalDateTime occurredAt;
    private String ipAddress;

    public AuditLogResponse() {
    }

    public AuditLogResponse(UUID id, UUID actorUserId, String actorUsername, String action,
                            String entityType, String entityId, String detail,
                            LocalDateTime occurredAt, String ipAddress) {
        this.id = id;
        this.actorUserId = actorUserId;
        this.actorUsername = actorUsername;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.detail = detail;
        this.occurredAt = occurredAt;
        this.ipAddress = ipAddress;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getActorUserId() {
        return actorUserId;
    }

    public void setActorUserId(UUID actorUserId) {
        this.actorUserId = actorUserId;
    }

    public String getActorUsername() {
        return actorUsername;
    }

    public void setActorUsername(String actorUsername) {
        this.actorUsername = actorUsername;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getEntityType() {
        return entityType;
    }

    public void setEntityType(String entityType) {
        this.entityType = entityType;
    }

    public String getEntityId() {
        return entityId;
    }

    public void setEntityId(String entityId) {
        this.entityId = entityId;
    }

    public String getDetail() {
        return detail;
    }

    public void setDetail(String detail) {
        this.detail = detail;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(LocalDateTime occurredAt) {
        this.occurredAt = occurredAt;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }
}
