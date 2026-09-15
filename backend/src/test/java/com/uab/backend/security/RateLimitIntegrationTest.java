package com.uab.backend.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.mock.web.MockMultipartFile;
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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Hiz sinirinin gercek HTTP istegi uzerinde dogrulanmasi.
 *
 * RateLimitServiceTest sayacin kendi mantigina bakiyor. Buradaki soru
 * farkli: sinir gercekten UCA BAGLI MI, dogru durum kodu donuyor mu, ve
 * bir yoneticinin siniri digerini etkiliyor mu.
 *
 * NEYI KORUYOR: TC acma ucu ROLE_ADMIN istiyor, yani disaridan gelen biri
 * zaten giremiyor. Kapatilan acik bu degil. Senaryo su: bir yonetici
 * oturumu ELE GECERSE saldirgan o gecerli yetkiyle ucu donguye sokup
 * butun TC'leri disari cikarabilir. Ne kimlik dogrulama ne yetkilendirme
 * onu durdurur -- cunku ikisi de "bu kisi yetkili mi" diye soruyor,
 * "bu hizda calismasi normal mi" diye sormuyor.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class RateLimitIntegrationTest {

    private static final String TC = "45678901234";

    /** Testte dar esik: 200 istek atmadan davranisi gorelim. */
    private static final int TC_LIMITI = 3;
    private static final int IMPORT_LIMITI = 2;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> "test-ortami-icin-en-az-32-karakter-uzunlugunda-gizli-anahtar");
        registry.add("app.jwt.expiration-ms", () -> "3600000");
        registry.add("app.crypto.tc-search-key", () -> "dGVzdC10Yy1hcmFtYS1hbmFodGFyaS0zMi1iYXl0ISE=");
        registry.add("app.crypto.tc-cipher-key", () -> "dGVzdC10Yy1zaWZyZWxlbWUtYW5haHRhcmktMzJiISE=");
        registry.add("app.security.rate-limit.tc-reveal-per-minute", () -> String.valueOf(TC_LIMITI));
        registry.add("app.security.rate-limit.excel-import-per-hour", () -> String.valueOf(IMPORT_LIMITI));
    }

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private RateLimitService rateLimitService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        // Sayac bellekte duruyor ve testler ayni Spring baglamini
        // paylasiyor; sifirlamazsak testler birbirini dusurur.
        rateLimitService.clearAll();
    }

    // ------------------------------------------------------------- TC acma

    /**
     * ASIL TEST: limit asilinca 429 donmeli.
     *
     * Bu olmasaydi calinmis bir oturumla butun TC'ler tek tek disari
     * cikarilabilirdi ve hicbir katman durdurmazdi.
     */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void tcAcma_limitAsilinca429Doner() throws Exception {
        String id = createResult("HIZ-1", TC, "Hiz Adayi");

        // Limite kadar gecmeli.
        for (int i = 0; i < TC_LIMITI; i++) {
            mockMvc.perform(get("/api/admin/exam-results/" + id + "/tc-no"))
                    .andExpect(status().isOk());
        }

        // Bir fazlasi durdurulmali.
        mockMvc.perform(get("/api/admin/exam-results/" + id + "/tc-no"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }

    /**
     * Sinira takilan yanit TC SIZDIRMAMALI.
     *
     * Hata govdesine kazara numara konsaydi, hiz siniri korumak istedigi
     * veriyi kendi hata mesajinda disari verirdi.
     */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void sinirYaniti_tcSizdirmaz() throws Exception {
        String id = createResult("HIZ-2", TC, "Sizinti Adayi");

        for (int i = 0; i < TC_LIMITI; i++) {
            mockMvc.perform(get("/api/admin/exam-results/" + id + "/tc-no"))
                    .andExpect(status().isOk());
        }

        String govde = mockMvc.perform(get("/api/admin/exam-results/" + id + "/tc-no"))
                .andExpect(status().isTooManyRequests())
                .andReturn().getResponse().getContentAsString();

        assertThat(govde)
                .as("sinir yanitinda TC gecmemeli")
                .doesNotContain(TC);
    }

    /**
     * KRITIK: bir yoneticinin siniri digerini KILITLEMEMELI.
     *
     * Sinir IP'ye ya da global bir sayaca baglansaydi, ayni kurumdan
     * calisan yoneticiler birbirini disari atardi -- koruma, korudugu
     * insanlari engelleyen bir seye donusurdu.
     */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void birYoneticininSiniri_digeriniEtkilemez() throws Exception {
        String id = createResult("HIZ-3", TC, "Ayrik Aday");

        // Birinci yonetici limitini doldurup sinira takiliyor.
        for (int i = 0; i < TC_LIMITI; i++) {
            mockMvc.perform(get("/api/admin/exam-results/" + id + "/tc-no")
                            .with(user("yonetici-a").authorities(
                                    new SimpleGrantedAuthority("ROLE_ADMIN"))))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/admin/exam-results/" + id + "/tc-no")
                        .with(user("yonetici-a").authorities(
                                new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isTooManyRequests());

        // Ikinci yonetici hic etkilenmemeli.
        mockMvc.perform(get("/api/admin/exam-results/" + id + "/tc-no")
                        .with(user("yonetici-b").authorities(
                                new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
    }

    /**
     * Hiz siniri YETKILENDIRMENIN YERINI ALMAMALI.
     *
     * Yetkisiz istek 401/403 almali, 429 degil. Karisirsa saldirgan
     * "durum kodu 429, demek ki yetkim var ama hizliyim" diye yanlis
     * bilgi edinir; ayrica sinira takilmis yetkili bir kullanici ile
     * yetkisiz birini ayirt edemez hale geliriz.
     */
    @Test
    void yetkisizIstek_429Degil401Alir() throws Exception {
        mockMvc.perform(get("/api/admin/exam-results/"
                        + "11111111-1111-1111-1111-111111111111/tc-no"))
                .andExpect(status().isUnauthorized());
    }

    /**
     * Sinir YALNIZCA TC acma ucuna uygulanmali.
     *
     * Liste ucu TC'yi zaten maskeli donduruyor ve panelde her acilista
     * cagriliyor; ona da ayni dar sinir konsaydi yonetici normal isini
     * yaparken durdurulurdu.
     */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void listeUcu_tcAcmaSinirindanEtkilenmez() throws Exception {
        String id = createResult("HIZ-4", TC, "Liste Adayi");

        // TC acma siniri doldurulup takilma noktasina getiriliyor.
        for (int i = 0; i < TC_LIMITI; i++) {
            mockMvc.perform(get("/api/admin/exam-results/" + id + "/tc-no"))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/admin/exam-results/" + id + "/tc-no"))
                .andExpect(status().isTooManyRequests());

        // Liste ucu calismaya devam etmeli.
        mockMvc.perform(get("/api/admin/exam-results"))
                .andExpect(status().isOk());
    }

    // --------------------------------------------------- Excel ice aktarma

    /**
     * Ice aktarma da sinirlanmali.
     *
     * BURADAKI TEHDIT FARKLI: TC acma ucunda derdimiz veri sizdirmaktı;
     * burada KAYNAK TUKETME. Her istek 5 MB'a kadar dosya + 10.000 satira
     * kadar isleme demek; art arda gonderilirse sunucu baska hicbir isi
     * yapamaz hale gelir.
     */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void iceAktarma_limitAsilinca429Doner() throws Exception {
        createExam("HIZ-IMP");
        byte[] dosya = buildWorkbook(
                List.<String[]>of(new String[]{"HIZ-IMP", TC, "Ice Aktarma Adayi", "APPROVED", ""}));

        // Limite kadar gecmeli.
        for (int i = 0; i < IMPORT_LIMITI; i++) {
            mockMvc.perform(multipart("/api/admin/exam-results/import").file(excelFile(dosya)))
                    .andExpect(status().isOk());
        }

        // Bir fazlasi durdurulmali.
        mockMvc.perform(multipart("/api/admin/exam-results/import").file(excelFile(dosya)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }

    /**
     * Iki ucun sayaci AYRI olmali.
     *
     * Ayni kovayi paylassalardi, bir Excel dosyasi yuklemek yoneticinin TC
     * acma hakkini tuketirdi -- alakasiz iki is birbirini engellerdi.
     */
    @Test
    @WithMockUser(username = "11111111111", authorities = "ROLE_ADMIN")
    void iceAktarmaVeTcAcma_ayriSayaclar() throws Exception {
        String id = createResult("HIZ-5", TC, "Ayri Sayac Adayi");
        byte[] dosya = buildWorkbook(
                List.<String[]>of(new String[]{"HIZ-5", TC, "Ayri Sayac Adayi", "APPROVED", ""}));

        // Ice aktarma sinirini doldurup takilma noktasina getiriyoruz.
        for (int i = 0; i < IMPORT_LIMITI; i++) {
            mockMvc.perform(multipart("/api/admin/exam-results/import").file(excelFile(dosya)))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(multipart("/api/admin/exam-results/import").file(excelFile(dosya)))
                .andExpect(status().isTooManyRequests());

        // TC acma hic etkilenmemeli.
        mockMvc.perform(get("/api/admin/exam-results/" + id + "/tc-no"))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------ yardimcilar

    /** Baslik satiri + verilen satirlarla bir xlsx uretir. */
    private byte[] buildWorkbook(List<String[]> rows) throws IOException {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Sonuclar");
            int rowIndex = 0;

            Row header = sheet.createRow(rowIndex++);
            String[] titles = {"examCode", "candidateTcNo", "candidateFullName", "status", "explanation"};
            for (int i = 0; i < titles.length; i++) {
                header.createCell(i).setCellValue(titles[i]);
            }

            for (String[] values : rows) {
                Row row = sheet.createRow(rowIndex++);
                for (int i = 0; i < values.length; i++) {
                    if (values[i] != null) {
                        row.createCell(i).setCellValue(values[i]);
                    }
                }
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }

    private MockMultipartFile excelFile(byte[] content) {
        return new MockMultipartFile("file", "sonuclar.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", content);
    }

    private void createExam(String examCode) throws Exception {
        String govde = "{\"examName\":\"Hiz Sinavi " + examCode + "\","
                + "\"examCode\":\"" + examCode + "\","
                + "\"examDate\":\"2026-06-01\","
                + "\"active\":true}";

        mockMvc.perform(post("/api/admin/exams")
                        .contentType("application/json")
                        .content(govde))
                .andExpect(status().isCreated());
    }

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
}
