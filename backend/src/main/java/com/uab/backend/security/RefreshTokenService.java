package com.uab.backend.security;

import com.uab.backend.entity.RefreshToken;
import com.uab.backend.repository.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * Yenileme token'larinin uretimi, dogrulanmasi ve rotasyonu.
 *
 * NEDEN VAR: erisim token'i 15 dakika yasiyor ve yalnizca tarayicinin
 * belleginde duruyor. Tek basina bu, kullanicinin 15 dakikada bir giris
 * ekranina atilmasi demek olurdu. Yenileme token'i bosluğu dolduruyor:
 * uzun omurlu ama TEK ISE yariyor -- yeni bir erisim token'i almak.
 *
 * IKI ANAHTARLI OTEL MANTIGI: oda karti (erisim token'i) her kapiyi acar
 * ama kisa surede oluru; resepsiyon karti (yenileme token'i) hicbir kapiyi
 * acmaz, sadece yeni oda karti almaya yarar. Oda kartini dusurmeniz 15
 * dakikalik bir sorun.
 *
 * ROTASYON: her yenilemede yeni token uretilir, eskisi kullanilmis
 * isaretlenir. Bu sadece hijyen degil, HIRSIZLIK TESPITININ temeli --
 * bkz. {@link #yenile(String)}.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    /**
     * Token'in ham uzunlugu (bayt).
     *
     * 32 bayt = 256 bit. Tahmin edilmesi pratikte imkansiz; bu deger
     * dusurulurse token uretmek denenebilir hale gelir.
     */
    private static final int TOKEN_BAYT = 32;

    private final RefreshTokenRepository repository;
    private final SecureRandom rastgele = new SecureRandom();

    @Value("${app.jwt.refresh-expiration-ms:604800000}")
    private long refreshExpirationMs;

    public RefreshTokenService(RefreshTokenRepository repository) {
        this.repository = repository;
    }

    /**
     * Yeni bir oturum zinciri baslatir (giris aninda cagrilir).
     *
     * @return istemciye verilecek HAM token -- veritabaninda yalnizca
     *         ozeti durur, bu deger bir daha uretilemez.
     */
    @Transactional
    public String yeniOturum(UUID userId) {
        return uret(userId, UUID.randomUUID().toString());
    }

    /**
     * Token'i dogrular, tuketir ve yerine yenisini uretir.
     *
     * HIRSIZLIK TESPITI: kullanilmis bir token'in tekrar gelmesi normal
     * bir istemcide olmaz -- her token bir kez kullanilir. Ayni token
     * ikinci kez geliyorsa iki ihtimal var:
     *   1) saldirgan calinti kopyayi kullaniyor,
     *   2) mesru kullanici, saldirganin zaten kullandigi token'la geliyor.
     * Hangisi oldugunu AYIRT EDEMEYIZ. Bu yuzden zincirin tamamini
     * kapatiyoruz: ikisi de disari cikar, mesru kullanici yeniden giris
     * yapar. Saldirgana oturum birakmaktansa kullaniciya bir giris
     * zahmeti vermek tercih edilir.
     *
     * @return yeni ham token, ya da token gecersizse bos
     */
    @Transactional
    public Optional<YenilemeSonucu> yenile(String hamToken) {
        if (hamToken == null || hamToken.isBlank()) {
            return Optional.empty();
        }

        Instant simdi = Instant.now();
        Optional<RefreshToken> kayitOpt = repository.findById(ozetle(hamToken));

        if (kayitOpt.isEmpty()) {
            // Bilinmeyen token: ya hic var olmadi ya da temizlendi.
            return Optional.empty();
        }

        RefreshToken kayit = kayitOpt.get();

        // HIRSIZLIK: daha once kullanilmis bir token yeniden geldi.
        if (kayit.getUsedAt() != null) {
            log.warn("Kullanilmis yenileme token'i tekrar denendi; "
                    + "oturum zinciri kapatiliyor. familyId={}", kayit.getFamilyId());
            repository.revokeFamily(kayit.getFamilyId(), simdi);
            return Optional.empty();
        }

        if (!kayit.kullanilabilir(simdi)) {
            return Optional.empty();
        }

        // Eskisini tuket, yenisini ayni zincirde uret.
        kayit.setUsedAt(simdi);
        repository.save(kayit);

        String yeniToken = uret(kayit.getUserId(), kayit.getFamilyId());
        return Optional.of(new YenilemeSonucu(yeniToken, kayit.getUserId()));
    }

    /**
     * Cikis: token'in ait oldugu zinciri kapatir.
     *
     * Zincirin tamami kapatiliyor cunku cikis yapan kullanici o oturumun
     * bitmesini bekler; zincirde duran baska bir token'la oturumun devam
     * edebilmesi cikisi anlamsiz kilardi.
     */
    @Transactional
    public void oturumuKapat(String hamToken) {
        if (hamToken == null || hamToken.isBlank()) {
            return;
        }
        repository.findById(ozetle(hamToken)).ifPresent(kayit ->
                repository.revokeFamily(kayit.getFamilyId(), Instant.now()));
    }

    /** Bir kullanicinin butun oturumlarini kapatir. */
    @Transactional
    public void kullanicininTumOturumlariniKapat(UUID userId) {
        repository.revokeAllForUser(userId, Instant.now());
    }

    /**
     * Suresi gecmis kayitlari siler.
     *
     * Suresi dolmus token zaten reddediliyor; tabloda durmasinin tek
     * etkisi sisirmek.
     */
    @Scheduled(fixedDelayString = "${app.security.refresh-cleanup-ms:3600000}")
    @Transactional
    public void temizle() {
        int silinen = repository.deleteExpired(Instant.now());
        if (silinen > 0) {
            log.debug("{} adet suresi gecmis yenileme token'i silindi", silinen);
        }
    }

    /** Token omru (cerez suresi ile ayni tutulmali). */
    public Duration tokenOmru() {
        return Duration.ofMillis(refreshExpirationMs);
    }

    // --- ic yardimcilar ---------------------------------------------------

    private String uret(UUID userId, String familyId) {
        byte[] ham = new byte[TOKEN_BAYT];
        rastgele.nextBytes(ham);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(ham);

        Instant simdi = Instant.now();
        repository.save(new RefreshToken(
                ozetle(token), userId, familyId,
                simdi.plusMillis(refreshExpirationMs), simdi));

        return token;
    }

    /**
     * Token'in SHA-256 ozeti.
     *
     * Veritabaninda ham token degil bu deger durur. Tabloyu ele geciren
     * biri buradaki ozetlerden calisan token uretemez.
     *
     * BCrypt kullanmiyoruz (sifrelerde kullandigimiz halde): BCrypt kasitli
     * olarak YAVASTIR, cunku sifreler kisa ve tahmin edilebilir. Buradaki
     * token 256 bit rastgele -- kaba kuvvetle tahmin edilmesi zaten
     * imkansiz, yavaslatmanin kazandiracagi bir sey yok. Ustelik her
     * yenileme isteginde dogrulama yapiliyor; BCrypt burada gereksiz
     * gecikme olurdu.
     */
    private static String ozetle(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] ozet = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(ozet.length * 2);
            for (byte b : ozet) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 her Java surumunde zorunlu; buraya dusulmez.
            throw new IllegalStateException("SHA-256 bulunamadi", e);
        }
    }

    /** Yenileme sonucu: yeni ham token ve sahibinin kimligi. */
    public record YenilemeSonucu(String yeniToken, UUID userId) {
    }
}
