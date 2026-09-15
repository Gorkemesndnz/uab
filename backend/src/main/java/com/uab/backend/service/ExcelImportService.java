package com.uab.backend.service;

import com.uab.backend.audit.Audited;
import com.uab.backend.crypto.TcNoProtector;
import com.uab.backend.dto.ExamResultRequest;
import com.uab.backend.dto.ExcelImportResponse;
import com.uab.backend.dto.ExcelImportRowError;
import com.uab.backend.entity.Exam;
import com.uab.backend.entity.ResultStatus;
import com.uab.backend.exception.ExcelImportException;
import com.uab.backend.repository.ExamRepository;
import com.uab.backend.repository.ExamResultRepository;
import com.uab.backend.security.RateLimitService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.apache.poi.EmptyFileException;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Excel dosyasindan toplu sinav sonucu ice aktarma.
 *
 * Beklenen sutun sirasi (1. satir baslik, veriler 2. satirdan baslar):
 * A: examCode | B: candidateTcNo | C: candidateFullName | D: status (opsiyonel) | E: explanation (opsiyonel)
 *
 * Satir bazli hata yonetimi: bir satir hataliysa digerleri etkilenmez, her
 * satirin sonucu ayri ayri raporlanir.
 *
 * Dosya disaridan geldigi icin once {@link ExcelFileGuard} ile dogrulanir;
 * ancak ondan sonra POI'ye acturulur.
 */
@Service
public class ExcelImportService {

    /**
     * Tek seferde islenebilecek azami satir sayisi. Ustu reddedilir; amac hem
     * istegin dakikalarca surmesini hem de bellegin dolmasini onlemek.
     */
    private static final int MAX_ROWS = 10_000;

    private final ExamResultService examResultService;
    private final ExamRepository examRepository;
    private final ExamResultRepository examResultRepository;
    private final TcNoProtector tcNoProtector;
    private final Validator validator;
    private final RateLimitService rateLimitService;

    /**
     * Ice aktarmanin saatlik siniri.
     *
     * BURADAKI TEHDIT FARKLI: TC acma ucunda derdimiz veri sizdirmaktı;
     * burada KAYNAK TUKETME. Her istek 5 MB'a kadar dosya + 10.000 satira
     * kadar isleme demek. Art arda gonderilirse sunucu baska hicbir isi
     * yapamaz hale gelir.
     *
     * NEDEN SAATTE 10: gercek kullanimda yonetici gunde birkac kez dosya
     * yukluyor; arka arkaya on kez yuklemek zaten olagandisi. Esik, o
     * olagandisi durumu bile rahatca karsilayacak kadar genis.
     */
    private final int iceAktarmaLimiti;
    private static final Duration ICE_AKTARMA_PENCERESI = Duration.ofHours(1);

    public ExcelImportService(ExamResultService examResultService,
                              ExamRepository examRepository,
                              ExamResultRepository examResultRepository,
                              Validator validator,
                              TcNoProtector tcNoProtector,
                              RateLimitService rateLimitService,
                              @Value("${app.security.rate-limit.excel-import-per-hour:10}") int iceAktarmaLimiti) {
        this.examResultService = examResultService;
        this.examRepository = examRepository;
        this.examResultRepository = examResultRepository;
        this.validator = validator;
        this.tcNoProtector = tcNoProtector;
        this.rateLimitService = rateLimitService;
        this.iceAktarmaLimiti = iceAktarmaLimiti;
    }

    @Audited(action = "IMPORT", entityType = "ExamResult")
    public ExcelImportResponse importExamResults(MultipartFile file) {
        /*
         * Sinir, dosyaya DOKUNMADAN once. ExcelFileGuard bile dosyayi
         * okumaya basliyor; sinira takilacak bir istegin o isi yapmasinin
         * anlami yok.
         */
        var auth = SecurityContextHolder.getContext().getAuthentication();
        String kullanici = auth == null ? null : auth.getName();
        rateLimitService.kontrolEt(
                // Duz birlestirme degil: kullanici null oldugunda anahtar
                // "...:null" METNINE donusur ve kimligi cikarilamayan butun
                // cagrilar tek ortak kovaya duserdi.
                kullanici == null ? null : "excel-ice-aktarma:" + kullanici,
                iceAktarmaLimiti,
                ICE_AKTARMA_PENCERESI,
                "Çok fazla içe aktarma isteği yapıldı. Lütfen bir süre sonra tekrar deneyin.");

        ExcelFileGuard.validate(file);

        List<ExcelImportRowError> errors = new ArrayList<>();
        List<RawRow> rows;

        // Zip bomb korumasi: xlsx aslinda bir zip arsivi. Cok yuksek sikistirma
        // oranli bir dosya acilirken bellegi doldurabilir; POI'nin esigini
        // dosya basina daraltiyoruz.
        ZipSecureFile.setMinInflateRatio(0.005d);

        try (InputStream inputStream = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(inputStream)) {

            if (workbook.getNumberOfSheets() == 0) {
                throw new ExcelImportException(
                        "Dosyada hicbir sayfa yok. Bos bir dosya gondermis olabilirsiniz.");
            }

            Sheet sheet = workbook.getSheetAt(0);
            rows = readRows(sheet);

        } catch (ExcelImportException e) {
            throw e;
        } catch (EmptyFileException e) {
            throw new ExcelImportException("Dosya bos. Lutfen icinde veri olan bir Excel dosyasi secin.");
        } catch (IOException e) {
            throw new ExcelImportException("Dosya okunamadi. Dosya bozuk olabilir; Excel ile acip "
                    + "Farkli Kaydet secenegiyle .xlsx olarak kaydedip tekrar deneyin.");
        } catch (RuntimeException e) {
            // POI bicim/bellek hatalarini kendi tipleriyle firlatiyor
            // (RecordFormatException, POIXMLException, NotOfficeXmlFileException...).
            // Kullaniciya ic detay sizdirmadan tek ve anlasilir mesaj veriyoruz.
            throw new ExcelImportException("Dosya okunamadi. Gecerli bir Excel dosyasi oldugundan emin olun "
                    + "(bozuk, parola korumali veya desteklenmeyen bir dosya olabilir).");
        }

        if (rows.isEmpty()) {
            throw new ExcelImportException("Dosyada islenecek satir bulunamadi. Ilk satir baslik kabul edilir, "
                    + "veriler 2. satirdan itibaren yazilmalidir.");
        }

        return processRows(rows, errors);
    }

    /**
     * Satirlari once bellege alir. Boylece sinav kodlari ve mukerrer kontrolu
     * icin gereken veriyi tek sorguda cekebiliyoruz (satir basina sorgu yerine).
     */
    private List<RawRow> readRows(Sheet sheet) {
        List<RawRow> rows = new ArrayList<>();

        for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null || isRowEmpty(row)) {
                continue;
            }

            if (rows.size() >= MAX_ROWS) {
                throw new ExcelImportException("Dosyada " + MAX_ROWS + " satirdan fazla veri var. "
                        + "Lutfen dosyayi parcalara bolup ayri ayri yukleyin.");
            }

            rows.add(new RawRow(
                    rowIndex + 1, // Excel'de gorunen gercek satir no
                    getStringCell(row, 0),
                    getStringCell(row, 1),
                    getStringCell(row, 2),
                    getStringCell(row, 3),
                    getStringCell(row, 4)));
        }
        return rows;
    }

    private ExcelImportResponse processRows(List<RawRow> rows, List<ExcelImportRowError> errors) {
        // Dosyadaki tum sinav kodlarini TEK sorguda cek.
        Set<String> codes = rows.stream()
                .map(r -> trim(r.examCode()))
                .filter(c -> c != null && !c.isBlank())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        Map<String, Exam> examsByCode = new HashMap<>();
        if (!codes.isEmpty()) {
            for (Exam exam : examRepository.findByExamCodeIn(codes)) {
                examsByCode.put(exam.getExamCode(), exam);
            }
        }

        // Mukerrer kontrolu icin ilgili sinavlarin mevcut TC parmak izlerini TEK sorguda cek.
        // Veritabaninda acik TC durmadigi icin karsilastirma parmak izi uzerinden yapiliyor;
        // ayni TC hep ayni parmak izini verdiginden mukerrer yakalama aynen calisiyor.
        Set<UUID> examIds = examsByCode.values().stream().map(Exam::getId).collect(Collectors.toSet());
        Set<String> existingKeys = new HashSet<>();
        if (!examIds.isEmpty()) {
            for (Object[] pair : examResultRepository.findExamIdAndTcHashByExamIdIn(examIds)) {
                existingKeys.add(pair[0] + "|" + pair[1]);
            }
        }

        // Giris yapan yoneticinin id'si her satirda degil, bir kez okunuyor.
        UUID adminId = examResultService.currentAdminId();

        int successCount = 0;

        for (RawRow raw : rows) {
            try {
                String examCode = trim(raw.examCode());
                String tcNo = trim(raw.candidateTcNo());
                String fullName = trim(raw.candidateFullName());

                if (isBlank(examCode)) {
                    throw new ExcelImportException("Sinav kodu bos olamaz (A sutunu)");
                }
                if (isBlank(tcNo)) {
                    throw new ExcelImportException("TC no bos olamaz (B sutunu)");
                }
                if (isBlank(fullName)) {
                    throw new ExcelImportException("Aday adi bos olamaz (C sutunu)");
                }

                Exam exam = examsByCode.get(examCode);
                if (exam == null) {
                    throw new ExcelImportException("Sinav kodu bulunamadi: " + examCode
                            + " - Sinavlar sekmesindeki kodla birebir ayni olmali.");
                }

                String key = exam.getId() + "|" + tcNoProtector.searchHash(tcNo);
                if (existingKeys.contains(key)) {
                    // Hata mesaji kullaniciya ve log'a gidiyor; TC'yi maskeli yaziyoruz.
                    throw new ExcelImportException(
                            "Bu sinav icin bu TC no'ya ait sonuc zaten kayitli: "
                                    + TcNoProtector.mask(tcNo));
                }

                ExamResultRequest request = new ExamResultRequest();
                request.setExamId(exam.getId());
                request.setCandidateTcNo(tcNo);
                request.setCandidateFullName(fullName);
                request.setStatus(parseStatus(raw.status()));
                String explanation = trim(raw.explanation());
                request.setExplanation(isBlank(explanation) ? null : explanation);

                validateRequest(request);
                examResultService.createForImport(exam, tcNo, fullName,
                        request.getStatus(), request.getExplanation(), adminId);

                // Ayni dosyada tekrar eden satir da mukerrer sayilsin.
                existingKeys.add(key);
                successCount++;

            } catch (ExcelImportException | IllegalArgumentException ex) {
                errors.add(new ExcelImportRowError(raw.rowNumber(), ex.getMessage()));
            } catch (RuntimeException ex) {
                // Beklenmedik hata tek satiri dusursun, dosyanin tamamini degil.
                errors.add(new ExcelImportRowError(raw.rowNumber(),
                        "Satir kaydedilemedi. Verileri kontrol edip tekrar deneyin."));
            }
        }

        return new ExcelImportResponse(rows.size(), successCount, errors.size(), errors);
    }

    /**
     * Durum sutunu bos birakilabilir (servis PENDING atar). Doluysa hem Ingilizce
     * enum adini hem Turkce karsiligini kabul ediyoruz: yonetici ekranda
     * Basarili goruyorsa Excel'e de oyle yazmasi dogal.
     */
    private String parseStatus(String rawStatus) {
        String status = trim(rawStatus);
        if (isBlank(status)) {
            return null;
        }

        String normalized = normalizeForCompare(status);
        return switch (normalized) {
            case "BEKLEMEDE", "DEGERLENDIRILIYOR", "PENDING" -> ResultStatus.PENDING.name();
            case "BASARILI", "GECTI", "APPROVED" -> ResultStatus.APPROVED.name();
            case "BASARISIZ", "KALDI", "REJECTED" -> ResultStatus.REJECTED.name();
            default -> throw new ExcelImportException("Gecersiz durum: " + status
                    + " - Kullanilabilir degerler: Beklemede, Basarili, Basarisiz "
                    + "(veya PENDING, APPROVED, REJECTED). Bos birakilirsa Beklemede kabul edilir.");
        };
    }

    /**
     * Durum metnini karsilastirmaya hazirlar: Turkce harfleri ASCII karsiligina
     * indirger, sonra buyutur.
     *
     * Neden gerekli: Turkce locale'de "Basarili".toUpperCase() "BASARILİ" verir --
     * son harf noktali I olur ve hicbir case'e uymaz. Yani Turkce klavyesi
     * olmayan bir yoneticinin yazdigi duz ASCII metin reddedilirdi. Harfleri
     * once sadelestirip Locale.ROOT ile buyuterek "Başarılı", "BAŞARILI",
     * "basarili" ve "Basarili" yazimlarinin hepsini ayni kovaya dusuruyoruz.
     */
    private static String normalizeForCompare(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (char c : value.toCharArray()) {
            sb.append(switch (c) {
                case 'ı', 'İ', 'i', 'I' -> 'i';
                case 'ş', 'Ş' -> 's';
                case 'ğ', 'Ğ' -> 'g';
                case 'ü', 'Ü' -> 'u';
                case 'ö', 'Ö' -> 'o';
                case 'ç', 'Ç' -> 'c';
                default -> c;
            });
        }
        return sb.toString().toUpperCase(Locale.ROOT);
    }

    /**
     * REST ucundaki @Valid bu yoldan gecmiyor: istek nesnesi kod icinde
     * olusturuluyor, dolayisiyla bean validation kurallari (ornegin TC no'nun
     * 11 hane olmasi) kendiliginden calismaz. Excel'den gelen satirin da ayni
     * kurallara tabi olmasi icin dogrulayiciyi burada elle cagiriyoruz.
     */
    private void validateRequest(ExamResultRequest request) {
        Set<ConstraintViolation<ExamResultRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .map(ConstraintViolation::getMessage)
                    .collect(Collectors.joining(", "));
            throw new ExcelImportException(message);
        }
    }

    private boolean isRowEmpty(Row row) {
        for (int i = 0; i < 3; i++) {
            String value = getStringCell(row, i);
            if (value != null && !value.isBlank()) {
                return false;
            }
        }
        return true;
    }

    private String getStringCell(Row row, int cellIndex) {
        Cell cell = row.getCell(cellIndex);
        if (cell == null) {
            return null;
        }
        CellType type = cell.getCellType();

        // Formullu hucrede formulun kendisi degil, hesaplanan sonuc okunmali.
        if (type == CellType.FORMULA) {
            try {
                type = cell.getCachedFormulaResultType();
            } catch (RuntimeException e) {
                return null;
            }
        }

        return switch (type) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> numericToString(cell);
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case BLANK, ERROR -> null;
            default -> safeToString(cell);
        };
    }

    private String numericToString(Cell cell) {
        double numValue;
        try {
            numValue = cell.getNumericCellValue();
        } catch (RuntimeException e) {
            return null;
        }
        // TC no gibi degerler Excel'de sayi olarak tutuluyor; 1.2345678901E10
        // gibi bilimsel gosterime dusmemesi icin tam sayiyi duz yaziyoruz.
        if (numValue == Math.floor(numValue) && !Double.isInfinite(numValue)) {
            return String.valueOf((long) numValue);
        }
        return String.valueOf(numValue);
    }

    private String safeToString(Cell cell) {
        try {
            return cell.toString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * Dosyadan okunan ham satir. Once tumu bellege alinir, sonra toplu
     * sorgularla islenir.
     */
    private record RawRow(int rowNumber, String examCode, String candidateTcNo,
                          String candidateFullName, String status, String explanation) {
    }
}
