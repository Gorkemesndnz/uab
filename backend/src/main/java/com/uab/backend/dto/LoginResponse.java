package com.uab.backend.dto;

public class LoginResponse {

    private String token;
    private String tcNo;
    private String role;

    public LoginResponse(String token, String tcNo, String role) {
        this.token = token;
        this.tcNo = tcNo;
        this.role = role;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getTcNo() {
        return tcNo;
    }

    public void setTcNo(String tcNo) {
        this.tcNo = tcNo;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }
}
