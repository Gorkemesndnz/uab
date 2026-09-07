package com.uab.backend.dto;

public class ExcelImportRowError {

    private int rowNumber;
    private String reason;

    public ExcelImportRowError(int rowNumber, String reason) {
        this.rowNumber = rowNumber;
        this.reason = reason;
    }

    public int getRowNumber() {
        return rowNumber;
    }

    public String getReason() {
        return reason;
    }
}
