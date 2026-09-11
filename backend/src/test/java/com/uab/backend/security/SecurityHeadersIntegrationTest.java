package com.uab.backend.security;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Tarayiciya gonderilen guvenlik basliklari.
 *
 * ONCEKI DURUM: SecurityConfig'de hic headers(...) tanimi yoktu.
 *
 * NE EKSIKTI, NE ZATEN VARDI -- bu ayrimi sabotaj denemesiyle olctuk
 * (headers blogu sokulup testler kosuldu):
 *
 *   EKSIK OLANLAR (blok sokulunce kirmizi):
 *     - Content-Security-Policy
 *     - Referrer-Policy
 *
 *   SPRING'IN VARSAYILANI (blok sokulunce de yesil):
 *     - X-Frame-Options: DENY
 *     - X-Content-Type-Options: nosniff
 *     - HSTS gelistirmede kapali
 *
 * Varsayilan gelenler icin de test tutuyoruz, ama sebebi farkli: onlari
 * BIZ eklemedik, KAYBETMEYELIM diye bekciligini yapiyoruz. Spring'in
 * varsayilani surum yukseltmesinde degisebilir; headers blogunda yanlis
 * bir cagri o varsayilani sessizce kapatabilir. Bu testler o gun konusur.
 *
 * Bu ayrimi burada yaziyoruz cunku aksi halde okuyan kisi bes basligin da
 * bizim eklememizle geldigini sanir -- ve gereksiz yere korunmus hisseder.
 *
 * NEDEN ONEMLI: yonetici paneli baska bir sitenin gorunmez bir cercevesine
 * gomulebilseydi, saldirgan kendi sayfasinin uzerine bizim panelimizi
 * seffaf olarak yerlestirip kullaniciya "buraya tikla" dedirtebilirdi --
 * kullanici aslinda bizim panelimizdeki bir dugmeye basmis olurdu. Kendi
 * oturumuyla, kendi yetkisiyle. Buna tiklama hirsizligi deniyor ve tek
 * satirlik bir baslikla tamamen kapaniyor.
 *
 * NEDEN GERCEK YANITTAN OKUYORUZ: asil soru "konfigurasyonda ne yaziyor"
 * degil, "tarayiciya ne gidiyor". Ayar dogru gorunup baslik yine de
 * gitmiyor olabilir (bir filtre ezebilir, bir yol zincirin disinda
 * kalabilir). O yuzden gercek bir istek atip yanitin basliklarina bakiyoruz.
 *
 * HSTS IKI YERDE TEST EDILIR, cunku iki ayri soru var:
 *   - burada: gelistirmede GONDERILMIYOR mu? (asagida)
 *   - ProdProfileConfigTest > uretimde_hstsAcik: uretimde aciliyor mu?
 * Uretim profilini ayaga kaldirmak DB_URL gibi uretim degiskenlerini
 * zorunlu kildigi icin o taraf dosyadan okunarak dogrulaniyor.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@WebAppConfiguration
@Testcontainers
class SecurityHeadersIntegrationTest {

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

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    /**
     * Basliklar her yanitta bulunmali; kimlik dogrulamasi basarisiz olsa
     * bile. Bu yuzden bos govdeyle giris ucuna gidiyoruz: 400/401 donecek,
     * bizi ilgilendiren yanitin kendisi degil basliklari.
     */
    private MvcResult herhangiBirYanit() throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{}"))
                .andReturn();
    }

    /**
     * Sayfa baska bir siteye gomulememeli.
     *
     * BEKCILIK TESTI: bu basligi Spring zaten varsayilan olarak
     * gonderiyor (sabotajda yesil kaldi). Yine de tutuyoruz -- korumanin
     * varligi bir surum yukseltmesine ya da headers blogundaki yanlis bir
     * cagriya bagli kalmasin.
     *
     * DENY, "hicbir sitede, ayni site dahil, cerceve icinde gosterme"
     * demektir. Panelimizi kendi icinde cerceveleyen bir sayfamiz yok,
     * dolayisiyla en siki degeri secebiliyoruz.
     */
    @Test
    void yanit_cerceveyeGomulmeyiEngeller() throws Exception {
        MvcResult yanit = herhangiBirYanit();

        assertThat(yanit.getResponse().getHeader("X-Frame-Options"))
                .as("Cerceveye gomulme engellenmeli (tiklama hirsizligi)")
                .isEqualTo("DENY");
    }

    /**
     * ASIL TEST: CSP. Sabotajda kirmizi olan iki testten biri -- yani
     * bu baslik gercekten bizim eklememizle geliyor.
     *
     * CSP, cerceve korumasinin modern karsiligi ve daha fazlasi.
     *
     * frame-ancestors 'none' -> X-Frame-Options'in modern tarayicilardaki
     * dengi. Ikisini birden gonderiyoruz cunku eski tarayicilar CSP'yi,
     * yeni tarayicilar X-Frame-Options'i yok sayabiliyor.
     *
     * default-src 'none' -> bu basliklar API yanitlarina gidiyor; bir API
     * yanitinin hicbir kaynagi yuklemesi gerekmez. Tarayici bir sekilde bu
     * JSON'u sayfa gibi yorumlamaya kalkarsa hicbir sey calistiramaz.
     */
    @Test
    void yanit_icerikGuvenlikPolitikasiTasir() throws Exception {
        String csp = herhangiBirYanit().getResponse().getHeader("Content-Security-Policy");

        assertThat(csp).as("CSP basligi gonderilmeli").isNotNull();
        assertThat(csp)
                .as("Cerceve atalari yasaklanmali")
                .contains("frame-ancestors 'none'");
    }

    /**
     * BEKCILIK TESTI (bkz. yanit_cerceveyeGomulmeyiEngeller): bu da
     * Spring varsayilani, kaybetmemek icin tutuluyor.
     *
     * Tarayicinin icerik turunu kendi kendine tahmin etmesi kapali olmali.
     *
     * Acik olsaydi: JSON donduren bir uctan gelen icerigi tarayici "bu
     * aslinda HTML galiba" diye yorumlayabilir ve icindekini calistirabilirdi.
     * Excel yukleme gibi dosya alan uclari olan bir sistemde bu gercek bir
     * risk.
     */
    @Test
    void yanit_icerikTuruTahminiKapali() throws Exception {
        assertThat(herhangiBirYanit().getResponse().getHeader("X-Content-Type-Options"))
                .isEqualTo("nosniff");
    }

    /**
     * ASIL TEST: Referrer-Policy. Sabotajda kirmizi olan ikinci test.
     *
     * Baska bir siteye gidildiginde adresimizin tamami yollanmamali.
     *
     * Adres satirinda TC gecmiyor (bilincli bir tercihti), ama yonlendirme
     * basligi yine de hangi panelde, hangi kaydin uzerinde oldugumuzu
     * disari verir. Kisitlanmasi bedava.
     */
    @Test
    void yanit_yonlendirenBilgisiniKisitlar() throws Exception {
        assertThat(herhangiBirYanit().getResponse().getHeader("Referrer-Policy"))
                .isEqualTo("no-referrer");
    }

    /**
     * Gelistirmede HSTS GONDERILMEMELI.
     *
     * BEKCILIK TESTI ama en kritigi: Spring HSTS'i varsayilan olarak
     * ACIK getirir. Gelistirmede kapali olmasi, headers blogundaki
     * ACIKCA yazilmis hsts.disable() cagrisina bagli. Yani o cagri
     * silinirse ya da bayrak yanlis kurulursa baslik geri gelir.
     *
     * Bu testin yonu digerlerinin tersi: bir seyin VAR oldugunu degil, YOK
     * oldugunu doğruluyor. Sebep sert: tarayici localhost icin HSTS
     * gorurse o adresi kalici olarak HTTPS'e zorlar. Sonra http://localhost
     * acilmaz ve bunu temizlemek icin tarayici ayarlarina girmek gerekir.
     * Yani burada yanlislikla acilan bir baslik, herkesin yerel ortamini
     * bozar.
     */
    @Test
    void gelistirmede_hstsGonderilmez() throws Exception {
        assertThat(herhangiBirYanit().getResponse().getHeader("Strict-Transport-Security"))
                .as("HSTS yalnizca uretim profilinde acilmali")
                .isNull();
    }
}
