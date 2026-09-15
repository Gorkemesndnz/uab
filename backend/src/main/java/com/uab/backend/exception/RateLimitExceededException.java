package com.uab.backend.exception;

/**
 * Bir ucun kisa surede cok fazla cagrilmasi halinde firlatilir.
 *
 * NEDEN GIRIS SINIRINDAN (TooManyLoginAttemptsException) AYRI BIR TIP:
 * ikisi farkli seyi olcuyor. Giris siniri BASARISIZ denemeleri sayiyor ve
 * "kim oldugunu bilmiyoruz" durumunda calisiyor. Bu ise BASARILI, yetkili
 * cagrilari sayiyor -- yani kullanicinin kim oldugunu biliyoruz ve yetkisi
 * de var; olctugumuz sey yetkinin KULLANIM HIZI.
 *
 * Ikisini tek tipte toplamak, ilerde birinin esigini degistirmek isteyen
 * birinin digerini farkinda olmadan degistirmesine yol acardi.
 */
public class RateLimitExceededException extends RuntimeException {

    public RateLimitExceededException(String message) {
        super(message);
    }
}
