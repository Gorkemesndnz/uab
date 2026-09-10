package com.uab.backend.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Deneme sayacinin birim testleri.
 *
 * Uctan uca davranis (gercek giris istegi 429 doner mi) ayrica
 * LoginThrottlingIntegrationTest'te sinaniyor. Burada sayacin kendi
 * mantigina bakiyoruz: esikler, iki ayri sayacin birbirinden bagimsizligi,
 * kilidin suresi dolunca acilmasi.
 */
class LoginAttemptServiceTest {

    private static final String HESAP = "hesap-parmak-izi";
    private static final String IP = "203.0.113.10";

    /** Esikleri testte kisa tutuyoruz ki dakikalarca beklemek gerekmesin. */
    private LoginAttemptService servis(int hesapEsigi, int ipEsigi, long kilitDakika) {
        return new LoginAttemptService(hesapEsigi, ipEsigi, kilitDakika);
    }

    @Test
    void esikAltinda_kilitlenmez() {
        LoginAttemptService servis = servis(5, 20, 15);

        for (int i = 0; i < 4; i++) {
            servis.recordFailure(HESAP, IP);
        }

        assertThat(servis.isBlocked(HESAP, IP)).isFalse();
    }

    /**
     * Asil koruma: esige ulasinca kilit devreye girmeli. Bu olmadan
     * sinirsiz sifre denenebilirdi.
     */
    @Test
    void esigeUlasinca_hesapKilitlenir() {
        LoginAttemptService servis = servis(5, 20, 15);

        for (int i = 0; i < 5; i++) {
            servis.recordFailure(HESAP, IP);
        }

        assertThat(servis.isBlocked(HESAP, IP)).isTrue();
        assertThat(servis.remainingLock(HESAP, IP).toMinutes()).isBetween(13L, 15L);
    }

    /**
     * IP sayaci hesap sayacindan bagimsiz calismali: tek kaynaktan cok
     * sayida FARKLI hesap denenmesi, hesap sayaclarinin hepsi dusuk kalsa
     * bile durdurulmali.
     */
    @Test
    void farkliHesaplarAyniIp_ipSayaciDevreyeGirer() {
        LoginAttemptService servis = servis(5, 8, 15);

        // Her hesap icin yalnizca 2 deneme -- hicbir hesap kendi esigine ulasmiyor.
        for (int hesapNo = 0; hesapNo < 4; hesapNo++) {
            servis.recordFailure("hesap-" + hesapNo, IP);
            servis.recordFailure("hesap-" + hesapNo, IP);
        }

        // Toplam 8 deneme ayni IP'den geldi: IP esigi asildi.
        assertThat(servis.isBlocked("bambaska-hesap", IP))
                .as("IP kilitliyken o adresten gelen her deneme durdurulmali")
                .isTrue();
    }

    /**
     * Bir hesabin kilitlenmesi baska hesaplari etkilememeli; aksi halde
     * biri kasten baskalarini disarida birakabilirdi.
     */
    @Test
    void birHesabinKilidi_digerHesabiEtkilemez() {
        LoginAttemptService servis = servis(3, 100, 15);

        for (int i = 0; i < 3; i++) {
            servis.recordFailure("kurban-hesap", "198.51.100.1");
        }

        assertThat(servis.isBlocked("kurban-hesap", "198.51.100.1")).isTrue();
        assertThat(servis.isBlocked("baska-hesap", "198.51.100.2")).isFalse();
    }

    /**
     * Kilit gecici: sure dolunca kendiliginden acilmali. Kalici kilit
     * secilseydi, TC'ler tahmin edilebilir oldugu icin birinin baskasinin
     * hesabini suresiz kilitlemesine izin verirdi.
     */
    @Test
    void kilitSuresiDolunca_kendiliginenAcilir() throws Exception {
        // Kilit suresi sifir dakika: "sure doldu" durumunu beklemeden kurar.
        LoginAttemptService servis = servis(2, 100, 0);

        servis.recordFailure(HESAP, IP);
        servis.recordFailure(HESAP, IP);

        Thread.sleep(5);

        assertThat(servis.isBlocked(HESAP, IP))
                .as("Suresi dolan kilit acilmali")
                .isFalse();
    }

    /**
     * Basarili giris sayaci sifirlamali.
     *
     * Olmasaydi: gun icinde birkac kez sifresini yanlis yazip sonra dogru
     * giren bir kullanici, saatler sonra tek bir hatayla kilitlenirdi.
     * Esik "ard arda basarisiz deneme" demek.
     */
    @Test
    void basariliGiris_sayaciSifirlar() {
        LoginAttemptService servis = servis(3, 100, 15);

        servis.recordFailure(HESAP, IP);
        servis.recordFailure(HESAP, IP);
        servis.recordSuccess(HESAP, IP);

        // Sayac sifirlandi: iki hata daha kilit getirmemeli.
        servis.recordFailure(HESAP, IP);
        servis.recordFailure(HESAP, IP);

        assertThat(servis.isBlocked(HESAP, IP)).isFalse();
    }

    /**
     * Kilit suresi dolduktan SONRA gelen yeni deneme sayaci sifirdan
     * baslatmali; eski kilit yeni denemeleri hemen kilitlememeli.
     */
    @Test
    void kilitAcildiktanSonra_sayacSifirdanBaslar() throws Exception {
        LoginAttemptService servis = servis(2, 100, 0);

        servis.recordFailure(HESAP, IP);
        servis.recordFailure(HESAP, IP);
        Thread.sleep(5);

        // Kilit acildi; tek bir yeni hata tekrar kilitlememeli.
        servis.recordFailure(HESAP, IP);

        assertThat(servis.isBlocked(HESAP, IP)).isFalse();
    }

    /** Anahtar null olabilir (bos TC gonderilmesi); patlamamali. */
    @Test
    void nullAnahtar_hataVermez() {
        LoginAttemptService servis = servis(2, 5, 15);

        servis.recordFailure(null, null);
        servis.recordSuccess(null, null);

        assertThat(servis.isBlocked(null, null)).isFalse();
    }
}
