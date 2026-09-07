package com.uab.backend.dto;

import java.util.List;

public class ExcelImportResponse {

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
}
