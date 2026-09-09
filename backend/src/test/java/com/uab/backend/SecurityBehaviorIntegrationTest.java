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
 * DAVRANIŞ ODAKLI güvenlik testleri.
 *
 * Bu testler koda bakılarak değil, docs/ altındaki GEREKSİNİMLERE bakılarak
 * yazıldı: "sistem şunu garanti etmeli" diye düşünülüp senaryo üretildi.
 * Amaç mevcut davranışı onaylamak değil, kuralın gerçekten uygulandığını
 * kanıtlamak -- kod kuralı çiğniyorsa test kırmızı yanmalı.
 *
 * Gerçek JWT üretilir (mock kimlik yok), çünkü test edilen şeyin bir kısmı
 * token'ın kendisinin doğru davranmasıdır.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class SecurityBehaviorIntegrationTest {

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

    private static final String ADMIN_TC = "11111111111";
    private static final String ADMIN_PASSWORD = "111111111";
    private static final String CANDIDATE_TC = "12345678901";
    private static final String CANDIDATE_PASSWORD = "123456789";

    @BeforeEach
    void setUp() {
        // Önceki testlerden kalan kimlik bilgisi sızmasın.
        org.springframework.security.core.context.SecurityContextHolder.clearContext();

        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    private String loginAndGetToken(String tcNo, String password) throws Exception {
        String body = """
                {"tcNo":"%s","password":"%s"}""".formatted(tcNo, password);

        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        // {"token":"...","tcNo":"...","role":"..."} içinden token'ı çekiyoruz
        int start = response.indexOf("\"token\":\"") + 9;
        int end = response.indexOf('"', start);
        return response.substring(start, end);
    }

    // ---------------------------------------------------------------
    // GEREKSİNİM: Login cevabı asla şifre/hash sızdırmamalı
    // ---------------------------------------------------------------
    @Test
    @DisplayName("Login cevabı passwordHash içermemeli")
    void loginResponse_mustNotLeakPasswordHash() throws Exception {
        String body = """
                {"tcNo":"%s","password":"%s"}""".formatted(ADMIN_TC, ADMIN_PASSWORD);

        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("passwordHash"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("$2a$"))));
    }

    // ---------------------------------------------------------------
    // GEREKSİNİM: Aday SADECE kendi sonuçlarını görebilmeli.
    // Admin başka bir aday için sonuç girse bile, aday onu görmemeli.
    // ---------------------------------------------------------------
    @Test
    @DisplayName("Aday, başka bir adayın sonucunu görememeli")
    void candidate_mustNotSeeOtherCandidatesResults() throws Exception {
        String adminToken = loginAndGetToken(ADMIN_TC, ADMIN_PASSWORD);

        // Admin bir sınav ve BAŞKA bir adaya ait sonuç oluşturur
        String examJson = """
                {"examName":"Gizlilik Testi","examCode":"PRIV-1","examDate":"2027-03-01","status":"ACTIVE"}""";
        String examResponse = mockMvc.perform(post("/api/admin/exams")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json")
                        .content(examJson))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String examId = examResponse.substring(examResponse.indexOf("\"id\":\"") + 6,
                examResponse.indexOf('"', examResponse.indexOf("\"id\":\"") + 6));

        String otherCandidateTc = "99999999999";
        String resultJson = """
                {"examId":"%s","candidateTcNo":"%s","candidateFullName":"Baskasi",\
                "status":"APPROVED","explanation":"Gizli bilgi"}""".formatted(examId, otherCandidateTc);

        mockMvc.perform(post("/api/admin/exam-results")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json")
                        .content(resultJson))
                .andExpect(status().isCreated());

        // Aday kendi sonuçlarını ister -- başkasının TC'si HİÇ görünmemeli
        String candidateToken = loginAndGetToken(CANDIDATE_TC, CANDIDATE_PASSWORD);

        mockMvc.perform(get("/api/candidate/results")
                        .header("Authorization", "Bearer " + candidateToken))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString(otherCandidateTc))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Gizli bilgi"))));
    }

    // ---------------------------------------------------------------
    // GEREKSİNİM: Kurcalanmış / bozuk token kabul edilmemeli
    // ---------------------------------------------------------------
    @Test
    @DisplayName("İmzası kurcalanmış token reddedilmeli")
    void tamperedToken_mustBeRejected() throws Exception {
        String token = loginAndGetToken(ADMIN_TC, ADMIN_PASSWORD);

        // Token'ın son karakterini değiştirerek imzayı boz
        String tampered = token.substring(0, token.length() - 1)
                + (token.endsWith("A") ? "B" : "A");

        mockMvc.perform(get("/api/admin/exams")
                        .header("Authorization", "Bearer " + tampered))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("Tamamen anlamsız token reddedilmeli")
    void garbageToken_mustBeRejected() throws Exception {
        mockMvc.perform(get("/api/admin/exams")
                        .header("Authorization", "Bearer bu.gecerli.bir.token.degil"))
                .andExpect(status().is4xxClientError());
    }

    // ---------------------------------------------------------------
    // GEREKSİNİM: Aday token'ıyla admin işlemleri YAPILAMAMALI --
    // sadece okuma değil, yazma/silme de engellenmeli
    // ---------------------------------------------------------------
    @Test
    @DisplayName("Aday token'ı ile sınav oluşturulamamalı")
    void candidateToken_mustNotCreateExam() throws Exception {
        String candidateToken = loginAndGetToken(CANDIDATE_TC, CANDIDATE_PASSWORD);

        String examJson = """
                {"examName":"Yetkisiz","examCode":"UNAUTH-1","examDate":"2027-01-01","status":"ACTIVE"}""";

        mockMvc.perform(post("/api/admin/exams")
                        .header("Authorization", "Bearer " + candidateToken)
                        .contentType("application/json")
                        .content(examJson))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Admin token'ı aday endpoint'ine erişememeli")
    void adminToken_mustNotAccessCandidateEndpoint() throws Exception {
        String adminToken = loginAndGetToken(ADMIN_TC, ADMIN_PASSWORD);

        mockMvc.perform(get("/api/candidate/results")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------
    // GEREKSİNİM: Yanlış şifre 401 dönmeli, kullanıcının var olup
    // olmadığını ele vermemeli (aynı mesaj)
    // ---------------------------------------------------------------
    @Test
    @DisplayName("Var olmayan kullanıcı ile yanlış şifre aynı cevabı vermeli (kullanıcı sızıntısı olmamalı)")
    void wrongPasswordAndUnknownUser_mustReturnSameResponse() throws Exception {
        String wrongPassword = """
                {"tcNo":"%s","password":"kesinlikleYanlis"}""".formatted(ADMIN_TC);
        String unknownUser = """
                {"tcNo":"00000000000","password":"herhangiBirSey"}""";

        String r1 = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json").content(wrongPassword))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        String r2 = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json").content(unknownUser))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        // timestamp farklı olacak, ama "message" alanı birebir aynı olmalı
        String m1 = r1.substring(r1.indexOf("\"message\":\""), r1.indexOf('"', r1.indexOf("\"message\":\"") + 11));
        String m2 = r2.substring(r2.indexOf("\"message\":\""), r2.indexOf('"', r2.indexOf("\"message\":\"") + 11));

        org.assertj.core.api.Assertions.assertThat(m1).isEqualTo(m2);
    }
}
