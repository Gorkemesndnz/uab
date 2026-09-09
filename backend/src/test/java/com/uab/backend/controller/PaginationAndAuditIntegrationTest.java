package com.uab.backend.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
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

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sayfalama/filtreleme uçları ve denetim kaydı ucu için integration test.
 * Gerçek PostgreSQL container'ına karşı, tam Spring context'i ile çalışır.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class PaginationAndAuditIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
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

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    private String examRequestJson(String examName, String examCode, String examDate, String status) {
        return """
                {"examName":"%s","examCode":"%s","examDate":"%s","status":"%s"}
                """.formatted(examName, examCode, examDate, status);
    }

    /** Testlerin kendi verisini oluşturması için; her test kendi benzersiz kodunu kullanır. */
    private void createExam(String name, String code, String date, String status) throws Exception {
        mockMvc.perform(post("/api/admin/exams")
                        .contentType("application/json")
                        .content(examRequestJson(name, code, date, status)))
                .andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void examList_returnsPagedEnvelope_notBareArray() throws Exception {
        createExam("Sayfalama Sinavi", "PAGE-ENV-1", "2027-03-01", "ACTIVE");

        mockMvc.perform(get("/api/admin/exams"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").isNumber())
                .andExpect(jsonPath("$.totalPages").isNumber())
                .andExpect(jsonPath("$.first").value(true));
    }

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void examList_respectsPageSize() throws Exception {
        createExam("Boyut Testi Bir", "PAGE-SIZE-1", "2027-03-02", "ACTIVE");
        createExam("Boyut Testi Iki", "PAGE-SIZE-2", "2027-03-03", "ACTIVE");
        createExam("Boyut Testi Uc", "PAGE-SIZE-3", "2027-03-04", "ACTIVE");

        mockMvc.perform(get("/api/admin/exams").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(3)));
    }

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void examList_filtersBySearchTerm() throws Exception {
        createExam("Bulunacak Nadir Sinav", "FIND-ME-1", "2027-04-01", "ACTIVE");
        createExam("Alakasiz Sinav", "OTHER-1", "2027-04-02", "ACTIVE");

        mockMvc.perform(get("/api/admin/exams").param("search", "Bulunacak Nadir"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].examCode").value("FIND-ME-1"));
    }

    /** Arama sınav kodunda da çalışmalı, sadece adında değil. */
    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void examList_searchAlsoMatchesExamCode() throws Exception {
        createExam("Kod Ile Aranan", "UNIQUECODE-XYZ", "2027-04-03", "ACTIVE");

        mockMvc.perform(get("/api/admin/exams").param("search", "UNIQUECODE-XYZ"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].examName").value("Kod Ile Aranan"));
    }

    /** Arama büyük/küçük harf duyarsız olmalı. */
    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void examList_searchIsCaseInsensitive() throws Exception {
        createExam("BuyukKucukHarfTesti", "CASE-TEST-1", "2027-04-04", "ACTIVE");

        mockMvc.perform(get("/api/admin/exams").param("search", "buyukkucukharftesti"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void examList_filtersByStatus() throws Exception {
        createExam("Pasif Durum Testi", "STATUS-PASSIVE-1", "2027-05-01", "PASSIVE");

        mockMvc.perform(get("/api/admin/exams")
                        .param("status", "PASSIVE")
                        .param("size", "200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].status", everyItem(containsStringIgnoringCase("PASSIVE"))));
    }

    /**
     * Geçersiz durum değeri sessizce yok sayılmamalı: aksi halde istemci
     * yazım hatasını fark etmeden filtresiz tüm kayıtları alır.
     */
    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void examList_returns400_whenStatusIsInvalid() throws Exception {
        mockMvc.perform(get("/api/admin/exams").param("status", "GECERSIZ_DURUM"))
                .andExpect(status().isBadRequest());
    }

    /** Sayfa boyutu üst sınırı aşılamamalı; 9999 istense de 200'e kırpılır. */
    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void examList_clampsOversizedPageSize() throws Exception {
        mockMvc.perform(get("/api/admin/exams").param("size", "9999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(200));
    }

    /** Bilinmeyen sıralama alanı hata vermek yerine varsayılana düşmeli. */
    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void examList_fallsBackToDefaultSort_whenSortFieldIsUnknown() throws Exception {
        mockMvc.perform(get("/api/admin/exams").param("sort", "olmayanAlan"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void examResultList_returnsPagedEnvelope() throws Exception {
        mockMvc.perform(get("/api/admin/exam-results"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.totalElements").isNumber());
    }

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void examResultList_returns400_whenStatusIsInvalid() throws Exception {
        mockMvc.perform(get("/api/admin/exam-results").param("status", "BOYLE_BIR_DURUM_YOK"))
                .andExpect(status().isBadRequest());
    }

    // --- Denetim kayıtları ---

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void auditLogs_returnPagedEnvelope() throws Exception {
        mockMvc.perform(get("/api/admin/audit-logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20));
    }

    /**
     * Sınav oluşturmak @Audited sayesinde otomatik bir CREATE kaydı düşmeli.
     * Bu test hem audit yazma zincirini hem okuma ucunu birlikte doğruluyor.
     */
    @Test
    @WithMockUser(username = "denetim-testi", authorities = "ROLE_ADMIN")
    void auditLogs_recordCreatedAutomatically_whenExamIsCreated() throws Exception {
        createExam("Denetim Kaydi Sinavi", "AUDIT-REC-1", "2027-06-01", "ACTIVE");

        mockMvc.perform(get("/api/admin/audit-logs")
                        .param("actorUsername", "denetim-testi")
                        .param("action", "CREATE")
                        .param("entityType", "Exam"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.content[0].action").value("CREATE"))
                .andExpect(jsonPath("$.content[0].entityType").value("Exam"))
                .andExpect(jsonPath("$.content[0].actorUsername").value("denetim-testi"));
    }

    /** Denetim kayıtları sadece yöneticiye açık olmalı. */
    @Test
    @WithMockUser(authorities = "ROLE_CANDIDATE")
    void auditLogs_returns403_whenUserIsCandidate() throws Exception {
        mockMvc.perform(get("/api/admin/audit-logs"))
                .andExpect(status().isForbidden());
    }

    @Test
    void auditLogs_returns401_whenNotAuthenticated() throws Exception {
        mockMvc.perform(get("/api/admin/audit-logs"))
                .andExpect(status().isUnauthorized());
    }

    /** Denetim kayıtları salt okunur: yazma ucu bulunmamalı. */
    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void auditLogs_doNotExposeWriteEndpoint() throws Exception {
        mockMvc.perform(post("/api/admin/audit-logs")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isMethodNotAllowed());
    }
}
