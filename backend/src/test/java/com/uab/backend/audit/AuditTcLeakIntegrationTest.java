package com.uab.backend.audit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Denetim kaydinin TC kimlik numarasi sizdirip sizdirmadigini sinar.
 *
 * TcNoProtectionIntegrationTest "exam_results tablosunda acik TC durmuyor"
 * sorusunu cevapliyor. Burada sorulan soru farkli ve tamamlayici: koruma
 * yalnizca asil tabloda uygulanip DENETIM tablosunda unutulmus olabilir mi?
 *
 * Bu ayrimi onemsiyoruz cunku audit_logs kalici olarak saklanan bir tablo
 * (ayrica 1 yil boyunca log dosyasinda da duruyor). Asil tabloyu sifreleyip
 * TC'yi denetim satirina duz metin yazmak korumayi pratikte bosa cikarirdi:
 * saldirgan ayni veritabaninda, sifresiz, ustelik tarihce halinde bulurdu.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class AuditTcLeakIntegrationTest {

    /** Gercek bir TC degil; bicim olarak gecerli, sadece bu teste ait. */
    private static final String TC = "45678901234";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> "test-ortami-icin-en-az-32-karakter-uzunlugunda-gizli-anahtar");
        registry.add("app.jwt.expiration-ms", () -> "3600000");
        registry.add("app.crypto.tc-search-key", () -> "dGVzdC10Yy1hcmFtYS1hbmFodGFyaS0zMi1iYXl0ISE=");
        registry.add("app.crypto.tc-cipher-key", () -> "dGVzdC10Yy1zaWZyZWxlbWUtYW5haHRhcmktMzJiISE=");
    }

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc() {
        return MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    /**
     * Basarisiz giris denemesi denetim kaydina duser; kayit TC'yi acik
     * tasimamali.
     *
     * Neden basarisiz giris ozellikle onemli: burada girilen TC'nin sisteme
     * KAYITLI OLMASI GEREKMIYOR. Yani kimligi dogrulanmamis biri, istedigi
     * numarayi deneyerek denetim tablosuna istedigi veriyi yazdirabilir.
     * Ustelik gercek bir kullanicinin sifresini yanlis yazmasi da ayni kaydi
     * uretir -- bu, istisnai degil rutin olusan bir satir.
     */
    @Test
    void basarisizGiris_denetimKaydinaAcikTcYazmaz() throws Exception {
        String govde = "{\"tcNo\":\"" + TC + "\",\"password\":\"kesinlikle-yanlis-sifre\"}";

        mockMvc().perform(post("/api/auth/login")
                .contentType("application/json")
                .content(govde));

        // Satirin TAMAMINI tarariz: TC hangi sutuna yazilmis olursa olsun yakalanir.
        List<String> satirlar = jdbcTemplate.queryForList(
                "SELECT audit_logs::text FROM audit_logs WHERE action = 'LOGIN_FAILURE'",
                String.class);

        assertThat(satirlar).isNotEmpty();
        assertThat(satirlar)
                .as("Basarisiz giris denetim kaydi acik TC icermemeli")
                .allSatisfy(satir -> assertThat(satir).doesNotContain(TC));
    }

    /**
     * Basarili giriste de ayni kural gecerli. Bu kayit her oturum acilisinda
     * uretildigi icin, sizinti olsaydi denetim tablosu zamanla butun aktif
     * kullanicilarin TC listesine donusurdu.
     */
    @Test
    void basariliGiris_denetimKaydinaAcikTcYazmaz() throws Exception {
        // V2 ile gelen admin (bkz. README > Test Kullanicilari).
        String govde = "{\"tcNo\":\"11111111111\",\"password\":\"111111111\"}";

        mockMvc().perform(post("/api/auth/login")
                .contentType("application/json")
                .content(govde));

        List<String> satirlar = jdbcTemplate.queryForList(
                "SELECT audit_logs::text FROM audit_logs WHERE action = 'LOGIN_SUCCESS'",
                String.class);

        assertThat(satirlar)
                .as("Basarili giris denetim kaydi acik TC icermemeli")
                .allSatisfy(satir -> assertThat(satir).doesNotContain("11111111111"));
    }
}
