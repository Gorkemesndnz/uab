package com.uab.backend.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sessiz yenileme (refresh token) davranisi.
 *
 * COZULEN SORUN: erisim token'i 1 saat yasiyordu ve localStorage'da
 * duruyordu. Iki secenek de kotuydu -- sureyi uzatmak calinan token'in
 * omrunu uzatir, kisaltmak kullaniciyi is ortasinda disari atardi.
 *
 * YENI DUZEN iki anahtarli otel mantigi:
 *   - Erisim token'i (oda karti): 15 dk, YALNIZCA tarayici belleginde.
 *   - Yenileme token'i (resepsiyon karti): 12 saat, HttpOnly cerezde,
 *     hicbir kapiyi acmaz -- sadece yeni oda karti verir.
 *
 * Kazanc: kullanici hic disari atilmiyor, ama calinan bir erisim
 * token'inin ise yaradigi sure 1 saatten 15 dakikaya iniyor.
 *
 * BURADAKI EN KRITIK TESTLER:
 *   - yenilemeTokeni_javascriptTarafindanOkunamaz (HttpOnly)
 *   - yenilemeTokeni_govdedeDONMEZ
 *   - kullanilmisToken_tekrarKullanilirsaZincirKAPANIR (hirsizlik tespiti)
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class RefreshTokenIntegrationTest {

    /** V2 ile gelen admin (bkz. README > Test Kullanicilari). */
    private static final String ADMIN_TC = "11111111111";
    private static final String ADMIN_SIFRE = "111111111";

    private static final String KORUMALI_UC = "/api/admin/exams";

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> "test-ortami-icin-en-az-32-karakter-uzunlugunda-gizli-anahtar");
        registry.add("app.jwt.expiration-ms", () -> "900000");
        // application.yaml'daki gercek varsayilanla AYNI tutuluyor (12 saat).
        // Farkli olsaydi asagidaki omur testi uretimde gecerli olmayan bir
        // sayiyi dogrulardi -- yesil yanar ama hicbir sey korumazdi.
        registry.add("app.jwt.refresh-expiration-ms", () -> "43200000");
        registry.add("app.crypto.tc-search-key", () -> "dGVzdC10Yy1hcmFtYS1hbmFodGFyaS0zMi1iYXl0ISE=");
        registry.add("app.crypto.tc-cipher-key", () -> "dGVzdC10Yy1zaWZyZWxlbWUtYW5haHRhcmktMzJiISE=");

        // Kilit bu testin konusu degil.
        registry.add("app.security.login.max-account-failures", () -> "100");
        registry.add("app.security.login.max-ip-failures", () -> "500");
    }

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private LoginAttemptService loginAttemptService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        loginAttemptService.clearAll();
    }

    private MvcResult girisYap() throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{\"tcNo\":\"" + ADMIN_TC + "\",\"password\":\"" + ADMIN_SIFRE + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    private static Cookie yenilemeCerezi(MvcResult sonuc) {
        return sonuc.getResponse().getCookie(RefreshTokenCookie.AD);
    }

    private String erisimTokeni(MvcResult sonuc) throws Exception {
        return objectMapper.readTree(sonuc.getResponse().getContentAsString())
                .get("token").asText();
    }

    // --- Cerezin kendisi -------------------------------------------------

    /**
     * EN KRITIK TEST: cerez JavaScript'e kapali olmali.
     *
     * HttpOnly olmasaydi sayfadaki herhangi bir XSS acigi 7 GUNLUK
     * token'i dogrudan okurdu. O durumda bu isin tamami ters teperdi:
     * 1 saatlik bir token yerine cok daha uzun omurlu bir hedef koymus olurduk.
     */
    @Test
    void yenilemeTokeni_javascriptTarafindanOkunamaz() throws Exception {
        Cookie cerez = yenilemeCerezi(girisYap());

        assertThat(cerez).as("Giriste yenileme cerezi verilmeli").isNotNull();
        assertThat(cerez.isHttpOnly())
                .as("HttpOnly olmali; aksi halde XSS ile okunabilir")
                .isTrue();
    }

    /**
     * Token yanit GOVDESINDE donmemeli.
     *
     * Donseydi frontend onu okuyabilir ve -- iyi niyetle bile --
     * localStorage'a yazabilirdi. HttpOnly cerezin butun anlami, bu
     * degerin JavaScript'in eline HIC gecmemesi.
     */
    @Test
    void yenilemeTokeni_govdedeDONMEZ() throws Exception {
        MvcResult giris = girisYap();
        String govde = giris.getResponse().getContentAsString();
        String cerezDegeri = yenilemeCerezi(giris).getValue();

        assertThat(govde)
                .as("Yenileme token'i govdede gecmemeli")
                .doesNotContain(cerezDegeri);
        assertThat(govde).doesNotContain("refresh");
    }

    /**
     * Cerez yalnizca yenileme yoluna gitmeli.
     *
     * Path kisiti olmasaydi cerez HER istekte tasinirdi; token'in aga
     * ciktigi yuzey gereksiz yere buyurdu. Bu haliyle gunde yalnizca
     * birkac yenileme isteginde gidiyor.
     */
    @Test
    void yenilemeCerezi_yalnizcaYenilemeYolunaGider() throws Exception {
        assertThat(yenilemeCerezi(girisYap()).getPath())
                .isEqualTo("/api/auth/refresh");
    }

    // --- Yenileme akisi --------------------------------------------------

    /**
     * ASIL AKIS: cerezle yeni bir erisim token'i alinabilmeli.
     *
     * Bu calismasaydi kullanici 15 dakikada bir giris ekranina atilirdi
     * -- yani erisim token'ini kisaltmanin bedeli dogrudan kullaniciya
     * cikardi.
     */
    @Test
    void gecerliCerez_yeniErisimTokeniVerir() throws Exception {
        MvcResult giris = girisYap();
        String ilkToken = erisimTokeni(giris);

        MvcResult yenileme = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(yenilemeCerezi(giris)))
                .andExpect(status().isOk())
                .andReturn();

        String yeniToken = erisimTokeni(yenileme);

        assertThat(yeniToken).isNotBlank();
        assertThat(yeniToken)
                .as("Her yenilemede YENI bir token uretilmeli")
                .isNotEqualTo(ilkToken);
    }

    /** Yenilemeden gelen token gercekten calismali. */
    @Test
    void yenilenenToken_korumaliUcaGirebilir() throws Exception {
        MvcResult giris = girisYap();

        MvcResult yenileme = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(yenilemeCerezi(giris)))
                .andExpect(status().isOk())
                .andReturn();

        mockMvc.perform(get(KORUMALI_UC)
                        .header("Authorization", "Bearer " + erisimTokeni(yenileme)))
                .andExpect(status().isOk());
    }

    /**
     * ROTASYON: yenilemeden sonra cerez de degismeli.
     *
     * Degismeseydi ayni uzun omurlu deger omru boyunca tekrar tekrar
     * aga cikardi; ustelik asagidaki hirsizlik tespiti de imkansiz
     * olurdu -- "bu token daha once kullanildi mi" sorusunu sorabilmek
     * icin her token'in tek kullanimlik olmasi gerekiyor.
     */
    @Test
    void yenilemeSonrasi_cerezDeDegisir() throws Exception {
        MvcResult giris = girisYap();
        Cookie ilkCerez = yenilemeCerezi(giris);

        MvcResult yenileme = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(ilkCerez))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(yenilemeCerezi(yenileme).getValue())
                .as("Her yenilemede cerez de yenilenmeli (rotasyon)")
                .isNotEqualTo(ilkCerez.getValue());
    }

    // --- Hirsizlik tespiti -----------------------------------------------

    /**
     * EN KRITIK GUVENLIK TESTI: kullanilmis token tekrar gelirse zincir
     * komple kapanmali.
     *
     * SENARYO: saldirgan yenileme token'ini caldi. Iki taraf da ayni
     * token'i kullanmaya calisacak. Ilk kullanan yeni bir token alir,
     * ikincisi ELINDE ARTIK KULLANILMIS bir token'la gelir.
     *
     * Normal bir istemcide bu asla olmaz -- her token bir kez kullanilir.
     * Olduysa ortada bir kopya var demektir. Hangisinin saldirgan
     * oldugunu ayirt edemeyiz, bu yuzden ikisini de disari atariz:
     * mesru kullanici yeniden giris yapar, saldirgan ise elinde calisan
     * hicbir sey kalmaz.
     */
    @Test
    void kullanilmisToken_tekrarKullanilirsaZincirKAPANIR() throws Exception {
        MvcResult giris = girisYap();
        Cookie calinanCerez = yenilemeCerezi(giris);

        // 1) Mesru kullanici yeniler -> yeni cerez alir.
        MvcResult ilkYenileme = mockMvc.perform(post("/api/auth/refresh")
                        .cookie(calinanCerez))
                .andExpect(status().isOk())
                .andReturn();
        Cookie yeniCerez = yenilemeCerezi(ilkYenileme);

        // 2) Saldirgan ESKI (kullanilmis) cerezle gelir -> reddedilir.
        mockMvc.perform(post("/api/auth/refresh").cookie(calinanCerez))
                .andExpect(status().isUnauthorized());

        // 3) ASIL KONTROL: mesru kullanicinin YENI cerezi de artik
        //    calismamali. Zincirin tamami kapatildi.
        //
        //    Bu adim olmasaydi saldirgan sadece bir kez engellenirdi;
        //    oysa token'i calmis olmasi, o oturuma ait her seyin
        //    guvenilmez oldugu anlamina geliyor.
        mockMvc.perform(post("/api/auth/refresh").cookie(yeniCerez))
                .andExpect(status().isUnauthorized());
    }

    /** Bilinmeyen token reddedilmeli. */
    @Test
    void bilinmeyenToken_reddedilir() throws Exception {
        mockMvc.perform(post("/api/auth/refresh")
                        .cookie(new Cookie(RefreshTokenCookie.AD, "uydurma-token-degeri")))
                .andExpect(status().isUnauthorized());
    }

    /** Cerez hic yoksa 401 donmeli. */
    @Test
    void cerezYoksa_401Doner() throws Exception {
        mockMvc.perform(post("/api/auth/refresh"))
                .andExpect(status().isUnauthorized());
    }

    // --- Cikisla iliskisi ------------------------------------------------

    /**
     * KRITIK: cikis yenileme zincirini de kapatmali.
     *
     * Kapatmasaydi cikis yapmak anlamsiz olurdu: erisim token'i iptal
     * edilirdi ama elindeki yenileme token'iyla saldirgan hemen yenisini
     * alirdi. Asama 3'te kapattigimiz acik, arka kapidan geri gelirdi.
     */
    @Test
    void cikis_yenilemeZincirininDeKapatir() throws Exception {
        MvcResult giris = girisYap();
        Cookie cerez = yenilemeCerezi(giris);

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + erisimTokeni(giris))
                        .cookie(cerez))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/auth/refresh").cookie(cerez))
                .andExpect(status().isUnauthorized());
    }

    /** Cikis, cerezi tarayicidan da sildirmeli. */
    @Test
    void cikis_cereziSildirir() throws Exception {
        MvcResult giris = girisYap();

        MvcResult cikis = mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + erisimTokeni(giris))
                        .cookie(yenilemeCerezi(giris)))
                .andReturn();

        Cookie silmeCerezi = yenilemeCerezi(cikis);
        assertThat(silmeCerezi).isNotNull();
        assertThat(silmeCerezi.getMaxAge())
                .as("maxAge=0 tarayiciya 'bunu hemen unut' der")
                .isZero();
    }

    // --- Erisim token'i omru ---------------------------------------------

    /**
     * Erisim token'i 15 dakikayi asmamali.
     *
     * Bu sayinin kendisi bir guvenlik karari: calinan token'in ise
     * yaradigi sure. Birinin gelip "kullanicilar cok atiliyor" diye
     * sureyi uzatmasi, yenileme mekanizmasinin varlik sebebini ortadan
     * kaldirir -- zaten atilmiyorlar, sessiz yenileme var.
     */
    @Test
    void erisimTokeni_onBesDakikayiAsmaz() throws Exception {
        String token = erisimTokeni(girisYap());

        String payload = new String(java.util.Base64.getUrlDecoder()
                .decode(token.split("\\.")[1]));
        var claims = objectMapper.readTree(payload);

        long omurSaniye = claims.get("exp").asLong() - claims.get("iat").asLong();

        assertThat(omurSaniye)
                .as("Erisim token'i en fazla 15 dakika yasamali")
                .isLessThanOrEqualTo(900);
    }

    // --- Yenileme cerezi omru ----------------------------------------------

    /**
     * Yenileme cerezi 12 saati asmamali.
     *
     * Bu sayi da bir guvenlik karari: oturumun GECELEMEDIGI sure.
     * Onceden 7 gundu ve sonucu suydu -- tarayici kapatilip ertesi gun
     * acildiginda yonetici paneli dogrudan aciliyor, giris ekrani hic
     * gorunmuyordu. Bu panel butun adaylarin TC kimlik numaralarina
     * eristigi icin, ortak bir bilgisayarda o makineye oturan herkes
     * ayni yetkiyi devraliyordu.
     *
     * 12 saat bir calisma gununu kapsar: gun icinde tekrar sifre
     * sorulmaz, ertesi sabah sorulur.
     *
     * Bu test cerezin maxAge'ini olcuyor, yani tarayiciya SOYLENEN sureyi.
     * Sunucudaki kaydin son kullanma tarihi de ayni ayardan besleniyor
     * (bkz. RefreshTokenService.tokenOmru).
     */
    @Test
    void yenilemeCerezi_onIkiSaatiAsmaz() throws Exception {
        Cookie cerez = yenilemeCerezi(girisYap());

        assertThat(cerez).isNotNull();
        assertThat(cerez.getMaxAge())
                .as("Yenileme cerezi en fazla 12 saat yasamali")
                .isLessThanOrEqualTo(43200);
    }
}
