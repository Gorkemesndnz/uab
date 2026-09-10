package com.uab.backend.edevlet;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Sahte e-devlet saglayicisinin davranisi.
 *
 * BURADAKI EN ONEMLI TEST uretim korumasi. Sahte dogrulayicinin uretimde
 * calismasi, kimlik dogrulamanin tamamen ortadan kalkmasi demek olurdu:
 * herkes istedigi TC ile girer, sistem de bunu dogrulanmis kabul ederdi.
 * Sessizce calisan bir felaket olurdu -- bu yuzden uygulama hic acilmamali.
 */
class StubEDevletAuthProviderTest {

    private static StubEDevletAuthProvider saglayici(String... aktifProfiller) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(aktifProfiller);
        return new StubEDevletAuthProvider(env);
    }

    /**
     * ASIL KORUMA: prod profilinde uygulama acilmamali.
     *
     * @Profile("!prod") zaten bu bean'in olusmasini engellemeli; bu kontrol
     * o kalkanin delinmesi ihtimaline karsi ikinci katman. Iki katman da
     * ayni anda unutulmadikca sahte saglayici uretime cikamaz.
     */
    @Test
    void prodProfilinde_uygulamaAcilmaz() {
        StubEDevletAuthProvider saglayici = saglayici("prod");

        assertThatThrownBy(saglayici::uretimdeCalismayiEngelle)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("uretim profilinde yuklenemez");
    }

    /** Profil adinin buyuk/kucuk harfi korumayi atlatmamali. */
    @Test
    void prodProfiliBuyukHarfliOlsaDa_uygulamaAcilmaz() {
        StubEDevletAuthProvider saglayici = saglayici("PROD");

        assertThatThrownBy(saglayici::uretimdeCalismayiEngelle)
                .isInstanceOf(IllegalStateException.class);
    }

    /**
     * Prod baska profillerle birlikte verilse de yakalanmali.
     * Gercek kurulumlarda "prod,metrics" gibi listeler olagan.
     */
    @Test
    void prodBaskaProfillerleBirlikteOlsaDa_uygulamaAcilmaz() {
        StubEDevletAuthProvider saglayici = saglayici("metrics", "prod");

        assertThatThrownBy(saglayici::uretimdeCalismayiEngelle)
                .isInstanceOf(IllegalStateException.class);
    }

    /** Gelistirme ortaminda calismali; aksi halde yerelde giris denenemezdi. */
    @Test
    void gelistirmeProfilinde_calisir() {
        StubEDevletAuthProvider saglayici = saglayici("dev");

        assertThatCode(saglayici::uretimdeCalismayiEngelle).doesNotThrowAnyException();
    }

    // --- Kod cozumleme ---------------------------------------------------

    @Test
    void tcAdSoyad_ayristirilir() {
        EDevletIdentity kimlik = saglayici().verify("12345678901:Ahmet:Yilmaz");

        assertThat(kimlik.tcNo()).isEqualTo("12345678901");
        assertThat(kimlik.firstName()).isEqualTo("Ahmet");
        assertThat(kimlik.lastName()).isEqualTo("Yilmaz");
    }

    @Test
    void yalnizcaTc_verilebilir() {
        EDevletIdentity kimlik = saglayici().verify("12345678901");

        assertThat(kimlik.tcNo()).isEqualTo("12345678901");
        assertThat(kimlik.firstName()).isNull();
    }

    @Test
    void bosKod_reddedilir() {
        assertThatThrownBy(() -> saglayici().verify(""))
                .isInstanceOf(EDevletAuthenticationException.class);

        assertThatThrownBy(() -> saglayici().verify(null))
                .isInstanceOf(EDevletAuthenticationException.class);
    }

    /**
     * Hata mesajinda dogrulama kodunun kendisi GECMEMELI.
     *
     * Gercek hayatta bu deger bir kimlik bilgisi olacak ve mesaj hem log'a
     * hem istemciye gidiyor. Aliskanligi simdiden dogru kurmak, dokuman
     * geldiginde bu kurali yeniden hatirlamak zorunda kalmamak demek.
     */
    @Test
    void hataMesajinda_dogrulamaKoduGecmez() {
        String kod = ":gizli-kod-degeri";

        assertThatThrownBy(() -> saglayici().verify(kod))
                .isInstanceOf(EDevletAuthenticationException.class)
                .hasMessageNotContaining("gizli-kod-degeri");
    }

    // --- TC sizintisi ----------------------------------------------------

    /**
     * KRITIK: EDevletIdentity.toString() acik TC birakmamali.
     *
     * Bu nesne sistemde acik TC tasiyan sayili yerlerden biri. Varsayilan
     * record toString'i butun alanlari yazardi; bir log satiri, bir hata
     * mesaji ya da bir debug ciktisi TC'yi duz metin olarak birakirdi --
     * denetim kaydinda tam olarak boyle bir sizinti bulmustuk.
     */
    @Test
    void kimlikNesnesi_toStringAcikTcBirakmaz() {
        EDevletIdentity kimlik = new EDevletIdentity("12345678901", "Ahmet", "Yilmaz");

        assertThat(kimlik.toString()).doesNotContain("12345678901");
        assertThat(kimlik.toString()).contains("*********01");
    }
}
