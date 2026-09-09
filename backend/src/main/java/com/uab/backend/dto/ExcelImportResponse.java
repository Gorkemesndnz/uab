package com.uab.backend.dto;

import com.uab.backend.audit.Auditable;

import java.util.List;

public class ExcelImportResponse implements Auditable {

    private int totalRows;
    private int successCount;
    private int failureCount;
    private List<ExcelImportRowError> errors;

    public ExcelImportResponse(int totalRows, int successCount, int failureCount,
                                List<ExcelImportRowError> errors) {
        this.totalRows = totalRows;
        this.successCount = successCount;
        this.failureCount = failureCount;
        this.errors = errors;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public int getSuccessCount() {
        return successCount;
    }

    public int getFailureCount() {
        return failureCount;
    }

    public List<ExcelImportRowError> getErrors() {
        return errors;
    }

    /**
     * Denetim kaydinda ice aktarmanin ozeti. Her satir icin ayri kayit
     * yazilmiyor: 5.000 satirlik bir dosya denetim ekranini kullanilamaz hale
     * getirirdi. Onun yerine tek satirda "kac okundu, kac kaydedildi" duruyor;
     * kaydedilen sonuclarin kendisi zaten sonuc tablosunda gorunuyor.
     */
    @Override
    public String auditLabel() {
        return "Excel dosyasindan sonuc yukleme";
    }

    @Override
    public String auditChanges() {
        return "Okunan satir: " + totalRows
                + " | Kaydedilen: " + successCount
                + " | Hatali: " + failureCount;
    }
}
