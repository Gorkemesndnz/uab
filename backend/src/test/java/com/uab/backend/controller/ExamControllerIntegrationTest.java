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

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * ExamController integration testi -- gerçek bir PostgreSQL container'ına
 * (Testcontainers) karşı, tam Spring context'i ile çalışır. Flyway migration'ları
 * da bu container üzerinde gerçekten uygulanır (V1, V2, V3).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class ExamControllerIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        // Test ortamında gerçek env variable olmadığı için JWT secret'ı test'e özel set ediyoruz.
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

    // @AutoConfigureMockMvc bu Spring Boot sürümünde spring-security-test entegrasyonunu
    // (TestSecurityContextHolderPostProcessor) otomatik uygulamıyor -- @WithMockUser'ın
    // koyduğu kimlik AnonymousAuthenticationFilter tarafından eziliyordu. Bunun yerine
    // MockMvc'yi elle, springSecurity() post processor'ı ile kuruyoruz.
    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    // ExamRequest'i elle JSON string'e çeviriyoruz -- Jackson'ın LocalDate desteği
    // (jsr310 modülü) test classpath'inde yok; basit bir yardımcı metotla bu
    // bağımlılığa hiç ihtiyaç duymadan aynı sonucu elde ediyoruz.
    private String examRequestJson(String examName, String examCode, String examDate, String status) {
        return """
                {"examName":"%s","examCode":"%s","examDate":"%s","status":"%s"}
                """.formatted(examName, examCode, examDate, status);
    }

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void createExam_returns201_whenRequestIsValid() throws Exception {
        String json = examRequestJson("KPSS 2027", "KPSS-2027-A", "2027-07-15", "ACTIVE");

        mockMvc.perform(post("/api/admin/exams")
                        .contentType("application/json")
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.examCode").value("KPSS-2027-A"))
                .andExpect(jsonPath("$.id").exists());
    }

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void createExam_returns409_whenExamCodeAlreadyExists() throws Exception {
        String json = examRequestJson("YDS 2027", "YDS-2027-B", "2027-08-01", "ACTIVE");

        mockMvc.perform(post("/api/admin/exams")
                        .contentType("application/json")
                        .content(json))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/admin/exams")
                        .contentType("application/json")
                        .content(json))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void createExam_returns401_whenNoAuthenticationProvided() throws Exception {
        String json = examRequestJson("Yetkisiz Sinav", "NOAUTH-1", "2027-01-01", "ACTIVE");

        mockMvc.perform(post("/api/admin/exams")
                        .contentType("application/json")
                        .content(json))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(authorities = "ROLE_CANDIDATE")
    void createExam_returns403_whenUserIsCandidate() throws Exception {
        String json = examRequestJson("Aday Deneme", "CAND-1", "2027-01-01", "ACTIVE");

        mockMvc.perform(post("/api/admin/exams")
                        .contentType("application/json")
                        .content(json))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "ROLE_ADMIN")
    void getById_returns404_whenExamDoesNotExist() throws Exception {
        mockMvc.perform(get("/api/admin/exams/" + java.util.UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Not Found"));
    }
}
