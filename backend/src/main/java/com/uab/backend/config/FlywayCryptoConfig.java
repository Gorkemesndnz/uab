package com.uab.backend.config;

import com.uab.backend.crypto.TcNoProtector;
import com.uab.backend.migration.V7__Drop_plain_tc_no;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Kripto anahtari gerektiren Java migration'larini Flyway'e tanitir.
 *
 * Flyway normalde migration siniflarini kendisi bulup kendisi uretir. Ama
 * V7 acik TC'leri silmeden once sifreli karsiliklarini yazmak zorunda ve
 * bunun icin anahtarlara ihtiyaci var; kendi urettigi bir nesneye anahtar
 * gecirmenin yolu yok.
 *
 * Burada migration'i Spring'in kurdugu TcNoProtector ile elle olusturup
 * Flyway'e veriyoruz. Boylece anahtarlar tek bir yerden (application.yaml /
 * ortam degiskenleri) okunuyor ve testte de uretimde de ayni sekilde
 * calisiyor -- migration'in ayrica ortam degiskeni okumasi gerekmiyor.
 */
@Configuration
public class FlywayCryptoConfig {

    @Bean
    public FlywayConfigurationCustomizer tcNoMigrationCustomizer(TcNoProtector tcNoProtector) {
        return configuration -> configuration.javaMigrations(
                new V7__Drop_plain_tc_no(tcNoProtector));
    }
}
