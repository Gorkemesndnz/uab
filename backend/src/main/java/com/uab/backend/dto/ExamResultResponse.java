package com.uab.backend.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import com.uab.backend.audit.Auditable;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.UUID;

public class ExamResultResponse implements Auditable {

    private UUID id;
    private UUID examId;
    private String examName;
    private String examCode;
    private LocalDate examDate;
    private String candidateTcNo;
    private String candidateFullName;
    private String status;
    private String explanation;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public ExamResultResponse(UUID id, UUID examId, String examName, String examCode,
                               LocalDate examDate, String candidateTcNo,
                               String candidateFullName, String status, String explanation,
                               LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.examId = examId;
        this.examName = examName;
        this.examCode = examCode;
        this.examDate = examDate;
        this.candidateTcNo = candidateTcNo;
        this.candidateFullName = candidateFullName;
        this.status = status;
        this.explanation = explanation;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getExamId() {
        return examId;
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

    public String getCandidateTcNo() {
        return candidateTcNo;
    }

    public String getCandidateFullName() {
        return candidateFullName;
    }

    public String getStatus() {
        return status;
    }

    public String getExplanation() {
        return explanation;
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

    /**
     * Denetim kaydinda "kimin, hangi sinavdaki kaydi" bilgisi.
     * TC no maskelenir: denetim tablosu kalici, kimlik numarasini acik
     * tutmanin bir faydasi yok; ad + son iki hane zaten kimi kastettigimizi belirtir.
     */
    @Override
    public String auditLabel() {
        return candidateFullName + " (" + maskTcNo(candidateTcNo) + ") - " + examName;
    }

    private static String maskTcNo(String tcNo) {
        if (tcNo == null || tcNo.length() < 4) {
            return "***";
        }
        return "*".repeat(tcNo.length() - 2) + tcNo.substring(tcNo.length() - 2);
    }
}
