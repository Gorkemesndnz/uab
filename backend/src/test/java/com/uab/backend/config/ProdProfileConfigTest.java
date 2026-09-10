package com.uab.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Uretim profilinin (application-prod.yaml) gercekten dogru degerleri
 * tasidigini dogrular.
 *
 * Neden ayri bir test: bu ayarlarin yanlis olmasi calisma aninda HATA
 * VERMEZ -- uygulama sorunsuz acilir, sadece SQL log'a dusmeye ve Swagger
 * disariya acik kalmaya devam eder. Yani gozden kacmasi kolay, fark
 * edilmesi zor bir hata sinifi. Bu yuzden dosyayi okuyup tek tek kontrol
 * ediyoruz.
 *
 * Uygulamayi prod profiliyle AYAGA KALDIRMIYORUZ: o profil DB_URL gibi
 * uretim ortam degiskenlerini zorunlu kiliyor ve testte bunlar yok.
 * Burada sorulan soru zaten "dosyada ne yaziyor", "uygulama aciliyor mu"
 * degil.
 */
class ProdProfileConfigTest {

    /** application-prod.yaml icindeki tum ayarlar, dosyadan okundugu haliyle. */
    private static PropertySource<?> prodAyarlari() throws Exception {
        List<PropertySource<?>> kaynaklar = new YamlPropertySourceLoader()
                .load("prod", new ClassPathResource("application-prod.yaml"));

        assertThat(kaynaklar)
                .as("application-prod.yaml bulunamadi veya bos")
                .isNotEmpty();

        return kaynaklar.get(0);
    }

    private static Object deger(String anahtar) throws Exception {
        return prodAyarlari().getProperty(anahtar);
    }

    /**
     * SQL ciktisi hem log'u sisirir hem de tablo/sutun yapisini disari verir.
     */
    @Test
    void uretimde_sqlCiktisiKapali() throws Exception {
        assertThat(deger("spring.jpa.show-sql"))
                .as("Uretimde show-sql kapali olmali")
                .isEqualTo(false);
    }

    /**
     * Swagger API'nin tamamini tek sayfada listeler; uretimde saldirgana
     * hazir yol haritasi olur.
     */
    @Test
    void uretimde_swaggerKapali() throws Exception {
        assertThat(deger("springdoc.api-docs.enabled"))
                .as("Uretimde OpenAPI tanimi kapali olmali")
                .isEqualTo(false);

        assertThat(deger("springdoc.swagger-ui.enabled"))
                .as("Uretimde Swagger arayuzu kapali olmali")
                .isEqualTo(false);
    }

    /**
     * Veritabani parolasi dosyada sabit yazmamali; ortam degiskeninden
     * gelmeli. Varsayilan deger de VERMIYORUZ (${DB_PASSWORD:...} degil):
     * tanimsizsa uygulama acilmasin, sessizce yerel veritabanina baglanmasin.
     */
    @Test
    void uretimde_veritabaniBilgileriOrtamDegiskeninden() throws Exception {
        assertThat(String.valueOf(deger("spring.datasource.password")))
                .as("Parola dosyada sabit yazmamali")
                .isEqualTo("${DB_PASSWORD}");

        assertThat(String.valueOf(deger("spring.datasource.url")))
                .isEqualTo("${DB_URL}");
        assertThat(String.valueOf(deger("spring.datasource.username")))
                .isEqualTo("${DB_USERNAME}");
    }

    /**
     * Hibernate'in SQL ve parametre log'lari uretimde acik kalmamali:
     * parametreler arasinda TC arama parmak izi gecebiliyor.
     */
    @Test
    void uretimde_hibernateSqlLoglariKapali() throws Exception {
        assertThat(String.valueOf(deger("logging.level.org.hibernate.SQL")))
                .isEqualTo("info");
        assertThat(String.valueOf(deger("logging.level.org.hibernate.orm.jdbc.bind")))
                .isEqualTo("info");
    }

    /**
     * Profil dosyasi var olsa bile Spring onu kendiliginden okumaz; ancak
     * "prod" profili acikken devreye girer. Bu testin kendisi bir hatirlatma:
     * uretimde SPRING_PROFILES_ACTIVE=prod verilmezse yukaridaki ayarlarin
     * HICBIRI uygulanmaz.
     */
    @Test
    void prodProfiliDosyasi_dogruAdlandirilmis() {
        assertThat(new ClassPathResource("application-prod.yaml").exists())
                .as("Dosya adi tam olarak 'application-prod.yaml' olmali; "
                        + "aksi halde --spring.profiles.active=prod bu dosyayi bulamaz")
                .isTrue();
    }
}
