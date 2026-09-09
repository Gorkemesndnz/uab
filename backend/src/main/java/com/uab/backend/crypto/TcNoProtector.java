package com.uab.backend.crypto;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

/**
 * TC kimlik numarasini veritabaninda korur.
 *
 * Neden sifre gibi BCrypt kullanmiyoruz: sifreyi hicbir zaman geri okumuyoruz,
 * yalnizca "girilen sifre bununla eslesiyor mu" diye soruyoruz. TC ise
 * aranmak zorunda -- giris yapan adayin kaydini TC ile buluyoruz. BCrypt her
 * cagrisinda farkli sonuc uretir (tuz rastgele), dolayisiyla WHERE ile
 * aranamaz. Bu yuzden iki ayri islem yapiyoruz:
 *
 * 1) ARAMA icin HMAC-SHA256 (deterministik): ayni TC hep ayni cikti verir,
 *    dolayisiyla indekslenip WHERE ile aranabilir. Anahtar olmadan ciktidan
 *    TC'ye donulemez. Duz SHA-256 yeterli olmazdi: TC uzayi 11 hane, saldirgan
 *    hepsini deneyip tabloyu cozerdi. Gizli anahtar bunu engelliyor.
 *
 * 2) GOSTERIM icin AES-256-GCM (sifreleme): admin bir kaydin TC'sini gormek
 *    istediginde geri cozulebilmeli. GCM ayrica butunluk de doguluyor --
 *    veritabaninda sifreli metin degistirilirse cozme basarisiz olur, sessizce
 *    yanlis veri donmez.
 *
 * Onemli: bu koruma veritabani sizmasina karsidir. Anahtarlar uygulamanin
 * ortam degiskenlerinde durur; saldirgan hem veritabanini hem anahtari ele
 * gecirirse koruma sona erer. Bu yuzden anahtarlar depoya girmez.
 */
@Component
public class TcNoProtector {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String CIPHER_ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final int GCM_IV_LENGTH_BYTES = 12;

    private final SecretKeySpec searchKey;
    private final SecretKeySpec cipherKey;
    private final SecureRandom random = new SecureRandom();

    /**
     * Iki ayri anahtar kullaniyoruz: birinin sizmasi digerini etkilemesin.
     * Arama anahtari sizarsa saldirgan TC deneyip eslesme arayabilir ama
     * kayitli TC'leri okuyamaz; sifreleme anahtari sizarsa okuyabilir ama
     * bu ikisi ayni anda gerekmez.
     */
    public TcNoProtector(
            @Value("${app.crypto.tc-search-key}") String searchKeyBase64,
            @Value("${app.crypto.tc-cipher-key}") String cipherKeyBase64) {

        byte[] searchKeyBytes = decodeKey(searchKeyBase64, "app.crypto.tc-search-key");
        byte[] cipherKeyBytes = decodeKey(cipherKeyBase64, "app.crypto.tc-cipher-key");

        if (cipherKeyBytes.length != 32) {
            throw new IllegalStateException(
                    "app.crypto.tc-cipher-key AES-256 icin 32 bayt olmali, gelen: "
                            + cipherKeyBytes.length + " bayt");
        }
        if (searchKeyBytes.length < 32) {
            throw new IllegalStateException(
                    "app.crypto.tc-search-key en az 32 bayt olmali, gelen: "
                            + searchKeyBytes.length + " bayt");
        }

        this.searchKey = new SecretKeySpec(searchKeyBytes, HMAC_ALGORITHM);
        this.cipherKey = new SecretKeySpec(cipherKeyBytes, "AES");
    }

    private static byte[] decodeKey(String value, String propertyName) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(propertyName + " tanimli degil. "
                    + "Anahtar uretmek icin: openssl rand -base64 32");
        }
        try {
            return Base64.getDecoder().decode(value.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(propertyName + " gecerli Base64 degil", e);
        }
    }

    /**
     * Aranabilir parmak izi uretir. Ayni TC her zaman ayni sonucu verir,
     * dolayisiyla veritabaninda indekslenip esitlikle aranabilir.
     *
     * Kismi arama (LIKE '%555%') bu deger uzerinde calismaz -- parmak izi
     * TC'nin tamamindan uretilir, parcasi aranamaz. Admin ekraninda TC ile
     * arama bu yuzden tam 11 hane ister.
     */
    public String searchHash(String tcNo) {
        String normalized = normalize(tcNo);
        if (normalized == null) {
            return null;
        }
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(searchKey);
            byte[] digest = mac.doFinal(normalized.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            // Algoritma ve anahtar sabit; buraya dusmek yapilandirma hatasidir.
            throw new IllegalStateException("TC arama parmak izi uretilemedi", e);
        }
    }

    /**
     * Geri cozulebilir sifreli metin uretir.
     *
     * Her cagrida yeni bir IV uretiliyor, dolayisiyla ayni TC her seferinde
     * farkli sifreli metin verir. Bu kasitli: ayni cikti tekrar etseydi
     * "bu iki kayit ayni kisiye ait" bilgisi anahtarsiz da okunurdu.
     * Arama zaten searchHash uzerinden yapiliyor.
     */
    public String encrypt(String tcNo) {
        String normalized = normalize(tcNo);
        if (normalized == null) {
            return null;
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            random.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(CIPHER_ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, cipherKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            byte[] encrypted = cipher.doFinal(normalized.getBytes(StandardCharsets.UTF_8));

            // IV gizli degil ama cozerken gerekli; sifreli metnin onune ekliyoruz.
            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);

            return Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("TC sifrelenemedi", e);
        }
    }

    /**
     * Sifreli metni cozer. Veri bozulmus veya degistirilmisse GCM butunluk
     * kontrolu basarisiz olur ve istisna firlatilir -- sessizce yanlis deger
     * donmemesi bilincli.
     */
    public String decrypt(String encrypted) {
        if (encrypted == null || encrypted.isBlank()) {
            return null;
        }
        try {
            byte[] combined = Base64.getDecoder().decode(encrypted);
            if (combined.length <= GCM_IV_LENGTH_BYTES) {
                throw new IllegalStateException("Sifreli TC beklenenden kisa");
            }

            byte[] iv = Arrays.copyOfRange(combined, 0, GCM_IV_LENGTH_BYTES);
            byte[] payload = Arrays.copyOfRange(combined, GCM_IV_LENGTH_BYTES, combined.length);

            Cipher cipher = Cipher.getInstance(CIPHER_ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, cipherKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            return new String(cipher.doFinal(payload), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("TC cozulemedi; veri bozulmus olabilir", e);
        }
    }

    /**
     * Ekranda gosterim icin maskeler: 12345678901 -> *********01
     *
     * Son iki hane birakiliyor ki admin bir kaydi listede ayirt edebilsin.
     * Tamamini gormek icin ayri bir islem var ve o islem denetime dusuyor.
     */
    public static String mask(String tcNo) {
        String normalized = normalize(tcNo);
        if (normalized == null) {
            return null;
        }
        if (normalized.length() <= 2) {
            return "*".repeat(normalized.length());
        }
        return "*".repeat(normalized.length() - 2) + normalized.substring(normalized.length() - 2);
    }

    /**
     * Bosluklari atar. Kullanicidan gelen TC'de bastan/sondan bosluk olabilir;
     * normalize edilmezse ayni kisi icin farkli parmak izi uretilir.
     */
    private static String normalize(String tcNo) {
        if (tcNo == null) {
            return null;
        }
        String trimmed = tcNo.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
