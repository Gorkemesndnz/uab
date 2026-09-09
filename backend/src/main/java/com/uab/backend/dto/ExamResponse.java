package com.uab.backend.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import com.uab.backend.audit.Auditable;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.UUID;

public class ExamResponse implements Auditable {

    private UUID id;
    private String examName;
    private String examCode;
    private LocalDate examDate;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public ExamResponse(UUID id, String examName, String examCode, LocalDate examDate,
                         String status, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.examName = examName;
        this.examCode = examCode;
        this.examDate = examDate;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getExamName() {
        return examName;
    }

    public String getExamCode() {
        return examCode;
    }

    public LocalDate getExamDate() {
        return examDate;
    }

    public String getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }


    /**
     * Denetim kaydina yazilacak "hangi alan neyden neye degisti" ozeti.
     * Servis doldurur, AuditAspect okur. Istemciye gonderilmez: denetim
     * bilgisi API yanitinin bir parcasi degil, ic isleyisin notu.
     */
    @JsonIgnore
    private String auditChanges;

    public void setAuditChanges(String auditChanges) {
        this.auditChanges = auditChanges;
    }

    @Override
    public String auditChanges() {
        return auditChanges;
    }

    /** Denetim kaydinda sinav adi ve kodu birlikte gosterilir; ad tek basina benzersiz degil. */
    @Override
    public String auditLabel() {
        return examName + " (" + examCode + ")";
    }
}
