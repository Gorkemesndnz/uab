package com.uab.backend.security;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Yetkili cagrilarin HIZINI sinirlar.
 *
 * NEDEN GEREKLI: hassas uclar zaten ROLE_ADMIN istiyor, yani disaridan
 * gelen biri giremiyor. Kapatilan acik bu degil. Asil senaryo su: bir
 * yonetici oturumu ELE GECERSE (acik birakilmis bilgisayar, oltalama,
 * calinmis token) saldirgan TC acma ucunu donguye sokup butun kimlik
 * numaralarini tek tek disari cikarabilir. Yetkisi "gecerli" oldugu icin
 * ne kimlik dogrulama ne de yetkilendirme onu durdurur.
 *
 * Denetim kaydi bu cagrilarin hepsini goruyor ama DURDURMUYOR -- olay
 * bittikten sonra okunacak bir kayit birakiyor. Hiz siniri, kaydin
 * gormekle yetindigi seyi kesen katman.
 *
 * IKINCI FAYDA -- ICERIDEN SIZINTI: yetkisi gercekten olan bir yonetici
 * de veriyi toplu cekmeye kalkabilir. "On dakikada dort bin TC acmak"
 * isin normal akisi degil; sinir bu durumda da devreye girer.
 *
 * NEDEN KAYAN PENCERE (sabit pencere degil): sabit pencerede sayac her
 * dakikanin basinda sifirlanir. Saldirgan dakikanin son saniyesinde
 * siniri doldurup, bir saniye sonra yeni pencerede tekrar doldurabilirdi
 * -- pratikte esigin IKI KATI. Burada her cagrinin zamani tutuluyor ve
 * "son N saniyede kac cagri" diye bakiliyor, o yuzden boyle bir bosluk yok.
 *
 * DURUM NEDEN BELLEKTE: ayni gerekce LoginAttemptService'teki gibi --
 * bilgi kisa omurlu, kaybolmasi felaket degil, ve veritabanina yazmak
 * en yuklu anda en cok yuku bindiren tasarim olurdu.
 *
 * SINIRI: uygulama birden fazla sunucuda calisirsa her sunucunun kendi
 * sayaci olur, yani esik pratikte sunucu sayisiyla carpilir. Tek sunucu
 * icin dogru; olceklenirse bu sinifin arkasina paylasilan bir depo
 * (Redis vb.) konmali.
 */
@Service
public class RateLimitService {

    /** Bu kadar anahtar birikince eskiler temizlenir (bkz. maybeEvict). */
    private static final int EVICTION_THRESHOLD = 1_000;

    /**
     * Anahtar -> o anahtarin cagri zamanlari.
     *
     * Deque kullanmamizin sebebi pencerenin iki ucundan da islem yapmamiz:
     * yeni cagri sona eklenir, suresi gecmis olanlar bastan atilir.
     */
    private final Map<String, Deque<Instant>> cagrilar = new ConcurrentHashMap<>();

    /**
     * Bir cagriyi kaydeder; sinir asildiysa istisna firlatir.
     *
     * @param anahtar  kimi sinirliyoruz (kullanici + uc birlesimi)
     * @param limit    pencere icinde izin verilen cagri sayisi
     * @param pencere  ne kadarlik gecmise bakiliyor
     * @param mesaj    sinir asilirsa kullaniciya gidecek aciklama
     */
    public void kontrolEt(String anahtar, int limit, Duration pencere, String mesaj) {
        if (anahtar == null) {
            // Kimligi cikaramadiysak sinirlayacak bir sey de yok. Bu durum
            // normalde olusmaz (uclar kimlik dogrulamali), ama olusursa
            // istegi ENGELLEMIYORUZ: hiz siniri bir yetkilendirme katmani
            // degil, onu yukaridaki Spring Security zaten yapiyor.
            return;
        }

        Instant simdi = Instant.now();
        Instant sinir = simdi.minus(pencere);

        // Ayni anahtar uzerinde es zamanli istekler olabilir; Deque'in
        // kendisi thread-safe degil, o yuzden anahtar bazinda kilitliyoruz.
        // Anahtar bazinda olmasi onemli: tek bir global kilit butun
        // yoneticileri birbirini beklettirirdi.
        Deque<Instant> zamanlar = cagrilar.computeIfAbsent(anahtar, k -> new ArrayDeque<>());

        synchronized (zamanlar) {
            // Pencerenin disinda kalanlari at.
            while (!zamanlar.isEmpty() && zamanlar.peekFirst().isBefore(sinir)) {
                zamanlar.pollFirst();
            }

            if (zamanlar.size() >= limit) {
                throw new com.uab.backend.exception.RateLimitExceededException(mesaj);
            }

            zamanlar.addLast(simdi);
        }

        maybeEvict(sinir);
    }

    /**
     * Butun sayaclari sifirlar.
     *
     * Testlerin birbirini etkilememesi icin var: sayac bellekte duruyor ve
     * testler ayni Spring baglamini paylasiyor. Uretim akisinda cagrilmaz.
     */
    public void clearAll() {
        cagrilar.clear();
    }

    /**
     * Uzun suredir dokunulmamis anahtarlari atar.
     *
     * Olmasaydi Map suresiz buyurdu. Temizligi her cagrida degil, anahtar
     * sayisi bir esigi gectiginde yapiyoruz: yogun anda her istekte butun
     * Map'i taramak saldirganin isine yarardi.
     */
    private void maybeEvict(Instant sinir) {
        if (cagrilar.size() <= EVICTION_THRESHOLD) {
            return;
        }
        temizle(sinir);
    }

    /** Su an tutulan anahtar sayisi. Temizligin ise yaradigini sinamak icin. */
    int anahtarSayisi() {
        return cagrilar.size();
    }

    /**
     * Temizligin kendisi. Esik kontrolunden ayri durmasinin sebebi test:
     * bos bir girdinin silinip silinmedigini gormek icin 1000 anahtar
     * uretmek zorunda kalmamak gerekiyor. (LoginAttemptService'teki
     * evictExpired ile ayni desen.)
     */
    void temizle(Instant sinir) {
        cagrilar.entrySet().removeIf(girdi -> {
            Deque<Instant> zamanlar = girdi.getValue();
            synchronized (zamanlar) {
                /*
                 * BOS OLANI SILMIYORUZ -- bilincli.
                 *
                 * Bos bir Deque iki sey olabilir: (a) icindekiler eskidigi
                 * icin bosalmis, (b) BASKA BIR THREAD az once
                 * computeIfAbsent ile olusturdu ama daha ilk kaydi yazmadi.
                 * Ikisini buradan ayirt etmek mumkun degil. (b)'yi silersek
                 * o thread Map'ten cikmis bir nesneye yazar ve kaydi
                 * kaybolur -- yani sayac sessizce eksik sayar.
                 *
                 * Bunun onemi: temizlik ancak 1000 anahtar birikince
                 * calisiyor, yani tam da yogun anda. Hiz sinirinin en cok
                 * ise yaramasi gereken anda sessizce eksik saymasi, onu
                 * hic koymamaktan daha kotu olurdu -- calistigini sanardik.
                 *
                 * Bos girdiler zararsiz: bir sonraki kullanimda dolar,
                 * dolmazsa da son kaydi eskiyince (asagidaki kosul) atilir.
                 */
                Instant sonCagri = zamanlar.peekLast();
                return sonCagri != null && sonCagri.isBefore(sinir);
            }
        });
    }
}
