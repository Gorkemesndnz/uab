package com.uab.backend.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Giris deneme sinirinin uctan uca dogrulanmasi.
 *
 * LoginAttemptServiceTest sayacin kendi mantigina bakiyor. Buradaki soru
 * farkli: gercek bir HTTP istegi zinciri sonunda kullanici GERCEKTEN
 * durduruluyor mu, dogru durum kodu donuyor mu, ve kilitliyken DOGRU sifre
 * bile kabul edilmiyor mu.
 *
 * Son madde onemli: kilit yalnizca yanlis sifreleri durduruyorsa, saldirgan
 * dogru sifreyi buldugu anda kilidi asardi -- yani koruma tam da ise
 * yaramasi gereken anda devre disi kalirdi.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class LoginThrottlingIntegrationTest {

    /** V2 ile gelen admin (bkz. README > Test Kullanicilari). */
    private static final String ADMIN_TC = "11111111111";
    private static final String ADMIN_SIFRE = "111111111";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> "test-ortami-icin-en-az-32-karakter-uzunlugunda-gizli-anahtar");
        registry.add("app.jwt.expiration-ms", () -> "3600000");
        registry.add("app.crypto.tc-search-key", () -> "dGVzdC10Yy1hcmFtYS1hbmFodGFyaS0zMi1iYXl0ISE=");
        registry.add("app.crypto.tc-cipher-key", () -> "dGVzdC10Yy1zaWZyZWxlbWUtYW5haHRhcmktMzJiISE=");

        // Esikleri testte dar tutuyoruz: 20 istek atmadan davranisi gorelim.
        registry.add("app.security.login.max-account-failures", () -> "3");
        registry.add("app.security.login.max-ip-failures", () -> "50");
        registry.add("app.security.login.lock-minutes", () -> "15");
    }

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private LoginAttemptService loginAttemptService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        // Testler ayni Spring baglamini paylasiyor ve sayac bellekte duruyor;
        // onceki testin biriktirdigi denemeler bu testi etkilemesin.
        loginAttemptService.clearAll();
    }

    private org.springframework.test.web.servlet.ResultActions girisDene(
            String tcNo, String sifre) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType("application/json")
                .content("{\"tcNo\":\"" + tcNo + "\",\"password\":\"" + sifre + "\"}"));
    }

    /**
     * Esik altindaki hatali denemeler normal 401 donmeli -- koruma gunluk
     * kullanimi engellememeli.
     */
    @Test
    void esikAltindaHataliSifre_401Doner() throws Exception {
        girisDene(ADMIN_TC, "yanlis-sifre").andExpect(status().isUnauthorized());
        girisDene(ADMIN_TC, "yanlis-sifre").andExpect(status().isUnauthorized());
    }

    /**
     * Asil koruma: esik asilinca istek 429 ile durdurulmali.
     */
    @Test
    void esikAsilinca_429Doner() throws Exception {
        for (int i = 0; i < 3; i++) {
            girisDene(ADMIN_TC, "yanlis-sifre").andExpect(status().isUnauthorized());
        }

        girisDene(ADMIN_TC, "yanlis-sifre")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("Çok fazla hatalı giriş")));
    }

    /**
     * KRITIK: kilitliyken DOGRU sifre de kabul edilmemeli.
     *
     * Aksi halde saldirgan dogru sifreyi buldugu anda kilit devre disi
     * kalirdi -- koruma, tam da ise yaramasi gereken anda cokerdi.
     */
    @Test
    void kilitliyken_dogruSifreDeReddedilir() throws Exception {
        for (int i = 0; i < 3; i++) {
            girisDene(ADMIN_TC, "yanlis-sifre");
        }

        girisDene(ADMIN_TC, ADMIN_SIFRE)
                .andExpect(status().isTooManyRequests());
    }

    /**
     * Bir hesabin kilitlenmesi baska hesabi disarida birakmamali.
     * (IP esigi bu testte genis birakildi ki hesap sayacini olcebilelim.)
     */
    @Test
    void birHesapKilitliyken_baskaHesapGirebilir() throws Exception {
        for (int i = 0; i < 3; i++) {
            girisDene("45678901234", "yanlis-sifre");
        }

        // Kilitlenen hesap disarida.
        girisDene("45678901234", "yanlis-sifre")
                .andExpect(status().isTooManyRequests());

        // Seed'deki admin dogru sifresiyle hala girebilmeli.
        girisDene(ADMIN_TC, ADMIN_SIFRE)
                .andExpect(status().isOk());
    }

    /**
     * Basarili giris sayaci sifirlamali: gun icinde birkac kez sifresini
     * yanlis yazip sonra dogru giren kullanici, sonraki tek bir hatayla
     * kilitlenmemeli.
     */
    @Test
    void basariliGirisSonrasi_sayacSifirlanir() throws Exception {
        girisDene(ADMIN_TC, "yanlis-sifre").andExpect(status().isUnauthorized());
        girisDene(ADMIN_TC, "yanlis-sifre").andExpect(status().isUnauthorized());

        girisDene(ADMIN_TC, ADMIN_SIFRE).andExpect(status().isOk());

        // Sayac sifirlandi: iki hata daha kilit getirmemeli.
        girisDene(ADMIN_TC, "yanlis-sifre").andExpect(status().isUnauthorized());
        girisDene(ADMIN_TC, "yanlis-sifre").andExpect(status().isUnauthorized());
    }
}
