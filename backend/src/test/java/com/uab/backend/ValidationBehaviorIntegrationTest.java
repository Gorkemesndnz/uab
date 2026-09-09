package com.uab.backend;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * VERİ DOĞRULAMA davranış testleri -- gereksinimlerden türetildi.
 *
 * Sorulan soru: "Kötü/eksik/anlamsız veri gönderildiğinde sistem ne yapmalı?"
 * Beklenen: anlaşılır bir 4xx hatası. ASLA 500 (Internal Server Error) ya da
 * sessizce bozuk veri kaydetme olmamalı.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class ValidationBehaviorIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> "test-ortami-icin-en-az-32-karakter-uzunlugunda-gizli-anahtar");
        registry.add("app.jwt.expiration-ms", () -> "3600000");

        // TC koruma anahtarlari da zorunlu; tanimli olmazsa uygulama acilmaz.
        // Testte sabit deger kullaniyoruz ki parmak izleri tekrarlanabilir olsun.
        registry.add("app.crypto.tc-search-key", () -> "dGVzdC10Yy1hcmFtYS1hbmFodGFyaS0zMi1iYXl0ISE=");
        registry.add("app.crypto.tc-cipher-key", () -> "dGVzdC10Yy1zaWZyZWxlbWUtYW5haHRhcmktMzJiISE=");
    }

    @Autowired
    private WebApplicationContext webApplicationContext;

    private MockMvc mockMvc;
    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        // Önceki testlerden kalan kimlik bilgisi sızmasın -- testler birlikte
        // koşarken aynı Spring context'i paylaştığı için bu temizlik şart.
        org.springframework.security.core.context.SecurityContextHolder.clearContext();

        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        String body = """
                {"tcNo":"11111111111","password":"111111111"}""";
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json").content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        int start = response.indexOf("\"token\":\"") + 9;
        adminToken = response.substring(start, response.indexOf('"', start));
    }

    // ---------------------------------------------------------------
    // GEREKSİNİM: Zorunlu alanlar eksikse anlamlı hata dönmeli (500 değil)
    // ---------------------------------------------------------------
    @Test
    @DisplayName("examName olmadan sınav oluşturma 4xx dönmeli, 500 değil")
    void createExam_withoutExamName_mustReturn4xxNot500() throws Exception {
        String json = """
                {"examCode":"NONAME-1","examDate":"2027-01-01","status":"ACTIVE"}""";

        mockMvc.perform(post("/api/admin/exams")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(json))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("examCode olmadan sınav oluşturma 4xx dönmeli, 500 değil")
    void createExam_withoutExamCode_mustReturn4xxNot500() throws Exception {
        String json = """
                {"examName":"Kodsuz Sinav","examDate":"2027-01-01","status":"ACTIVE"}""";

        mockMvc.perform(post("/api/admin/exams")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(json))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("examDate olmadan sınav oluşturma 4xx dönmeli, 500 değil")
    void createExam_withoutExamDate_mustReturn4xxNot500() throws Exception {
        String json = """
                {"examName":"Tarihsiz Sinav","examCode":"NODATE-1","status":"ACTIVE"}""";

        mockMvc.perform(post("/api/admin/exams")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(json))
                .andExpect(status().is4xxClientError());
    }

    // ---------------------------------------------------------------
    // GEREKSİNİM: Geçersiz enum değeri anlamlı hata vermeli (500 değil)
    // ---------------------------------------------------------------
    @Test
    @DisplayName("Geçersiz status değeri 4xx dönmeli, 500 değil")
    void createExam_withInvalidStatus_mustReturn4xxNot500() throws Exception {
        String json = """
                {"examName":"Gecersiz Status","examCode":"BADSTATUS-1",\
                "examDate":"2027-01-01","status":"BOYLE_BIR_STATUS_YOK"}""";

        mockMvc.perform(post("/api/admin/exams")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(json))
                .andExpect(status().is4xxClientError());
    }

    // ---------------------------------------------------------------
    // GEREKSİNİM: TC no 11 haneli olmalı (docs/01-DOMAIN-MODEL.md)
    // Kolon length=11 ama uygulama seviyesinde kontrol var mı?
    // ---------------------------------------------------------------
    @Test
    @DisplayName("11 haneden kısa TC no ile sonuç eklenememeli")
    void createResult_withShortTcNo_mustBeRejected() throws Exception {
        String examId = createExam("TCTEST-1");

        String json = """
                {"examId":"%s","candidateTcNo":"123","candidateFullName":"Kisa TC",\
                "status":"PENDING"}""".formatted(examId);

        mockMvc.perform(post("/api/admin/exam-results")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(json))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("11 haneden uzun TC no ile sonuç eklenememeli")
    void createResult_withLongTcNo_mustBeRejected() throws Exception {
        String examId = createExam("TCTEST-2");

        String json = """
                {"examId":"%s","candidateTcNo":"123456789012345","candidateFullName":"Uzun TC",\
                "status":"PENDING"}""".formatted(examId);

        mockMvc.perform(post("/api/admin/exam-results")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(json))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("Rakam olmayan TC no ile sonuç eklenememeli")
    void createResult_withNonNumericTcNo_mustBeRejected() throws Exception {
        String examId = createExam("TCTEST-3");

        String json = """
                {"examId":"%s","candidateTcNo":"abcdefghijk","candidateFullName":"Harfli TC",\
                "status":"PENDING"}""".formatted(examId);

        mockMvc.perform(post("/api/admin/exam-results")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(json))
                .andExpect(status().is4xxClientError());
    }

    // ---------------------------------------------------------------
    // GEREKSİNİM: Zorunlu alan eksikse sonuç eklenememeli
    // ---------------------------------------------------------------
    @Test
    @DisplayName("candidateFullName olmadan sonuç eklenememeli")
    void createResult_withoutFullName_mustReturn4xxNot500() throws Exception {
        String examId = createExam("NONAME-RESULT");

        String json = """
                {"examId":"%s","candidateTcNo":"12345678901","status":"PENDING"}""".formatted(examId);

        mockMvc.perform(post("/api/admin/exam-results")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(json))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("examId olmadan sonuç eklenememeli")
    void createResult_withoutExamId_mustReturn4xxNot500() throws Exception {
        String json = """
                {"candidateTcNo":"12345678901","candidateFullName":"Sinavsiz","status":"PENDING"}""";

        mockMvc.perform(post("/api/admin/exam-results")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(json))
                .andExpect(status().is4xxClientError());
    }

    // ---------------------------------------------------------------
    // GEREKSİNİM: Alan uzunluk sınırları aşılınca anlamlı hata dönmeli
    // (candidate_full_name VARCHAR(200))
    // ---------------------------------------------------------------
    @Test
    @DisplayName("200 karakterden uzun aday adı 4xx dönmeli, 500 değil")
    void createResult_withTooLongName_mustReturn4xxNot500() throws Exception {
        String examId = createExam("LONGNAME-1");
        String tooLongName = "A".repeat(300);

        String json = """
                {"examId":"%s","candidateTcNo":"12345678901","candidateFullName":"%s",\
                "status":"PENDING"}""".formatted(examId, tooLongName);

        mockMvc.perform(post("/api/admin/exam-results")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(json))
                .andExpect(status().is4xxClientError());
    }

    // ---------------------------------------------------------------
    // GEREKSİNİM: Bozuk JSON gövdesi 400 dönmeli, 500 değil
    // ---------------------------------------------------------------
    @Test
    @DisplayName("Bozuk JSON 4xx dönmeli, 500 değil")
    void malformedJson_mustReturn4xxNot500() throws Exception {
        mockMvc.perform(post("/api/admin/exams")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json")
                        .content("{bu gecerli json degil!!!"))
                .andExpect(status().is4xxClientError());
    }

    // ---------------------------------------------------------------
    // GEREKSİNİM: Geçersiz UUID formatı 4xx dönmeli, 500 değil
    // ---------------------------------------------------------------
    @Test
    @DisplayName("Geçersiz UUID formatı 4xx dönmeli, 500 değil")
    void invalidUuidFormat_mustReturn4xxNot500() throws Exception {
        mockMvc.perform(get("/api/admin/exams/bu-bir-uuid-degil")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().is4xxClientError());
    }

    private String createExam(String examCode) throws Exception {
        String json = """
                {"examName":"Test Sinavi","examCode":"%s","examDate":"2027-01-01","status":"ACTIVE"}"""
                .formatted(examCode);

        String response = mockMvc.perform(post("/api/admin/exams")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        int start = response.indexOf("\"id\":\"") + 6;
        return response.substring(start, response.indexOf('"', start));
    }
}
