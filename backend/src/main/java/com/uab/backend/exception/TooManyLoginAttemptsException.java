package com.uab.backend.exception;

/**
 * Ard arda cok fazla basarisiz giris denemesi yapildiginda firlatilir.
 *
 * Neden "sifre hatali"dan (InvalidCredentialsException) ayri bir tip:
 * ikisi farkli HTTP durum kodu donmeli. Sifre hatasi 401, bu ise 429
 * (Too Many Requests) -- istemci "sifreyi yanlis yazdim" ile "cok
 * denedim, beklemem gerekiyor" durumlarini ayirt edebilmeli, kullaniciya
 * da dogru mesaj gosterilebilmeli.
 */
public class TooManyLoginAttemptsException extends RuntimeException {

    public TooManyLoginAttemptsException(String message) {
        super(message);
    }
}
