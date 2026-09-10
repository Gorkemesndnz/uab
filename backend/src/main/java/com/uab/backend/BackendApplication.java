package com.uab.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Zamanlanmis gorevler acik: iptal edilmis token kayitlarinin suresi
 * gecenleri periyodik olarak temizlenir (bkz. TokenRevocationService).
 * Bu olmadan tablo her cikista bir satir daha alarak suresiz buyurdu.
 */
@SpringBootApplication
@EnableScheduling
public class BackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(BackendApplication.class, args);
    }

}
