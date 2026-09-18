package com.uab.backend.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

/**
 * Yenileme token'ini tasiyan cerezin tek sorumlusu.
 *
 * NEDEN AYRI BIR SINIF: bu cerezin dort ayari da tek tek guvenlik
 * karari. Dagitik yazilsalardi biri unutulur ya da bir yerde farkli
 * verilirdi; hepsi burada, gerekcesiyle birlikte duruyor.
 *
 * NEDEN CEREZ, NEDEN localStorage DEGIL: localStorage'i JavaScript
 * okuyabilir. Sayfada herhangi bir XSS acigi olsa saldirgan uzun omurlu
 * token'i dogrudan okurdu -- yani uzun omurlu bir token'i calinabilir
 * yere koymak, korumayi tersine cevirirdi. HttpOnly cerezi JavaScript
 * HIC goremez; XSS olsa bile token okunamaz.
 */
@Component
public class RefreshTokenCookie {

    /** Cerez adi. */
    public static final String AD = "uab_refresh";

    /**
     * Cerezin gonderilecegi tek yol.
     *
     * Path kisiti onemli: cerez yalnizca yenileme ucuna gider, her
     * istekte tasinmaz. Boylece token'in aga ciktigi yuzey, gunde birkac
     * yenileme istegine iner.
     */
    public static final String YOL = "/api/auth/refresh";

    /**
     * Secure bayragi: cerez yalnizca HTTPS uzerinden gonderilsin.
     *
     * Uretimde ACIK olmali. Gelistirmede kapali, cunku yerel ortam
     * http://localhost uzerinden calisiyor ve Secure acikken tarayici
     * cerezi hic gondermez -- yenileme sessizce calismaz hale gelirdi.
     */
    @Value("${app.security.cookie.secure:false}")
    private boolean secure;

    /**
     * Tarayiciya verilecek cerez.
     *
     * SameSite=Strict, CSRF korumasinin buradaki karsiligi: cerez
     * yalnizca kullanici BIZIM sitemizdeyken gonderilir. Saldirganin
     * sayfasindan bizim yenileme ucumuza atilan bir istekte tarayici
     * cerezi EKLEMEZ, dolayisiyla o istek yeni token alamaz.
     *
     * Strict'i secebilmemizin sebebi bu ucun disaridan baglanti ile
     * gelinen bir sayfa olmamasi; kullanici hicbir zaman baska bir
     * siteden tiklayip buraya gelmiyor.
     */
    public ResponseCookie olustur(String token, Duration omur) {
        return ResponseCookie.from(AD, token)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(YOL)
                .maxAge(omur)
                .build();
    }

    /**
     * Cerezi silen cerez.
     *
     * maxAge=0 tarayiciya "bunu hemen unut" der. Silme cerezinin diger
     * butun ayarlari olusturulanla AYNI olmali -- ozellikle path; farkli
     * olursa tarayici bunu baska bir cerez sayar ve asil cerez yerinde
     * kalir.
     */
    public ResponseCookie sil() {
        return ResponseCookie.from(AD, "")
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(YOL)
                .maxAge(0)
                .build();
    }

    /** Istekteki yenileme cerezini okur. */
    public Optional<String> oku(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return Optional.empty();
        }
        return Arrays.stream(request.getCookies())
                .filter(cerez -> AD.equals(cerez.getName()))
                .map(jakarta.servlet.http.Cookie::getValue)
                .filter(deger -> deger != null && !deger.isBlank())
                .findFirst();
    }
}
