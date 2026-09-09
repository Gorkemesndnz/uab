package com.uab.backend.crypto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Kripto kodunun en tehlikeli hatasi sessizce yanlis calismasidir: test
 * gecerken veri korumasiz kalabilir. Bu yuzden testler sadece "calisiyor mu"
 * degil, "korudugunu iddia ettigi seyi gercekten koruyor mu" diye bakiyor.
 */
class TcNoProtectorTest {

    private static final String TC = "12345678901";

    // Testte sabit anahtar kullaniyoruz ki sonuclar tekrarlanabilir olsun.
    private static final String SEARCH_KEY = Base64.getEncoder()
            .encodeToString("test-arama-anahtari-32-bayt-olmali!!".getBytes());
    private static final String CIPHER_KEY = Base64.getEncoder()
            .encodeToString("test-sifreleme-anahtari-32-bayt!".getBytes());

    private TcNoProtector protector;

    @BeforeEach
    void setUp() {
        protector = new TcNoProtector(SEARCH_KEY, CIPHER_KEY);
    }

    // ---------------------------------------------------------------- arama

    /**
     * Aramanin calismasi buna bagli: ayni TC her zaman ayni parmak izini
     * vermezse giris yapan aday kendi kaydini bulamaz.
     */
    @Test
    void searchHash_ayniTcIcinHepAyniSonucuVerir() {
        assertThat(protector.searchHash(TC)).isEqualTo(protector.searchHash(TC));
    }

    @Test
    void searchHash_farkliTcIcinFarkliSonucVerir() {
        assertThat(protector.searchHash(TC)).isNotEqualTo(protector.searchHash("10987654321"));
    }

    /** Parmak izinde TC'nin kendisi gorunmemeli. */
    @Test
    void searchHash_ciktidaTcGorunmez() {
        assertThat(protector.searchHash(TC)).doesNotContain(TC);
    }

    /**
     * Anahtar farkliysa ayni TC farkli parmak izi vermeli. Aksi halde anahtarin
     * bir koruma sagladigi iddiasi bos olurdu: herkes ayni tabloyu uretebilirdi.
     */
    @Test
    void searchHash_anahtarDegisinceSonucDegisir() {
        String baskaAnahtar = Base64.getEncoder()
                .encodeToString("bambaska-bir-arama-anahtari-32b!".getBytes());
        TcNoProtector digeri = new TcNoProtector(baskaAnahtar, CIPHER_KEY);

        assertThat(protector.searchHash(TC)).isNotEqualTo(digeri.searchHash(TC));
    }

    /** Kullanicidan gelen TC'de bosluk olabilir; ayni kisi sayilmali. */
    @Test
    void searchHash_bosluklariYokSayar() {
        assertThat(protector.searchHash("  " + TC + "  ")).isEqualTo(protector.searchHash(TC));
    }

    @Test
    void searchHash_bosDegerdeNullDoner() {
        assertThat(protector.searchHash(null)).isNull();
        assertThat(protector.searchHash("   ")).isNull();
    }

    // ---------------------------------------------------------------- sifreleme

    @Test
    void encrypt_cozuldugundeAyniDegeriVerir() {
        assertThat(protector.decrypt(protector.encrypt(TC))).isEqualTo(TC);
    }

    @Test
    void encrypt_ciktidaTcGorunmez() {
        assertThat(protector.encrypt(TC)).doesNotContain(TC);
    }

    /**
     * Ayni TC her seferinde farkli sifreli metin vermeli. Tekrar etseydi
     * "bu iki kayit ayni kisiye ait" bilgisi anahtar olmadan da okunurdu.
     */
    @Test
    void encrypt_ayniTcIcinHerSeferindeFarkliCiktiVerir() {
        assertThat(protector.encrypt(TC)).isNotEqualTo(protector.encrypt(TC));
    }

    /** Farkli cikti uretse de ikisi de dogru cozulmeli. */
    @Test
    void encrypt_farkliCiktilarinHepsiAyniDegereCozulur() {
        assertThat(protector.decrypt(protector.encrypt(TC))).isEqualTo(TC);
        assertThat(protector.decrypt(protector.encrypt(TC))).isEqualTo(TC);
    }

    /**
     * GCM butunluk kontrolu: veritabanindaki sifreli metin degistirilirse
     * cozme basarisiz olmali. Sessizce yanlis TC donmesi en kotu sonuc olurdu.
     */
    @Test
    void decrypt_degistirilmisVeriyiReddeder() {
        String encrypted = protector.encrypt(TC);
        byte[] bozuk = Base64.getDecoder().decode(encrypted);
        bozuk[bozuk.length - 1] ^= 0x01; // son bayti degistir
        String bozukMetin = Base64.getEncoder().encodeToString(bozuk);

        assertThatThrownBy(() -> protector.decrypt(bozukMetin))
                .isInstanceOf(IllegalStateException.class);
    }

    /** Baska bir anahtarla sifrelenmis veri cozulememeli. */
    @Test
    void decrypt_baskaAnahtarlaSifrelenmisVeriyiCozemez() {
        String digerAnahtar = Base64.getEncoder()
                .encodeToString("bambaska-bir-sifreleme-anahtari!".getBytes());
        TcNoProtector digeri = new TcNoProtector(SEARCH_KEY, digerAnahtar);
        String digeriyleSifreli = digeri.encrypt(TC);

        assertThatThrownBy(() -> protector.decrypt(digeriyleSifreli))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void decrypt_bosDegerdeNullDoner() {
        assertThat(protector.decrypt(null)).isNull();
        assertThat(protector.decrypt("")).isNull();
    }

    // ---------------------------------------------------------------- maskeleme

    @Test
    void mask_sonIkiHaneDisindakileriGizler() {
        assertThat(TcNoProtector.mask(TC)).isEqualTo("*********01");
    }

    @Test
    void mask_cokKisaDegerdeHicHaneAcikBirakmaz() {
        assertThat(TcNoProtector.mask("12")).isEqualTo("**");
        assertThat(TcNoProtector.mask("5")).isEqualTo("*");
    }

    @Test
    void mask_bosDegerdeNullDoner() {
        assertThat(TcNoProtector.mask(null)).isNull();
        assertThat(TcNoProtector.mask("  ")).isNull();
    }

    // ---------------------------------------------------------------- yapilandirma

    /**
     * Anahtar eksikse uygulama acilista patlamali. Sessizce zayif bir
     * varsayilana dusmek, korumanin hic olmamasindan daha kotu olurdu:
     * korundugunu sanirsin.
     */
    @Test
    void anahtarYoksaAcilistaHataVerir() {
        assertThatThrownBy(() -> new TcNoProtector(null, CIPHER_KEY))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("tc-search-key");

        assertThatThrownBy(() -> new TcNoProtector("", CIPHER_KEY))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void sifrelemeAnahtariYanlisUzunluktaysaHataVerir() {
        String kisaAnahtar = Base64.getEncoder().encodeToString("kisa".getBytes());

        assertThatThrownBy(() -> new TcNoProtector(SEARCH_KEY, kisaAnahtar))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bayt");
    }

    @Test
    void anahtarGecerliBase64DegilseHataVerir() {
        assertThatThrownBy(() -> new TcNoProtector("bu-base64-degil!!!", CIPHER_KEY))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Base64");
    }
}
