package com.uab.backend.service;

import com.uab.backend.exception.ExcelImportException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * Yuklenen dosyayi POI'ye actirmadan ONCE eleyen guvenlik kapisi.
 *
 * Neden ayri bir sinif: ice aktarma mantigi ile "bu dosya guvenli mi" sorusu
 * farkli iki is. Ayrica burasi disaridan gelen ham veriye dokunan tek yer
 * oldugu icin gozden gecirmesi kolay olsun istedik.
 *
 * Onemli not: burada yapilan sey antivirus taramasi DEGIL. Amac, dosyanin
 * gercekten Excel olup olmadigini ve makul boyutta olup olmadigini anlamak.
 * Kurum ortaminda dosyalarin ayrica antivirusten gecirilmesi gerekir.
 */
final class ExcelFileGuard {

    /**
     * Kabul edilen azami dosya boyutu. Bunun bir de Tomcat/Spring tarafindaki
     * multipart siniri var (application.yaml); ikisi birlikte calisir.
     */
    static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024; // 5 MB

    /** ZIP arsivi (xlsx, xlsm) imzasi: "PK\003\004". */
    private static final byte[] ZIP_SIGNATURE = {0x50, 0x4B, 0x03, 0x04};

    /** Eski Excel (xls) OLE2 bilesik dosya imzasi. */
    private static final byte[] OLE2_SIGNATURE =
            {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};

    private ExcelFileGuard() {
    }

    static void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ExcelImportException("Dosya secilmedi. Lutfen bir Excel dosyasi secip tekrar deneyin.");
        }

        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new ExcelImportException("Dosya cok buyuk ("
                    + formatSize(file.getSize()) + "). En fazla "
                    + formatSize(MAX_FILE_SIZE_BYTES) + " boyutunda dosya yukleyebilirsiniz.");
        }

        validateFileName(file.getOriginalFilename());
        validateSignature(file);
    }

    /**
     * Uzanti kontrolu tek basina yeterli degil (uzanti degistirmek serbest) ama
     * kullaniciya erken ve net geri bildirim verir. Asil karar imzada.
     */
    private static void validateFileName(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new ExcelImportException("Dosya adi okunamadi. Lutfen dosyayi tekrar secin.");
        }

        // Dosya adini hicbir yerde yola cevirmiyoruz; yine de icinde yol ayraci
        // varsa bu normal bir tarayici yuklemesi degildir.
        if (originalFilename.contains("/") || originalFilename.contains("\\")
                || originalFilename.contains("..")) {
            throw new ExcelImportException("Dosya adi gecersiz karakterler iceriyor. "
                    + "Dosyayi yeniden adlandirip tekrar deneyin.");
        }

        String lower = originalFilename.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".xlsx") && !lower.endsWith(".xls")) {
            throw new ExcelImportException("Yalnizca Excel dosyasi yukleyebilirsiniz (.xlsx veya .xls). "
                    + "Sectiginiz dosya: " + originalFilename);
        }
    }

    /**
     * Dosyanin ilk baytlarina bakar. Uzantisi .xlsx olan bir PDF veya calistirilabilir
     * dosya buradan geri doner; POI'ye hic ulasmaz.
     */
    private static void validateSignature(MultipartFile file) {
        byte[] header = new byte[8];
        int read;

        try (InputStream in = file.getInputStream()) {
            read = in.readNBytes(header, 0, header.length);
        } catch (IOException e) {
            throw new ExcelImportException("Dosya okunamadi. Lutfen tekrar deneyin.");
        }

        if (read < 4) {
            throw new ExcelImportException("Dosya bos veya okunamayacak kadar kucuk.");
        }

        if (startsWith(header, ZIP_SIGNATURE) || startsWith(header, OLE2_SIGNATURE)) {
            return;
        }

        throw new ExcelImportException("Bu dosya bir Excel dosyasi degil. "
                + "Uzantisi degistirilmis baska bir dosya (PDF, resim, program vb.) olabilir. "
                + "Excel'de acip .xlsx olarak kaydettikten sonra tekrar deneyin.");
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static String formatSize(long bytes) {
        if (bytes >= 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
        }
        return String.format(Locale.ROOT, "%.0f KB", bytes / 1024.0);
    }
}
