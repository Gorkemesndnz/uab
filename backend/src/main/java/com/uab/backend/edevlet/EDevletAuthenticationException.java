package com.uab.backend.edevlet;

/**
 * E-devlet dogrulamasi basarisiz oldugunda firlatilir.
 *
 * MESAJDA ASLA TC, TOKEN YA DA E-DEVLET'IN HAM YANITI OLMAMALI. Bu metin
 * hem log'a duser hem istemciye gider; ikisi de kimlik bilgisi birakmak
 * istemedigimiz yerler. Sebep detayi gerekiyorsa cause olarak tasinir ve
 * o da yalnizca sunucu tarafinda kalir.
 */
public class EDevletAuthenticationException extends RuntimeException {

    public EDevletAuthenticationException(String message) {
        super(message);
    }

    public EDevletAuthenticationException(String message, Throwable cause) {
        super(message, cause);
    }
}
