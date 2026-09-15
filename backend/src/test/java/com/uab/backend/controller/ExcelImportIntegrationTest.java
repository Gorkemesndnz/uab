package com.uab.backend.controller;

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
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Excel ice aktarma ucu icin integration test.
 *
 * Bu testlerin cogu bir hata senaryosunu koruyor: dosya disaridan geliyor,
 * dolayisiyla "bozuk/yanlis/kotu niyetli dosya geldiginde ne oluyor" sorusu
 * mutlu yol kadar onemli. Beklenen davranis her durumda ayni: uygulama
 * cokmesin, ic detay sizmasin, yoneticiye ne yapmasi gerektigini soyleyen
 * Turkce bir mesaj donsun.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class ExcelImportIntegrationTest {

    private static final String IMPORT_URL = "/api/admin/exam-results/import";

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

        // Hiz siniri bu sinifin konusu DEGIL; burada ice aktarmanin kendi
        // davranisi sinaniyor. Sinir uretimdeki degere birakilsaydi bu
        // dosyadaki test sayisi arttikca testler sinira takilip kirilirdi
        // -- yani uretim ayarini testler gecsin diye seciyor olurduk.
        // Onun yerine sinir burada acikca yuksek tutuluyor.
        registry.add("app.security.rate-limit.excel-import-per-hour", () -> "1000");
    }

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private com.uab.backend.security.RateLimitService rateLimitService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        // Sayac bellekte ve testler ayni Spring baglamini paylasiyor;
        // sifirlamazsak onceki testlerin cagrilari birikir.
        rateLimitService.clearAll();
    }

    // ---------------------------------------------------------------- yardimcilar

    /** Basliksiz istenirse ilk satir yazilmaz; boylece "baslik yok" senaryosu kurulabilir. */
    private byte[] buildWorkbook(boolean withHeader, List<String[]> rows) throws IOException {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Sonuclar");
            int rowIndex = 0;

            if (withHeader) {
                Row header = sheet.createRow(rowIndex++);
                String[] titles = {"examCode", "candidateTcNo", "candidateFullName", "status", "explanation"};
                for (int i = 0; i < titles.length; i++) {
                    header.createCell(i).setCellValue(titles[i]);
                }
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

    /** Once bir sinav olusturur; ice aktarilan satirlar bu koda baglanir. */
    private void createExam(String examCode) throws Exception {
        String json = """
                {
                  "examName": "Excel Test Sinavi",
                  "examCode": "%s",
                  "examDate": "2026-12-01",
                  "status": "ACTIVE"
                }
                """.formatted(examCode);

        mockMvc.perform(post("/api/admin/exams")
                        .contentType("application/json")
                        .content(json))
                .andExpect(status().isCreated());
    }

    // ---------------------------------------------------------------- mutlu yol

    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_savesValidRows() throws Exception {
        createExam("IMP-OK-01");

        byte[] file = buildWorkbook(true, List.of(
                new String[]{"IMP-OK-01", "12345678901", "Ahmet Yilmaz", "APPROVED", "Basarili"},
                new String[]{"IMP-OK-01", "12345678902", "Ayse Kaya", "REJECTED", null},
                new String[]{"IMP-OK-01", "12345678903", "Mehmet Demir", null, null}));

        mockMvc.perform(multipart(IMPORT_URL).file(excelFile(file)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(3))
                .andExpect(jsonPath("$.successCount").value(3))
                .andExpect(jsonPath("$.failureCount").value(0));
    }

    /**
     * Kullanicilar Excel'e degeri kopyalayip yapistirdiginda basta/sonda bosluk
     * kalmasi cok sik. Sinav kodu bu yuzden bulunamiyordu.
     */
    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_trimsSurroundingWhitespace() throws Exception {
        createExam("IMP-TRIM-01");

        byte[] file = buildWorkbook(true, List.<String[]>of(
                new String[]{"  IMP-TRIM-01  ", "  12345678901  ", "  Bosluklu Aday  ", null, null}));

        mockMvc.perform(multipart(IMPORT_URL).file(excelFile(file)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successCount").value(1))
                .andExpect(jsonPath("$.failureCount").value(0));
    }

    /** Yonetici ekranda "Basarili" goruyorsa Excel'e de oyle yazabilmeli. */
    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_acceptsTurkishStatusLabels() throws Exception {
        createExam("IMP-TR-01");

        byte[] file = buildWorkbook(true, List.of(
                new String[]{"IMP-TR-01", "12345678901", "Basarili Aday", "Başarılı", null},
                new String[]{"IMP-TR-01", "12345678902", "Basarisiz Aday", "Başarısız", null},
                new String[]{"IMP-TR-01", "12345678903", "Bekleyen Aday", "Beklemede", null}));

        mockMvc.perform(multipart(IMPORT_URL).file(excelFile(file)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successCount").value(3));
    }

    /**
     * Turkce karakter kullanmadan yazilan durumlar da kabul edilmeli.
     *
     * Bu testin ozel bir gecmisi var: durum metni once Turkce locale ile
     * buyutuluyordu ve "Basarili".toUpperCase(tr) "BASARILİ" veriyordu --
     * son harf noktali I oldugu icin hicbir karsilastirmaya uymuyor, yani
     * Turkce klavyesi olmayan bir yoneticinin yazdigi metin reddediliyordu.
     * Ustelik hata mesajinin kendisi "Basarili" yazilabilecegini soyluyordu.
     * Buyuk/kucuk harf varyantlarini da birlikte dogruluyoruz.
     */
    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_acceptsAsciiAndMixedCaseStatusLabels() throws Exception {
        createExam("IMP-ASCII-01");

        byte[] file = buildWorkbook(true, List.of(
                new String[]{"IMP-ASCII-01", "12345678901", "Duz Ascii", "Basarili", null},
                new String[]{"IMP-ASCII-01", "12345678902", "Buyuk Harf", "BASARISIZ", null},
                new String[]{"IMP-ASCII-01", "12345678903", "Kucuk Harf", "beklemede", null},
                new String[]{"IMP-ASCII-01", "12345678904", "Esanlam", "Gecti", null},
                new String[]{"IMP-ASCII-01", "12345678905", "Esanlam Ikinci", "KALDI", null}));

        mockMvc.perform(multipart(IMPORT_URL).file(excelFile(file)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successCount").value(5))
                .andExpect(jsonPath("$.failureCount").value(0));
    }

    // ---------------------------------------------------------------- satir bazli hatalar

    /**
     * Ice aktarmanin en onemli davranisi: bir satirin hatasi digerlerini
     * dusurmemeli. Gecerli satirlar kaydedilir, hatali olanlar sebebiyle
     * birlikte raporlanir.
     */
    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_reportsRowErrorsWithoutDroppingValidRows() throws Exception {
        createExam("IMP-MIX-01");

        byte[] file = buildWorkbook(true, List.of(
                new String[]{"IMP-MIX-01", "12345678901", "Gecerli Satir", null, null},
                new String[]{"BOYLE-BIR-KOD-YOK", "12345678902", "Olmayan Sinav", null, null},
                new String[]{"IMP-MIX-01", "123", "Kisa TC", null, null},
                new String[]{"IMP-MIX-01", "", "Bos TC", null, null},
                new String[]{"", "12345678903", "Bos Kod", null, null},
                new String[]{"IMP-MIX-01", "12345678904", "", null, null},
                new String[]{"IMP-MIX-01", "12345678905", "Ikinci Gecerli", null, null}));

        mockMvc.perform(multipart(IMPORT_URL).file(excelFile(file)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(7))
                .andExpect(jsonPath("$.successCount").value(2))
                .andExpect(jsonPath("$.failureCount").value(5));
    }

    /**
     * Gecersiz durum degerinde kullaniciya "No enum constant
     * com.uab.backend.entity.ResultStatus.X" gibi bir Java mesaji gitmemeli;
     * ne yazabilecegi soylenmeli.
     */
    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_invalidStatus_explainsValidValues() throws Exception {
        createExam("IMP-ST-01");

        byte[] file = buildWorkbook(true, List.<String[]>of(
                new String[]{"IMP-ST-01", "12345678901", "Gecersiz Durum", "HERHANGIBIRSEY", null}));

        mockMvc.perform(multipart(IMPORT_URL).file(excelFile(file)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.failureCount").value(1))
                .andExpect(jsonPath("$.errors[0].reason", containsString("Basarili")))
                .andExpect(jsonPath("$.errors[0].reason", org.hamcrest.Matchers.not(containsString("enum"))));
    }

    /** Ayni dosyada tekrar eden satir da mukerrer sayilmali. */
    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_detectsDuplicateWithinSameFile() throws Exception {
        createExam("IMP-DUP-01");

        byte[] file = buildWorkbook(true, List.of(
                new String[]{"IMP-DUP-01", "12345678901", "Mukerrer Kisi", null, null},
                new String[]{"IMP-DUP-01", "12345678901", "Mukerrer Kisi", null, null}));

        mockMvc.perform(multipart(IMPORT_URL).file(excelFile(file)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successCount").value(1))
                .andExpect(jsonPath("$.failureCount").value(1))
                .andExpect(jsonPath("$.errors[0].reason", containsStringIgnoringCase("zaten kayitli")));
    }

    // ---------------------------------------------------------------- bos / anlamsiz dosyalar

    /**
     * Onceden bu durumlar "0 satir islendi" diyerek HTTP 200 donuyordu; kullanici
     * hicbir sey yuklenmedigi halde islemin basarili oldugunu saniyordu.
     */
    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_emptySheet_returnsExplicitError() throws Exception {
        byte[] file = buildWorkbook(true, List.of());

        mockMvc.perform(multipart(IMPORT_URL).file(excelFile(file)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsStringIgnoringCase("islenecek satir bulunamadi")));
    }

    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_noFileSelected_returnsExplicitError() throws Exception {
        MockMultipartFile empty = new MockMultipartFile("file", "bos.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[0]);

        mockMvc.perform(multipart(IMPORT_URL).file(empty))
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- guvenlik

    /**
     * Uzantisi .xlsx yapilmis bir PDF/calistirilabilir dosya POI'ye hic
     * ulasmamali; imza kontrolunde geri donmeli.
     */
    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_rejectsDisguisedNonExcelFile() throws Exception {
        byte[] pdfBytes = "%PDF-1.4\nbu bir excel dosyasi degil".getBytes(StandardCharsets.UTF_8);

        mockMvc.perform(multipart(IMPORT_URL).file(excelFile(pdfBytes)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsStringIgnoringCase("Excel dosyasi degil")));
    }

    /** Excel disi uzantilar (makro tasiyabilen .xlsm dahil) kabul edilmiyor. */
    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_rejectsNonExcelExtension() throws Exception {
        MockMultipartFile macroFile = new MockMultipartFile("file", "makrolu.xlsm",
                "application/vnd.ms-excel.sheet.macroEnabled.12", "PK".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart(IMPORT_URL).file(macroFile))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsStringIgnoringCase(".xlsx")));
    }

    /**
     * Zip bomb: xlsx aslinda bir zip arsivi. Cok yuksek sikistirma oranli bir
     * dosya acilirken bellegi doldurabilir. Uygulama cokmemeli, anlasilir bir
     * hata donmeli.
     */
    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_survivesZipBomb() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("bomb.bin"));
            byte[] zeros = new byte[1024 * 1024];
            for (int i = 0; i < 40; i++) {
                zip.write(zeros);
            }
            zip.closeEntry();
        }

        mockMvc.perform(multipart(IMPORT_URL).file(excelFile(out.toByteArray())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsStringIgnoringCase("okunamadi")));
    }

    /**
     * Enjeksiyon denemeleri duz metin olarak saklanmali; ne SQL olarak
     * calismali ne de hata uretmeli. (Ekranda gosterim tarafinda React kendi
     * kacisini yapiyor.)
     */
    @Test
    @WithMockUser(username = "11111111111", roles = "ADMIN")
    void import_storesInjectionPayloadsAsPlainText() throws Exception {
        createExam("IMP-SEC-01");

        byte[] file = buildWorkbook(true, List.of(
                new String[]{"IMP-SEC-01", "12345678901", "'; DROP TABLE exam_results; --", null, null},
                new String[]{"IMP-SEC-01", "12345678902", "<script>alert(1)</script>", null, null},
                new String[]{"IMP-SEC-01", "12345678903", "=cmd|' /c calc'!A1", null, null}));

        mockMvc.perform(multipart(IMPORT_URL).file(excelFile(file)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successCount").value(3));

        // Tablo hala yerinde ve okunabiliyorsa DROP calismamis demektir.
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/admin/exam-results"))
                .andExpect(status().isOk());
    }

    /** Yetkisiz kullanici ice aktarma ucuna erisememeli. */
    @Test
    @WithMockUser(username = "12345678901", roles = "CANDIDATE")
    void import_forbiddenForCandidate() throws Exception {
        byte[] file = buildWorkbook(true, List.<String[]>of(
                new String[]{"IMP-OK-01", "12345678901", "Aday Deneme", null, null}));

        mockMvc.perform(multipart(IMPORT_URL).file(excelFile(file)))
                .andExpect(status().isForbidden());
    }
}
