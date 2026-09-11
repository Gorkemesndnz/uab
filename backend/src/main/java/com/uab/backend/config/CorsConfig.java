package com.uab.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * CORS (Cross-Origin Resource Sharing) ayarları.
 *
 * Frontend (React, http://localhost:5173) ile backend (http://localhost:8080)
 * farklı port'larda çalışıyor. Tarayıcı bunları "farklı köken (origin)" sayar
 * ve güvenlik gereği izin verilmedikçe isteği engeller. Burada backend
 * "şu adreslerden gelen isteklere güveniyorum" demiş oluyor.
 *
 * İzin verilen adresler application.yaml'daki app.cors.allowed-origins
 * değerinden okunur; böylece üretim ortamında kod değiştirmeden
 * ortam değişkeni ile başka bir adres verilebilir.
 */
@Configuration
public class CorsConfig {

    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));

        // Cerezlerin caprazyerden gonderilebilmesi icin SART.
        //
        // Yenileme token'i HttpOnly cerezde tasiniyor ve frontend
        // (localhost:5173) ile backend (localhost:8080) farkli koken
        // sayiliyor. Bu bayrak olmadan tarayici cerezi HIC gondermez --
        // sessiz yenileme calismaz, kullanici 15 dakikada bir disari
        // atilir.
        //
        // Guvenli olmasinin sebebi: allowedOrigins yukarida ACIK ACIK
        // listeleniyor (yildiz DEGIL). Spring zaten yildiz ile
        // allowCredentials birlikte kullanilmasini reddediyor.
        configuration.setAllowCredentials(true);

        // Tarayıcının asıl istekten önce gönderdiği OPTIONS (preflight) sorusunun
        // cevabını 1 saat önbelleğe alsın -- her istekte tekrar sormasın.
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);

        return source;
    }
}
