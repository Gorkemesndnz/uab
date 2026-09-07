package com.uab.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public class ExamResultRequest {

    @NotNull(message = "Sınav id boş olamaz")
    private UUID examId;

    @NotBlank(message = "TC no boş olamaz")
    @Pattern(regexp = "\\d{11}", message = "TC no 11 haneli ve sadece rakamlardan oluşmalıdır")
    private String candidateTcNo;

    @NotBlank(message = "Aday adı boş olamaz")
    @Size(max = 200, message = "Aday adı en fazla 200 karakter olabilir")
    private String candidateFullName;

    // Boş bırakılabilir -- servis katmanında varsayılan PENDING atanır.
    // Geçerli değerler: PENDING, APPROVED, REJECTED (bkz. ResultStatus)
    private String status;

    private String explanation;

    public UUID getExamId() {
        return examId;
    }

    public void setExamId(UUID examId) {
        this.examId = examId;
    }

    public String getCandidateTcNo() {
        return candidateTcNo;
    }

    public void setCandidateTcNo(String candidateTcNo) {
        this.candidateTcNo = candidateTcNo;
    }

    public String getCandidateFullName() {
        return candidateFullName;
    }

    public void setCandidateFullName(String candidateFullName) {
        this.candidateFullName = candidateFullName;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getExplanation() {
        return explanation;
    }

    public void setExplanation(String explanation) {
        this.explanation = explanation;
    }
}
