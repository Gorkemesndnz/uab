package com.uab.backend.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Ard arda basarisiz giris denemelerini sayar ve esigi asani gecici olarak
 * kilitler.
 *
 * NEDEN GEREKLI: denetim kaydi basarisiz denemeleri goruyor ama durdurmuyor.
 * Bu olmadan biri bir yoneticinin TC'sini bilip saatlerce sifre deneyebilir;
 * sistem her denemeyi kaydeder, hicbirini engellemez. E-devlet gelince
 * adaylar bu yoldan girmeyecek ama YONETICILER girmeye devam edecek --
 * yani acik, sistemin en yetkili hesabinda durmaya devam ederdi.
 *
 * IKI AYRI SAYAC:
 *   1) Hesap bazinda -- "bu TC'ye kac kez yanlis sifre girildi".
 *      Tek bir hesabi hedef alan denemeleri durdurur.
 *   2) IP bazinda -- "bu adresten kac hatali deneme geldi".
 *      Tek kaynaktan yuzlerce FARKLI TC denenmesini durdurur; hesap
 *      sayaci bunu goremez, cunku her TC'nin sayaci ayri ayri dusuk kalir.
 *
 * KILIT GECICI: sure dolunca kendiliginden acilir. Kalici kilit daha sert
 * olurdu ama TC'ler tahmin edilebilir oldugu icin birinin baskasinin
 * hesabini kasten kilitlemesine izin verirdi. Gecici kilit saldirganin
 * denemesini pratikte imkansiz kilacak kadar yavaslatir, gercek kullaniciyi
 * ise en fazla birkac dakika bekletir.
 *
 * DURUM NEDEN BELLEKTE: kilit bilgisi kisa omurlu (dakikalar) ve kaybolmasi
 * felaket degil -- uygulama yeniden baslarsa sayaclar sifirlanir, en kotu
 * ihtimalle saldirganin birkac deneme hakki daha olur. Veritabanina yazmak
 * her giris denemesinde ek yazma islemi demekti; ustelik basarisiz denemeler
 * saldiri aninda cok sik gelir, yani en yuklu anda veritabanina en cok yuku
 * bindiren tasarim olurdu.
 *
 * SINIRI: uygulama birden fazla sunucuda calisirsa her sunucunun kendi
 * sayaci olur, yani esik pratikte sunucu sayisiyla carpilir. Tek sunucu
 * icin dogru; olceklenirse bu sinifin arkasina paylasilan bir depo
 * (Redis vb.) konmali. Bunu simdi eklemiyoruz cunku proje tek sunucuda
 * calisiyor ve gereksiz altyapi tasimanin bedeli var.
 */
@Service
public class LoginAttemptService {

    /**
     * Bir anahtarin (hesap ya da IP) deneme durumu.
     *
     * Neden ayri bir sinif: sayac ve kilit zamani birlikte degismeli.
     * Iki ayri Map'te tutulsaydi biri guncellenip digeri guncellenmeden
     * araya baska bir istek girebilirdi.
     */
    private static final class Attempt {
        private final AtomicInteger failures = new AtomicInteger();
        private volatile Instant lockedUntil;
        private volatile Instant lastFailure = Instant.now();
    }

    /** Bu kadar kayit birikince eskiler temizlenir (bkz. maybeEvict). */
    private static final int EVICTION_THRESHOLD = 1_000;

    private final Map<String, Attempt> accountAttempts = new ConcurrentHashMap<>();
    private final Map<String, Attempt> ipAttempts = new ConcurrentHashMap<>();

    private final int maxAccountFailures;
    private final int maxIpFailures;
    private final Duration lockDuration;

    /**
     * Esikler ayarlanabilir birakildi: uretimde daha sik saldiri alan bir
     * kurulum siniri daraltmak isteyebilir. Varsayilanlar gunluk kullanimi
     * engellemeyecek kadar genis, otomatik denemeyi durduracak kadar dar.
     *
     * IP esigi hesap esiginden yuksek: ayni ofisten birden fazla kisi
     * girebilir ve hepsi ayni adresten gorunur. Dar tutulsaydi bir kisinin
     * sifre unutmasi butun ofisi disarida birakabilirdi.
     */
    public LoginAttemptService(
            @Value("${app.security.login.max-account-failures:5}") int maxAccountFailures,
            @Value("${app.security.login.max-ip-failures:20}") int maxIpFailures,
            @Value("${app.security.login.lock-minutes:15}") long lockMinutes) {

        this.maxAccountFailures = maxAccountFailures;
        this.maxIpFailures = maxIpFailures;
        this.lockDuration = Duration.ofMinutes(lockMinutes);
    }

    /** Hesap ya da IP kilitliyse true. Giris denenmeden ONCE sorulur. */
    public boolean isBlocked(String accountKey, String ipAddress) {
        return isLocked(lookup(accountAttempts, accountKey))
                || isLocked(lookup(ipAttempts, ipAddress));
    }

    /** Kilidin acilmasina kalan sure; kilitli degilse Duration.ZERO. */
    public Duration remainingLock(String accountKey, String ipAddress) {
        Duration hesap = remaining(lookup(accountAttempts, accountKey));
        Duration ip = remaining(lookup(ipAttempts, ipAddress));
        return hesap.compareTo(ip) >= 0 ? hesap : ip;
    }

    /**
     * Anahtar null olabilir: giris ekranina bos TC gonderilmis ya da HTTP
     * baglami olmadigi icin IP cikarilamamis olabilir. ConcurrentHashMap
     * null anahtarla NullPointer firlattigi icin burada eleniyor.
     */
    private static Attempt lookup(Map<String, Attempt> attempts, String key) {
        return key == null ? null : attempts.get(key);
    }

    /**
     * Basarisiz deneme kaydeder. Esik asilirsa ilgili anahtar kilitlenir.
     */
    public void recordFailure(String accountKey, String ipAddress) {
        registerFailure(accountAttempts, accountKey, maxAccountFailures);
        registerFailure(ipAttempts, ipAddress, maxIpFailures);

        // Temizligi burada tetikliyoruz: basarisiz deneme, kayitlarin
        // birikmesine yol acan tek olay. Ayri bir zamanlayici kurmaya
        // deger bir is degil.
        maybeEvict();
    }

    /**
     * Basarili giriste sayaclar sifirlanir.
     *
     * Neden sifirliyoruz: sayac sifirlanmasaydi, gun icinde birkac kez
     * sifresini yanlis yazip sonra dogru giren bir kullanici, gunun ilerleyen
     * saatinde tek bir hatayla kilitlenirdi. Esik "ard arda basarisiz
     * deneme" demek; araya basarili bir giris girdiyse zincir kopmustur.
     */
    public void recordSuccess(String accountKey, String ipAddress) {
        if (accountKey != null) {
            accountAttempts.remove(accountKey);
        }
        if (ipAddress != null) {
            ipAttempts.remove(ipAddress);
        }
    }

    private void registerFailure(Map<String, Attempt> attempts, String key, int threshold) {
        if (key == null) {
            return;
        }

        Attempt attempt = attempts.computeIfAbsent(key, k -> new Attempt());

        // Kilit suresi dolmus bir kayit uzerine yeni deneme geliyorsa
        // sayac sifirdan baslar: eski kilit yeni denemeleri etkilemesin.
        if (attempt.lockedUntil != null && Instant.now().isAfter(attempt.lockedUntil)) {
            attempt.failures.set(0);
            attempt.lockedUntil = null;
        }

        attempt.lastFailure = Instant.now();

        if (attempt.failures.incrementAndGet() >= threshold) {
            attempt.lockedUntil = Instant.now().plus(lockDuration);
        }
    }

    private boolean isLocked(Attempt attempt) {
        return !remaining(attempt).isZero();
    }

    private Duration remaining(Attempt attempt) {
        if (attempt == null || attempt.lockedUntil == null) {
            return Duration.ZERO;
        }
        Duration kalan = Duration.between(Instant.now(), attempt.lockedUntil);
        return kalan.isNegative() ? Duration.ZERO : kalan;
    }

    /**
     * Uzun suredir dokunulmamis kayitlari atar.
     *
     * Olmasaydi Map suresiz buyurdu: her yeni IP ve her denenen TC bir
     * girdi birakirdi ve rastgele TC deneyen bir saldirgan bunu bellek
     * tuketen bir aca cevirebilirdi. Zamanlanmis gorev yerine her temizlik
     * cagrisinda yapiyoruz -- ayri bir zamanlayici kurmaya deger bir is degil.
     */
    /**
     * Butun sayaclari sifirlar.
     *
     * Testlerin birbirini etkilememesi icin var: sayac bellekte duruyor ve
     * testler ayni Spring baglamini paylasiyor. Uretim akisinda cagrilmaz --
     * bir yoneticinin kilitleri elle acmasi gerekirse bunun ayri ve denetime
     * dusen bir uc olmasi gerekir, sessiz bir metot degil.
     */
    public void clearAll() {
        accountAttempts.clear();
        ipAttempts.clear();
    }

    void evictExpired() {
        Instant esik = Instant.now().minus(lockDuration).minus(lockDuration);
        accountAttempts.entrySet().removeIf(e -> e.getValue().lastFailure.isBefore(esik));
        ipAttempts.entrySet().removeIf(e -> e.getValue().lastFailure.isBefore(esik));
    }

    /**
     * Temizligi her basarisiz denemede degil, kayit sayisi bir esigi
     * gectiginde yapar. Saldiri aninda deneme cok sik gelir; her seferinde
     * iki Map'i bastan taramak saldirganin isine yarardi.
     */
    private void maybeEvict() {
        if (accountAttempts.size() + ipAttempts.size() > EVICTION_THRESHOLD) {
            evictExpired();
        }
    }
}
