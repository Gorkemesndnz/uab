package com.uab.backend.edevlet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.uab.backend.crypto.TcNoProtector;
import com.uab.backend.entity.LoginMethod;
import com.uab.backend.entity.Role;
import com.uab.backend.entity.User;
import com.uab.backend.repository.UserRepository;
import com.uab.backend.security.LoginAttemptService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * E-devlet giris kapisinin uctan uca davranisi.
 *
 * ONEMLI SINIR: burada e-devlet'in GERCEK davranisi test edilmiyor --
 * dokuman elimizde olmadigi icin sahte bir saglayici kullaniliyor.
 * Test edilen sey, e-devlet dogrulamayi yaptiktan SONRA bizim tarafimizda
 * olan her sey: TC nereye yaziliyor, nereye sizmiyor, hangi korumalar
 * calisiyor. Gercek saglayici geldiginde bu testlerin hicbiri degismez.
 *
 * Asil sorular:
 *   1) TC acik metin olarak hicbir yere dusuyor mu (veritabani, denetim)?
 *   2) Yeni kayit dogru rolle ve sifresiz aciliyor mu?
 *   3) E-devlet hesabi sifreyle girebiliyor mu (girmemeli)?
 *   4) Onceki asamalarin korumalari bu kapida da isliyor mu?
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class EDevletLoginIntegrationTest {

    /** Seed'de olmayan, e-devletle ilk kez girecek aday. */
    private static final String YENI_ADAY_TC = "34567890123";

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
        registry.add("app.security.login.max-account-failures", () -> "100");
        registry.add("app.security.login.max-ip-failures", () -> "500");
    }

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TcNoProtector tcNoProtector;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        loginAttemptService.clearAll();

        // Onceki testin actigi kayit bu testi etkilemesin.
        userRepository.findByTcHash(tcNoProtector.searchHash(YENI_ADAY_TC))
                .ifPresent(userRepository::delete);
    }

    /** Sahte saglayicinin bekledigi bicim: "tc:ad:soyad". */
    private ResultActions edevletGiris(String kod) throws Exception {
        return mockMvc.perform(post("/api/auth/edevlet/login")
                .contentType("application/json")
                .content("{\"authorizationCode\":\"" + kod + "\"}"));
    }

    private ResultActions sifreyleGiris(String tcNo, String sifre) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType("application/json")
                .content("{\"tcNo\":\"" + tcNo + "\",\"password\":\"" + sifre + "\"}"));
    }

    private String tokenAl(ResultActions sonuc) throws Exception {
        String govde = sonuc.andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(govde);
        return json.get("token").asText();
    }

    // --- Temel akis ------------------------------------------------------

    /**
     * Sistemde kayitli olmayan aday e-devletle girebilmeli.
     *
     * Aday sonuclari exam_results'a yukleniyor, users'a degil; yani
     * e-devletle giren adayin cogunlugu sistemde kayitli olmayacak.
     * Kaydi acmamak, dogrulanmis bir kullaniciyi disarida birakmak olurdu.
     */
    @Test
    void kayitliOlmayanAday_ilkGiristeKaydiAcilir() throws Exception {
        edevletGiris(YENI_ADAY_TC + ":Ahmet:Yilmaz").andExpect(status().isOk());

        Optional<User> kayit = userRepository.findByTcHash(tcNoProtector.searchHash(YENI_ADAY_TC));
        assertThat(kayit).isPresent();
        assertThat(kayit.get().getRole()).isEqualTo(Role.CANDIDATE);
        assertThat(kayit.get().getLoginMethod()).isEqualTo(LoginMethod.EDEVLET);
        assertThat(kayit.get().isCreatedViaEdevlet()).isTrue();
        assertThat(kayit.get().getFirstName()).isEqualTo("Ahmet");
    }

    /**
     * Ikinci giris YENI kayit acmamali; mevcut kayda baglanmali.
     * Acsaydi ayni kisi icin coklu kayit olusur, sonuclari bolunurdu.
     */
    @Test
    void ikinciGiris_yeniKayitAcmaz() throws Exception {
        edevletGiris(YENI_ADAY_TC + ":Ahmet:Yilmaz").andExpect(status().isOk());
        edevletGiris(YENI_ADAY_TC + ":Ahmet:Yilmaz").andExpect(status().isOk());

        List<User> hepsi = userRepository.findAll().stream()
                .filter(u -> tcNoProtector.searchHash(YENI_ADAY_TC).equals(u.getTcHash()))
                .toList();
        assertThat(hepsi).hasSize(1);
    }

    /** Uretilen token gercekten calismali; yoksa giris bir ise yaramaz. */
    @Test
    void uretilenToken_korumaliUcaGirebilir() throws Exception {
        String token = tokenAl(edevletGiris(YENI_ADAY_TC + ":Ahmet:Yilmaz").andExpect(status().isOk()));

        mockMvc.perform(get("/api/candidate/results").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    // --- TC korumasi -----------------------------------------------------

    /**
     * ASIL TEST: acik TC hicbir tabloda durmamali.
     *
     * Butun satiri metne cevirip tariyoruz, tek tek sutun adi vermiyoruz:
     * asil risk UNUTULAN bir sutun. Ayni yaklasim denetim kaydi
     * duzeltmesinde de gercek bir sizintiyi yakalamisti.
     */
    @Test
    void acikTc_veritabaninaYazilmaz() throws Exception {
        edevletGiris(YENI_ADAY_TC + ":Ahmet:Yilmaz").andExpect(status().isOk());

        List<String> kullaniciSatirlari = jdbcTemplate.queryForList(
                "SELECT users::text FROM users", String.class);

        assertThat(kullaniciSatirlari).isNotEmpty();
        assertThat(kullaniciSatirlari)
                .allSatisfy(satir -> assertThat(satir).doesNotContain(YENI_ADAY_TC));
    }

    /**
     * Denetim kaydi da acik TC birakmamali.
     *
     * Bu, Asama 0'da kapattigimiz acigin yeni kapidan geri gelmedigini
     * dogrular: veritabanindaki sutunu sifreleyip ayni degeri denetim
     * kaydina duz metin yazmak, korumayi bastan anlamsiz kilardi.
     */
    @Test
    void acikTc_denetimKaydinaYazilmaz() throws Exception {
        edevletGiris(YENI_ADAY_TC + ":Ahmet:Yilmaz").andExpect(status().isOk());

        List<String> denetimSatirlari = jdbcTemplate.queryForList(
                "SELECT audit_logs::text FROM audit_logs", String.class);

        assertThat(denetimSatirlari)
                .allSatisfy(satir -> assertThat(satir).doesNotContain(YENI_ADAY_TC));
    }

    // --- Sifreyle giris engeli -------------------------------------------

    /**
     * KRITIK: e-devlet hesabi sifreyle giremez.
     *
     * Bu hesaplarin password_hash sutununda BCrypt bicimine uymayan bir
     * isaret deger duruyor. Eger bir gun o deger "bos" ya da "null" olarak
     * yorumlanirsa, sifresiz hesaplara sifresiz giris acilirdi. Test bunu
     * bekliyor.
     */
    @Test
    void edevletHesabi_sifreyleGiremez() throws Exception {
        edevletGiris(YENI_ADAY_TC + ":Ahmet:Yilmaz").andExpect(status().isOk());

        sifreyleGiris(YENI_ADAY_TC, "").andExpect(status().isUnauthorized());
        sifreyleGiris(YENI_ADAY_TC, "herhangi").andExpect(status().isUnauthorized());
    }

    /**
     * Yonetici hesabi e-devlet girisinden ETKILENMEMELI.
     *
     * Bir yoneticinin giris yolunu disaridan gelen bir istekle
     * degistirebilmek, yetki yukseltmeye acik kapi birakirdi.
     */
    @Test
    void yoneticiHesabi_edevletGirisindenEtkilenmez() throws Exception {
        edevletGiris(ADMIN_TC + ":Admin:Admin").andExpect(status().isOk());

        User admin = userRepository.findByTcHash(tcNoProtector.searchHash(ADMIN_TC)).orElseThrow();
        assertThat(admin.getLoginMethod()).isEqualTo(LoginMethod.PASSWORD);
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);

        // Sifreyle girisi hala calismali.
        sifreyleGiris(ADMIN_TC, ADMIN_SIFRE).andExpect(status().isOk());
    }

    /**
     * Disaridan gelen giris asla yonetici hesabi olusturamamali.
     * Yeni kayitlarda rol her zaman CANDIDATE.
     */
    @Test
    void yeniKayit_dahaYuksekYetkiAlamaz() throws Exception {
        edevletGiris(YENI_ADAY_TC + ":Ahmet:Yilmaz").andExpect(status().isOk());

        User kayit = userRepository.findByTcHash(tcNoProtector.searchHash(YENI_ADAY_TC)).orElseThrow();
        assertThat(kayit.getRole()).isEqualTo(Role.CANDIDATE);
    }

    // --- Gecersiz girdiler -----------------------------------------------

    @Test
    void bosKod_reddedilir() throws Exception {
        edevletGiris("").andExpect(status().isUnauthorized());
    }

    /**
     * E-devlet'ten bicimsiz TC gelirse reddedilmeli.
     *
     * Disaridan gelen hicbir degere sorgusuz guvenilmez: bicimsiz bir
     * deger parmak izine cevrilip veritabanina yazilirsa temizlemesi zor
     * bir kirlilik birakir.
     */
    @Test
    void bicimsizTc_reddedilirVeKayitAcilmaz() throws Exception {
        long kayitSayisi = userRepository.count();

        edevletGiris("123:Ahmet:Yilmaz").andExpect(status().isUnauthorized());
        edevletGiris("abcdefghijk:Ahmet:Yilmaz").andExpect(status().isUnauthorized());

        assertThat(userRepository.count()).isEqualTo(kayitSayisi);
    }

    /**
     * E-devlet ad/soyad vermezse kayit yine acilmali -- yer tutucu isimle.
     * Kimlik dogrulanmis durumda; isim eksikligi girisi engellememeli.
     */
    @Test
    void adSoyadGelmezse_kayitYerTutucuIsimleAcilir() throws Exception {
        edevletGiris(YENI_ADAY_TC).andExpect(status().isOk());

        User kayit = userRepository.findByTcHash(tcNoProtector.searchHash(YENI_ADAY_TC)).orElseThrow();
        assertThat(kayit.getFirstName()).isNotBlank();
        assertThat(kayit.getLastName()).isNotBlank();
    }

    // --- Onceki asamalarin korumalari -------------------------------------

    /**
     * Asama 3'un oturum iptali bu kapida da calismali.
     *
     * Calismasaydi e-devletle giren biri cikis yapamaz, token'i suresi
     * dolana kadar gecerli kalirdi -- yani yeni kapi eski acigi geri
     * getirirdi.
     */
    @Test
    void edevletTokeni_cikisIleIptalEdilebilir() throws Exception {
        String token = tokenAl(edevletGiris(YENI_ADAY_TC + ":Ahmet:Yilmaz").andExpect(status().isOk()));

        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/candidate/results").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    /**
     * E-devlet girisi aday yetkisi vermeli, yonetici yetkisi degil.
     * Aksi halde e-devletle giren herkes yonetici ekranina girebilirdi.
     */
    @Test
    void edevletTokeni_yoneticiUclarinaGiremez() throws Exception {
        String token = tokenAl(edevletGiris(YENI_ADAY_TC + ":Ahmet:Yilmaz").andExpect(status().isOk()));

        mockMvc.perform(get("/api/admin/exams").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }
}
