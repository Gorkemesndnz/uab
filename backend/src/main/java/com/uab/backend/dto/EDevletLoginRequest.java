package com.uab.backend.dto;

/**
 * E-devlet donusunde gelen dogrulama kodu.
 *
 * DIKKAT: authorizationCode bir KIMLIK BILGISIDIR. Loglanmaz, denetim
 * kaydina yazilmaz, hata mesajina konmaz. toString() bilincli olarak
 * degeri yazmaz -- bu nesne bir hata ayiklama ciktisina dusse bile kod
 * duz metin gorunmesin.
 */
public class EDevletLoginRequest {

    private String authorizationCode;

    public String getAuthorizationCode() {
        return authorizationCode;
    }

    public void setAuthorizationCode(String authorizationCode) {
        this.authorizationCode = authorizationCode;
    }

    @Override
    public String toString() {
        return "EDevletLoginRequest[authorizationCode=***]";
    }
}
