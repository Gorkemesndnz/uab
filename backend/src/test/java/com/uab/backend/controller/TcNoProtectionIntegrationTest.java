package com.uab.backend.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TC kimlik numarasi korumasinin uctan uca dogrulanmasi.
 *
 * Kripto siniflarinin birim testleri (TcNoProtectorTest) "sifreleme dogru
 * calisiyor mu" sorusuna bakiyor. Buradaki sorular baska: gercek bir
 * veritabaninda TC gercekten acik durmuyor mu, arama hala calisiyor mu,
 * maskeleme siziyor mu, acik TC'yi gormek iz birakiyor mu.
 *
 * Bu ayrimi onemsiyoruz cunku kripto kodu tek basina kusursuz olsa bile
 * bir yerde ham TC'yi kaydetmeyi unutmak korumayi tamamen bosa cikarir --
 * ve bu, birim testlerinin goremeyecegi bir hata olurdu.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class TcNoProtectionIntegrationTest {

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

    private final ObjectMapper objectMapper = new ObjectMapper();

    private MockMvc mockMvc;

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    private void createExam(String code) throws Exception {
        String govde = "{\"examName\":\"TC Koruma Sinavi " + code + "\","
                + "\"examCode\":\"" + code + "\","
                + "\"examDate\":\"2027-09-01\",\"status\":\"ACTIVE\"}";

        mockMvc.perform(post("/api/admin/exams")
                        .contentType("application/json")
                        .content(govde))
                .andExpect(status().isCreated());
    }

    /** Sonuc olusturur ve olusan kaydin id'sini doner. */
    private String createResult(String examCode, String tcNo, String fullName) throws Exception {
        createExam(examCode);

        String examId = objectMapper.readTree(
                        mockMvc.perform(get("/api/admin/exams").param("search", examCode))
                                .andReturn().getResponse().getContentAsString())
                .get("content").get(0).get("id").asText();

        String govde = "{\"examId\":\"" + examId + "\","
                + "\"candidateTcNo\":\"" + tcNo + "\","
                + "\"candidateFullName\":\"" + fullName + "\","
                + "\"status\":\"APPROVED\"}";

        String body = mockMvc.perform(post("/api/admin/exam-results")
                        .contentType("application/json")
                        .content(govde))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        return objectMapper.readTree(body).get("id").asText();
    }

    // ------------------------------------------------------- veritabaninda ne var

    /**
     * Korumanin butun iddiasi bu: veritabani sizsa bile TC okunamasin.
     * Bir kayit olusturup satirin BUTUN sutunlarini DOGRUDAN SQL ile
     * okuyoruz -- uygulama katmanindan gecmeden, bir saldirganin gorecegi
     * haliyle. Tek tek sutun secmiyoruz cunku asil risk, gozden kacan bir
     * sutunda TC'nin acik durmasi; sectigimiz sutunlara bakmak o hatayi
     * tanim geregi goremezdi.
     */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void veritabaninda_acikTcSaklanmaz() throws Exception {
        createResult("TC-DB-1", TC, "Veritabani Adayi");

        List<Map<String, Object>> satirlar = jdbcTemplate.queryForList(
                "SELECT * FROM exam_results WHERE candidate_full_name = ?", "Veritabani Adayi");

        assertThat(satirlar).hasSize(1);
        assertThat(satirlar.get(0).values())
                .allSatisfy(deger -> assertThat(String.valueOf(deger)).doesNotContain(TC));
    }

    /**
     * Acik TC sutunlari V7 ile tamamen kaldirilmis olmali.
     *
     * Sutun durup icinde veri kalsaydi koruma yarim kalirdi: sifreli sutunu
     * eklemis ama acik kopyayi yan sutunda tutuyor olurduk.
     */
    @Test
    void acikTcSutunlariTablodaBulunmaz() {
        List<String> sutunlar = jdbcTemplate.queryForList(
                "SELECT table_name || '.' || column_name FROM information_schema.columns "
                        + "WHERE table_schema = 'public' AND column_name IN ('tc_no','candidate_tc_no')",
                String.class);

        assertThat(sutunlar).isEmpty();
    }

    /** Parmak izi ve sifreli metin gercekten yazilmis olmali; ikisi de bos kalmamali. */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void veritabaninda_hashVeSifreliSutunlarDolu() throws Exception {
        createResult("TC-DB-2", TC, "Sutun Adayi");

        var satir = jdbcTemplate.queryForMap(
                "SELECT candidate_tc_hash, candidate_tc_cipher FROM exam_results "
                        + "WHERE candidate_full_name = ?", "Sutun Adayi");

        assertThat((String) satir.get("candidate_tc_hash")).isNotBlank().hasSize(64);
        assertThat((String) satir.get("candidate_tc_cipher")).isNotBlank();
    }

    // ------------------------------------------------------- listede gorunum

    /** Listede TC maskeli donmeli; tamami yanitta hic gecmemeli. */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void listede_tcMaskeliDoner() throws Exception {
        createResult("TC-LIST-1", TC, "Maskeli Aday");

        String yanit = mockMvc.perform(get("/api/admin/exam-results").param("search", "Maskeli Aday"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].candidateTcNo").value("*********34"))
                .andReturn().getResponse().getContentAsString();

        assertThat(yanit).doesNotContain(TC);
    }

    // ------------------------------------------------------- arama

    /**
     * Kararlastirildigi gibi: TC ile arama TAM 11 hane ister. Parmak izi
     * TC'nin tamamindan uretildigi icin parcasi aranamaz -- bu matematiksel
     * bir sinir, tercih degil.
     */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void aramada_tamTcIleKayitBulunur() throws Exception {
        createResult("TC-ARA-1", TC, "Arama Adayi");

        mockMvc.perform(get("/api/admin/exam-results").param("search", TC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.content[0].candidateFullName").value("Arama Adayi"));
    }

    /** Eksik TC ile arama sonuc dondurmemeli -- sessizce yanlis kayit gostermemeli. */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void aramada_eksikTcIleKayitBulunmaz() throws Exception {
        createResult("TC-ARA-2", TC, "Parcali Arama Adayi");

        mockMvc.perform(get("/api/admin/exam-results").param("search", "456789"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    /** Ada gore kismi arama eskisi gibi calismali; korumanin bunu bozmamasi gerekiyordu. */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void aramada_adaGoreKismiAramaCalismayaDevamEder() throws Exception {
        createResult("TC-ARA-3", TC, "Kismi Isim Adayi");

        mockMvc.perform(get("/api/admin/exam-results").param("search", "Kismi Isim"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(1)));
    }

    // ------------------------------------------------------- acik TC gosterimi

    /** Ayri uctan acik TC alinabilmeli; yoksa admin isini yapamaz. */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void acikTcUcu_dogruNumarayiDoner() throws Exception {
        String id = createResult("TC-GOSTER-1", TC, "Goster Adayi");

        mockMvc.perform(get("/api/admin/exam-results/" + id + "/tc-no"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidateTcNo").value(TC))
                .andExpect(jsonPath("$.candidateFullName").value("Goster Adayi"));
    }

    /**
     * Acik TC'yi gormek iz birakmali. Maskelemenin bir anlami olmasi buna
     * bagli: kayit tutulmasaydi "maskeli gosterip istenince acmak" ile
     * "bastan acik gostermek" arasinda pratikte fark kalmazdi.
     */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void acikTcUcu_denetimKaydiDuser() throws Exception {
        // Kaydi olusturan kullanici gercek bir admin olmali (sonuc kaydi
        // "kim olusturdu" alanini dolduruyor), bu yuzden seed'deki admin.
        String id = createResult("TC-GOSTER-2", TC, "Denetim Adayi");

        // TC'ye bakan kullaniciyi ayrica belirtiyoruz ki denetim kaydinda
        // "kim bakti" alanini bu isimle arayabilelim.
        mockMvc.perform(get("/api/admin/exam-results/" + id + "/tc-no")
                        .with(user("tc-goruntuleyen").authorities(
                                new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());

        String denetim = mockMvc.perform(get("/api/admin/audit-logs")
                        .param("actorUsername", "tc-goruntuleyen")
                        .param("action", "VIEW_TC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.content[0].entityType").value("ExamResult"))
                .andReturn().getResponse().getContentAsString();

        JsonNode kayit = objectMapper.readTree(denetim).get("content").get(0);
        assertThat(kayit.get("detail").asText()).contains("Denetim Adayi");

        // Denetim kaydi "kim kime bakti" der; numaranin kendisini tasimaz.
        // Aksi halde korunan veriyi bir de denetim tablosuna kopyalamis olurduk.
        assertThat(denetim).doesNotContain(TC);
    }

    /** Acik TC ucu adaya kapali olmali. */
    @Test
    @WithMockUser(username = "12345678901", authorities = "ROLE_CANDIDATE")
    void acikTcUcu_adayaKapali() throws Exception {
        mockMvc.perform(get("/api/admin/exam-results/"
                        + "11111111-1111-1111-1111-111111111111/tc-no"))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------- kullanicilar

    /** Seed kullanicilarin TC'si de migration sirasinda donusturulmus olmali. */
    @Test
    void kullanicilarinTcsiDeKorunmus() {
        List<String> hashler = jdbcTemplate.queryForList(
                "SELECT tc_hash FROM users WHERE tc_hash IS NOT NULL", String.class);

        assertThat(hashler).isNotEmpty();
        assertThat(hashler).allSatisfy(h -> assertThat(h).hasSize(64));

        Integer donusmemis = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE tc_hash IS NULL", Integer.class);
        assertThat(donusmemis).isZero();
    }
}
