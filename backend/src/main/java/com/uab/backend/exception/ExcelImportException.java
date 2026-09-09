package com.uab.backend.exception;

/**
 * Excel ice aktarmada dosyanin tamamini gecersiz kilan hatalar icin.
 *
 * Neden ayri bir tip: mesaji dogrudan yoneticiye gosteriyoruz, dolayisiyla
 * icerigi bilincli olarak yazilmis, Turkce ve eyleme donuk olmali. Genel
 * IllegalArgumentException kullanilsaydi Java'nin veya kutuphanelerin
 * urettigi teknik mesajlar da ayni yoldan ekrana dusebilirdi.
 *
 * Satir bazli hatalar bu tiple firlatilir ama dosyayi durdurmaz; servis
 * bunlari yakalayip ilgili satirin hatasi olarak raporlar.
 */
public class ExcelImportException extends RuntimeException {

    public ExcelImportException(String message) {
        super(message);
    }
}
