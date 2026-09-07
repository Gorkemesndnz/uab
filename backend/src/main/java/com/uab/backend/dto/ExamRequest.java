package com.uab.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public class ExamRequest {

    @NotBlank(message = "Sınav adı boş olamaz")
    @Size(max = 255, message = "Sınav adı en fazla 255 karakter olabilir")
    private String examName;

    @NotBlank(message = "Sınav kodu boş olamaz")
    @Size(max = 50, message = "Sınav kodu en fazla 50 karakter olabilir")
    private String examCode;

    @NotNull(message = "Sınav tarihi boş olamaz")
    private LocalDate examDate;

    // Boş bırakılabilir -- servis katmanında varsayılan ACTIVE atanır.
    // Geçerli değerler: ACTIVE, PASSIVE (bkz. ExamStatus)
    private String status;

    public String getExamName() {
        return examName;
    }

    public void setExamName(String examName) {
        this.examName = examName;
    }

    public String getExamCode() {
        return examCode;
    }

    public void setExamCode(String examCode) {
        this.examCode = examCode;
    }

    public LocalDate getExamDate() {
        return examDate;
    }

    public void setExamDate(LocalDate examDate) {
        this.examDate = examDate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
