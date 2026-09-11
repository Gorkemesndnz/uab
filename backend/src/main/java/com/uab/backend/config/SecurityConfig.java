package com.uab.backend.config;

import com.uab.backend.security.JwtAccessDeniedHandler;
import com.uab.backend.security.JwtAuthenticationEntryPoint;
import com.uab.backend.security.JwtAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final JwtAccessDeniedHandler jwtAccessDeniedHandler;
    private final CorsConfigurationSource corsConfigurationSource;

    /**
     * HSTS yalnizca uretimde acilir (application-prod.yaml).
     *
     * Gelistirmede acik olsaydi tarayici localhost'u KALICI olarak HTTPS'e
     * zorlardi; http://localhost bir daha acilmaz ve geri almak icin
     * tarayici ayarlarindan kayit silmek gerekirdi.
     */
    @Value("${app.security.headers.hsts-enabled:false}")
    private boolean hstsEnabled;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                           JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
                           JwtAccessDeniedHandler jwtAccessDeniedHandler,
                           CorsConfigurationSource corsConfigurationSource) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.jwtAuthenticationEntryPoint = jwtAuthenticationEntryPoint;
        this.jwtAccessDeniedHandler = jwtAccessDeniedHandler;
        this.corsConfigurationSource = corsConfigurationSource;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(AbstractHttpConfigurer::disable)
                // Tarayiciya gonderilen guvenlik basliklari.
                //
                // Bunlarin ortak ozelligi: hicbiri kodumuzu degistirmiyor,
                // tarayiciya "su davranisa izin verme" diyor. Yani bir
                // acigi kapatmiyorlar, acigin somurulme yolunu kapatiyorlar.
                // Maliyeti sifira yakin oldugu icin en siki degerleri
                // seciyoruz; gevsetmek gerekirse sebebi buraya yazilmali.
                .headers(headers -> headers
                        // Tiklama hirsizligi (clickjacking): panelimiz
                        // saldirganin sayfasinda gorunmez bir cerceveye
                        // gomulup, kullaniciya farkinda olmadan kendi
                        // yetkisiyle dugmeye bastirilabilirdi. DENY = hicbir
                        // yerde cerceveye girme.
                        .frameOptions(frame -> frame.deny())
                        // Tarayici icerik turunu kendi tahmin etmesin.
                        // Tahmin etseydi JSON donduren bir uctan gelen
                        // icerigi "HTML olabilir" diye yorumlayip
                        // icindekini calistirabilirdi.
                        .contentTypeOptions(ctp -> {})
                        // Baska siteye gidildiginde adresimizi sizdirma.
                        // Adres satirinda TC yok, ama hangi panelde hangi
                        // kaydin uzerinde oldugumuz da disari cikmasin.
                        .referrerPolicy(referrer -> referrer.policy(
                                ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                        // CSP: frame-ancestors, X-Frame-Options'in modern
                        // karsiligi -- ikisini birden gonderiyoruz cunku
                        // eski tarayicilar CSP'yi, yeni tarayicilar
                        // X-Frame-Options'i yok sayabiliyor.
                        //
                        // default-src 'none': burasi bir API; yanitlarinin
                        // hicbir kaynak (script, stil, resim) yuklemesi
                        // gerekmiyor. Frontend ayri sunuluyor, bu politika
                        // ona uygulanmiyor.
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'none'; frame-ancestors 'none'"))
                        // HSTS: yalnizca uretimde. Sebep icin alanin
                        // uzerindeki nota bakin.
                        //
                        // Spring bu basligi varsayilan olarak ACIK getirir,
                        // bu yuzden gelistirmede ACIKCA kapatmak gerekiyor;
                        // "eklemezsek gonderilmez" degil, tersi.
                        .httpStrictTransportSecurity(hsts -> {
                            if (hstsEnabled) {
                                hsts.includeSubDomains(true).maxAgeInSeconds(31536000);
                            } else {
                                hsts.disable();
                            }
                        })
                )
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // Giris ucu acik olmak zorunda: henuz token yok.
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        // E-devlet donusu: henuz token yok, acik olmali.
                        .requestMatchers(HttpMethod.POST, "/api/auth/edevlet/login").permitAll()
                        // Yenileme ucu ACIK: henuz gecerli bir erisim
                        // token'i yok -- zaten onu almaya geliyor. Kimlik
                        // dogrulamasi cerezdeki yenileme token'iyla
                        // yapiliyor, Authorization basligiyla degil.
                        .requestMatchers(HttpMethod.POST, "/api/auth/refresh").permitAll()
                        // Cikis ucu ACIK DEGIL. Kimligi dogrulanmamis bir istegin
                        // iptal listesine kayit dusurebilmesi, saldirganin listeyi
                        // sisirmesine izin verirdi; ustelik iptal edilecek bir
                        // oturumu olmayanin cikis yapacak bir seyi de yok.
                        .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
                        .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/candidate/**").hasAuthority("ROLE_CANDIDATE")
                        .requestMatchers("/api/admin/**").hasAuthority("ROLE_ADMIN")
                        .anyRequest().authenticated()
                )
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler(jwtAccessDeniedHandler)
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
