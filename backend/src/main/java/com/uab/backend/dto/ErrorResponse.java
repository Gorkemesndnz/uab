package com.uab.backend.dto;

import java.time.LocalDateTime;

public class ErrorResponse {
    private int status;//http durum kodu (status code)
    private String error;//o kodun kısa okuyucusu (short description) örneğin "Not Found"
    private String message;//Bizim exceptiona yazdığımız asıl açıklama metni
    private String path;//hatanın oluştuğu url, hatanın yolu
    private LocalDateTime timestamp;// hatanın ne zaman oluştuğunu gösteren tarih/saat

    public int getStatus() {
        return status;
    }

    public void setStatus(int status) {
        this.status = status;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }
}
