package com.uab.backend.security;

import com.uab.backend.exception.RateLimitExceededException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Hiz sinirinin kendi mantigi.
 *
 * Entegrasyon testi "gercek istek durduruluyor mu" diye soruyor; burada
 * sayacin KENDISI sinaniyor: dogru yerde kesiyor mu, pencere kayiyor mu,
 * anahtarlar birbirine karisiyor mu, es zamanli cagrilarda sayiyor mu.
 */
class RateLimitServiceTest {

    private static final Duration PENCERE = Duration.ofMinutes(1);
    private static final String MESAJ = "Cok fazla istek";

    private RateLimitService service;

    @BeforeEach
    void setUp() {
        service = new RateLimitService();
    }

    /** Limite kadar gecmeli; limitin kendisinde degil, ustunde kesmeli. */
    @Test
    void limiteKadar_izinVerir() {
        for (int i = 0; i < 5; i++) {
            final int sira = i;
            assertThatCode(() -> service.kontrolEt("a", 5, PENCERE, MESAJ))
                    .as("%d. cagri gecmeliydi", sira + 1)
                    .doesNotThrowAnyException();
        }
    }

    /** Limitin BIR USTUNDEKI cagri reddedilmeli. */
    @Test
    void limitUstu_reddedilir() {
        for (int i = 0; i < 5; i++) {
            service.kontrolEt("a", 5, PENCERE, MESAJ);
        }

        assertThatThrownBy(() -> service.kontrolEt("a", 5, PENCERE, MESAJ))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessage(MESAJ);
    }

    /**
     * ASIL TEST: farkli anahtarlar birbirini etkilememeli.
     *
     * Etkileseydi bir yoneticinin yogun calismasi digerlerini kilitlerdi --
     * yani koruma, korumasi gereken insanlari disarida birakirdi.
     */
    @Test
    void farkliAnahtarlar_birbiriniEtkilemez() {
        for (int i = 0; i < 5; i++) {
            service.kontrolEt("yonetici-a", 5, PENCERE, MESAJ);
        }

        // a doldu; b'nin sayaci hala sifir olmali.
        assertThatCode(() -> service.kontrolEt("yonetici-b", 5, PENCERE, MESAJ))
                .doesNotThrowAnyException();
    }

    /**
     * KAYAN PENCERE: pencere gecince yeniden izin verilmeli.
     *
     * Cok kisa bir pencereyle sinaniyor; gercek zamani beklemeden
     * "eskiyen cagrilar dusuyor mu" sorusu cevaplanabiliyor.
     */
    @Test
    void pencereGecince_yenidenIzinVerir() throws InterruptedException {
        Duration kisaPencere = Duration.ofMillis(120);

        service.kontrolEt("a", 2, kisaPencere, MESAJ);
        service.kontrolEt("a", 2, kisaPencere, MESAJ);
        assertThatThrownBy(() -> service.kontrolEt("a", 2, kisaPencere, MESAJ))
                .isInstanceOf(RateLimitExceededException.class);

        Thread.sleep(200);

        assertThatCode(() -> service.kontrolEt("a", 2, kisaPencere, MESAJ))
                .as("pencere gectikten sonra yeniden izin verilmeliydi")
                .doesNotThrowAnyException();
    }

    /**
     * KRITIK: es zamanli cagrilarda sayac kaybolmamali.
     *
     * Sayma thread-safe olmasaydi iki istek ayni anda gelip ayni sayaci
     * okur, ikisi de "yer var" der ve limit sessizce asilirdi. Bu, hiz
     * sinirini tam da saldiri aninda -- istekler en sik geldiginde --
     * ise yaramaz hale getirirdi.
     */
    @Test
    void esZamanliCagrilar_limitiASMAZ() throws InterruptedException {
        int limit = 50;
        int threadSayisi = 20;
        int threadBasinaCagri = 10;   // toplam 200 deneme, limit 50

        ExecutorService havuz = Executors.newFixedThreadPool(threadSayisi);
        CountDownLatch basla = new CountDownLatch(1);
        CountDownLatch bitti = new CountDownLatch(threadSayisi);
        AtomicInteger gecen = new AtomicInteger();

        for (int t = 0; t < threadSayisi; t++) {
            havuz.submit(() -> {
                try {
                    basla.await();
                    for (int i = 0; i < threadBasinaCagri; i++) {
                        try {
                            service.kontrolEt("ortak", limit, PENCERE, MESAJ);
                            gecen.incrementAndGet();
                        } catch (RateLimitExceededException beklenen) {
                            // Limit doldu; sayilmiyor.
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    bitti.countDown();
                }
            });
        }

        basla.countDown();
        assertThat(bitti.await(10, TimeUnit.SECONDS)).isTrue();
        havuz.shutdownNow();

        assertThat(gecen.get())
                .as("es zamanli cagrilarda limit asilmamali")
                .isEqualTo(limit);
    }

    /**
     * Anahtar null ise istek ENGELLENMEMELI.
     *
     * Hiz siniri bir yetkilendirme katmani degil; kimligi cikaramadigimiz
     * durumda istegi durdurmak, asil korumayi (Spring Security) yapan
     * katmanin isini yanlis yerde tekrarlamak olurdu.
     */
    @Test
    void anahtarYoksa_engellemez() {
        for (int i = 0; i < 100; i++) {
            assertThatCode(() -> service.kontrolEt(null, 5, PENCERE, MESAJ))
                    .doesNotThrowAnyException();
        }
    }

    /** clearAll testler arasi izolasyon icin sayaclari sifirlamali. */
    @Test
    void clearAll_sayaclariSifirlar() {
        for (int i = 0; i < 5; i++) {
            service.kontrolEt("a", 5, PENCERE, MESAJ);
        }
        service.clearAll();

        assertThatCode(() -> service.kontrolEt("a", 5, PENCERE, MESAJ))
                .doesNotThrowAnyException();
    }

    /**
     * KRITIK: temizlik, HENUZ YAZILMAMIS bir girdiyi silmemeli.
     *
     * Tehlike su: iki thread ayni anahtari kullaniyor. Birincisi
     * computeIfAbsent ile BOS bir girdi olusturdu ama daha ilk kaydini
     * yazmadi. Tam o anda temizlik calisirsa ve "bos, demek ki eskimis"
     * diye silerse, birinci thread Map'ten CIKMIS bir nesneye yazar --
     * kaydi hicbir yere gitmez. Sayac sessizce eksik sayar.
     *
     * Onemi: temizlik ancak 1000 anahtar birikince calisiyor, yani tam
     * da yogun anda. Hiz sinirinin en cok ise yaramasi gereken anda eksik
     * sayması, onu hic koymamaktan daha kotu olurdu -- calistigini
     * sanardik.
     *
     * NEDEN BOYLE TEST EDILIYOR: bu yaris penceresi birkac nanosaniye.
     * Ilk yazdigim test binlerce anahtarla tesadufen denk getirmeye
     * calisiyordu ve SABOTAJI YAKALAMADI -- yani degersizdi. Burada
     * durum dogrudan kuruluyor: bos girdi elle olusturuluyor, temizlik
     * elle calistiriliyor, sonra o girdinin hala sayilip sayilmadigina
     * bakiliyor.
     */
    @Test
    void temizlik_yaziliMAMIS_girdiyiSilmez() {
        String anahtar = "yeni-olusmus-anahtar";

        // 1) Girdiyi olustur ama HENUZ YAZMA: limit 0 verince kontrolEt
        //    girdiyi computeIfAbsent ile yaratir, sonra limite takilip
        //    istisna firlatir -- geriye BOS bir girdi kalir. Yarisin
        //    tehlikeli ani tam olarak budur.
        assertThatThrownBy(() -> service.kontrolEt(anahtar, 0, PENCERE, MESAJ))
                .isInstanceOf(RateLimitExceededException.class);

        assertThat(service.anahtarSayisi())
                .as("on kosul: bos girdi olusmus olmali")
                .isEqualTo(1);

        // 2) Temizligi calistir. Bos girdiyi silerse hata buradadir.
        service.temizle(Instant.now().minus(PENCERE));

        // 3) ASIL KONTROL: girdi HALA DURMALI.
        //    Dolayli olcum (sayac devam ediyor mu) burada ise yaramaz:
        //    girdi silinse bile sonraki cagri yeni bir girdi yaratip
        //    aynen saymaya devam ederdi, yani test sabotaji goremezdi.
        //    Dogrudan Map'e bakmak gerekiyor.
        assertThat(service.anahtarSayisi())
                .as("temizlik, henuz yazilmamis bos girdiyi SILMEMELI")
                .isEqualTo(1);
    }

    /** Temizlik, gercekten eskimis girdileri ATMALI (bellek sizintisi olmasin). */
    @Test
    void temizlik_eskimisGirdiyiAtar() throws InterruptedException {
        Duration kisaPencere = Duration.ofMillis(50);
        String anahtar = "eskiyecek";

        service.kontrolEt(anahtar, 1, kisaPencere, MESAJ);
        Thread.sleep(120);

        // Girdinin son cagrisi artik pencerenin disinda; atilmali.
        service.temizle(Instant.now().minus(kisaPencere));

        assertThat(service.anahtarSayisi())
                .as("eskimis girdi atilmaliydi, yoksa Map suresiz buyur")
                .isZero();
    }

    /** Mesaj oldugu gibi kullaniciya gitmeli; her uc kendi metnini verir. */
    @Test
    void mesaj_cagirandanGelir() {
        List<String> mesajlar = new ArrayList<>();
        try {
            service.kontrolEt("a", 0, PENCERE, "TC acma siniri");
        } catch (RateLimitExceededException e) {
            mesajlar.add(e.getMessage());
        }
        try {
            service.kontrolEt("b", 0, PENCERE, "Ice aktarma siniri");
        } catch (RateLimitExceededException e) {
            mesajlar.add(e.getMessage());
        }

        assertThat(mesajlar).containsExactly("TC acma siniri", "Ice aktarma siniri");
    }
}
