package com.uab.backend.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.uab.backend.entity.AuditLog;
import com.uab.backend.repository.AuditLogRepository;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cikis yapmanin token'i GERCEKTEN gecersiz kilmasi.
 *
 * ONCEKI DURUM: "Cikis yap" dugmesi token'i yalnizca tarayicidan siliyordu.
 * Backend o token'i suresi dolana kadar (varsayilan 1 saat) kabul etmeye
 * devam ediyordu. Yani token bir yerden ele gecmisse -- paylasilan bir
 * bilgisayar, tarayici gecmisi, bir kayit dosyasi -- cikis yapmak saldirgani
 * durdurmuyordu. Kullanici korundugunu saniyordu; korunmuyordu.
 *
 * Buradaki testler o davranisi tersine cevirdigimizi kanitlar. Ozellikle
 * cikistan SONRA ayni token'la korumali bir uca gidilmesi denenir: asil
 * soru "token silindi mi" degil, "silinen token hala calisiyor mu".
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class LogoutIntegrationTest {

    /** V2 ile gelen admin (bkz. README > Test Kullanicilari). */
    private static final String ADMIN_TC = "11111111111";
    private static final String ADMIN_SIFRE = "111111111";

    /** Admin yetkisi isteyen, kimliksiz erisilemeyen bir uc. */
    private static final String KORUMALI_UC = "/api/admin/exams";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> "test-ortami-icin-en-az-32-karakter-uzunlugunda-gizli-anahtar");
        registry.add("app.jwt.expiration-ms", () -> "3600000");
        registry.add("app.crypto.tc-search-key", () -> "dGVzdC10Yy1hcmFtYS1hbmFodGFyaS0zMi1iYXl0ISE=");
        registry.add("app.crypto.tc-cipher-key", () -> "dGVzdC10Yy1zaWZyZWxlbWUtYW5haHRhcmktMzJiISE=");

        // Kilit bu testin konusu degil; onceki testlerden kalan sayac
        // buradaki girisleri engellemesin diye esik genis birakildi.
        registry.add("app.security.login.max-account-failures", () -> "100");
        registry.add("app.security.login.max-ip-failures", () -> "500");
    }

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Autowired
    private AuditLogRepository auditLogRepository;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        loginAttemptService.clearAll();
    }

    private String girisYapVeTokenAl() throws Exception {
        String govde = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{\"tcNo\":\"" + ADMIN_TC + "\",\"password\":\"" + ADMIN_SIFRE + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode json = objectMapper.readTree(govde);
        return json.get("token").asText();
    }

    private org.springframework.test.web.servlet.ResultActions korumaliUcaGit(String token) throws Exception {
        return mockMvc.perform(get(KORUMALI_UC).header("Authorization", "Bearer " + token));
    }

    private org.springframework.test.web.servlet.ResultActions cikisYap(String token) throws Exception {
        return mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token));
    }

    /**
     * Once temel varsayimi dogrulariz: taze token korumali uca giriyor.
     * Bu olmadan asagidaki testin "cikis calisti" demesi anlamsiz olurdu --
     * token zaten en bastan gecersizse fark goremezdik.
     */
    @Test
    void tazeToken_korumaliUcaGirebilir() throws Exception {
        String token = girisYapVeTokenAl();

        korumaliUcaGit(token).andExpect(status().isOk());
    }

    /**
     * ASIL TEST: cikistan sonra AYNI token artik kabul edilmemeli.
     *
     * Bu testin kirmizi oldugu hali acigin kendisiydi: cikis yapiliyor,
     * token yine de calismaya devam ediyordu.
     */
    @Test
    void cikistanSonra_ayniTokenReddedilir() throws Exception {
        String token = girisYapVeTokenAl();
        korumaliUcaGit(token).andExpect(status().isOk());

        cikisYap(token).andExpect(status().isNoContent());

        korumaliUcaGit(token).andExpect(status().isUnauthorized());
    }

    /**
     * Cikis yapmak KULLANICIYI degil yalnizca O OTURUMU kapatmali.
     *
     * Telefonundan cikis yapan biri, bilgisayarindaki oturumunun da
     * dusmesini beklemez. Iptal token bazinda olmali, kullanici bazinda degil.
     */
    @Test
    void cikis_ayniKullanicininDigerOturumunuDusurmez() throws Exception {
        String birinciOturum = girisYapVeTokenAl();
        String ikinciOturum = girisYapVeTokenAl();

        cikisYap(birinciOturum).andExpect(status().isNoContent());

        korumaliUcaGit(birinciOturum).andExpect(status().isUnauthorized());
        korumaliUcaGit(ikinciOturum).andExpect(status().isOk());
    }

    /**
     * Ayni token'la ikinci kez cikis istegi 401 doner -- ve bu DOGRU davranis.
     *
     * Ilk bakista "cikis yapmak hata vermemeli" demek cazip. Ama ikinci
     * istek gercekten kimliksiz: token bir onceki cagride iptal edildi,
     * dolayisiyla filtreden gecemiyor. Buraya ozel bir kacamak acmak,
     * iptal edilmis token'in korumali bir uca girebilmesi demekti -- yani
     * bu asamada kapattigimiz acigin ta kendisini geri getirirdi.
     *
     * Kullanici acisindan bir kayip yok: istedigi sonuc (oturum kapali)
     * zaten saglanmis durumda. Istemcinin bunu hata olarak gostermemesi
     * gerekir; o istemcinin isi, backend'in degil (bkz. AuthContext).
     */
    @Test
    void ikinciCikisIstegi_tokenArtikGecersizOldugundan401Doner() throws Exception {
        String token = girisYapVeTokenAl();

        cikisYap(token).andExpect(status().isNoContent());
        cikisYap(token).andExpect(status().isUnauthorized());
    }

    /**
     * Token'siz cikis istegi 401 donmeli.
     *
     * Cikis ucunu "herkese acik" yapmak cazip gorunur ama kimligi
     * dogrulanmamis bir istegin iptal listesine kayit dusurebilmesi,
     * saldirganin listeyi sisirmesine izin verirdi.
     */
    @Test
    void tokensizCikisIstegi_reddedilir() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------- denetim kaydi

    /**
     * ASIL TEST: cikis denetim kaydina yazilmali.
     *
     * Onceden yalnizca girisler kaydediliyordu. Bir olay incelemesinde
     * "bu kisi ne zamandan ne zamana kadar TC verisine erisebildi"
     * sorusunun ikinci yarisi cevapsiz kaliyordu: oturumun basladigi an
     * biliniyor, bittigi an bilinmiyordu.
     */
    @Test
    void cikis_denetimKaydinaYazilir() throws Exception {
        long oncekiSayi = cikisKayitlari().size();

        cikisYap(girisYapVeTokenAl()).andExpect(status().isNoContent());

        List<AuditLog> kayitlar = cikisKayitlari();
        assertThat(kayitlar)
                .as("cikis icin denetim kaydi olusmaliydi")
                .hasSize((int) oncekiSayi + 1);
        assertThat(kayitlar.get(kayitlar.size() - 1).getDetail()).isEqualTo("Çıkış yapıldı");
    }

    /**
     * KRITIK: kayitta TC ACIK yazmamali.
     *
     * Denetim tablosu kalici ve her cikista bir satir uretiyor. TC acik
     * yazilsaydi asil tablodaki sifrelemenin anlami kalmazdi -- ayni
     * veritabaninda, sifresiz, ustelik tarihce halinde dururdu. Giris
     * kayitlarinda bu zaten boyle; cikis onlardan ayrismamali.
     */
    @Test
    void cikisKaydi_tcAcikYazmaz() throws Exception {
        cikisYap(girisYapVeTokenAl()).andExpect(status().isNoContent());

        AuditLog kayit = sonCikisKaydi();

        assertThat(kayit.getActorUsername())
                .as("cikis kaydinda TC acik yazmamali")
                .doesNotContain(ADMIN_TC);
        assertThat(kayit.getActorUsername())
                .as("kaydi okuyan insan kimi gordugunu anlayabilmeli")
                .endsWith(ADMIN_TC.substring(ADMIN_TC.length() - 2));
    }

    /**
     * Cikis kaydi, giris kaydiyla AYNI kisiye baglanabilmeli.
     *
     * Parmak izi (entity_id) olmasaydi elimizde yalnizca maskeli TC
     * kalirdi; "*********11" ile biten butun kullanicilar ayni gorunur,
     * oturumun basi ile sonu birbirine baglanamazdi.
     */
    @Test
    void cikisKaydi_girisKaydiylaAyniParmakIzineSahip() throws Exception {
        cikisYap(girisYapVeTokenAl()).andExpect(status().isNoContent());

        String girisParmakIzi = sonKayit("LOGIN_SUCCESS").getEntityId();
        String cikisParmakIzi = sonCikisKaydi().getEntityId();

        assertThat(cikisParmakIzi)
                .as("ayni kisinin girisi ile cikisi birbirine baglanabilmeli")
                .isNotNull()
                .isEqualTo(girisParmakIzi);
    }

    private List<AuditLog> cikisKayitlari() {
        return auditLogRepository.findAll().stream()
                .filter(kayit -> "LOGOUT".equals(kayit.getAction()))
                .toList();
    }

    private AuditLog sonCikisKaydi() {
        return sonKayit("LOGOUT");
    }

    private AuditLog sonKayit(String action) {
        List<AuditLog> kayitlar = auditLogRepository.findAll().stream()
                .filter(kayit -> action.equals(kayit.getAction()))
                .toList();
        assertThat(kayitlar).as("%s kaydi bulunamadi", action).isNotEmpty();
        return kayitlar.get(kayitlar.size() - 1);
    }
}
