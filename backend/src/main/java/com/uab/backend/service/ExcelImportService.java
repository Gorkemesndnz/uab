package com.uab.backend.service;

import com.uab.backend.dto.ExamResultRequest;
import com.uab.backend.dto.ExcelImportResponse;
import com.uab.backend.dto.ExcelImportRowError;
import com.uab.backend.exception.ResourceNotFoundException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Excel dosyasından toplu sınav sonucu içe aktarma.
 * Beklenen sütun sırası (1. satır başlık, veriler 2. satırdan başlar):
 * A: examCode | B: candidateTcNo | C: candidateFullName | D: status (opsiyonel) | E: explanation (opsiyonel)
 *
 * Satır bazlı hata yönetimi: bir satır hatalıysa diğer satırlar etkilenmez,
 * her satırın sonucu (başarılı/başarısız + sebep) ayrı ayrı raporlanır.
 */
@Service
public class ExcelImportService {

    private final ExamResultService examResultService;
    private final Validator validator;

    public ExcelImportService(ExamResultService examResultService, Validator validator) {
        this.examResultService = examResultService;
        this.validator = validator;
    }

    public ExcelImportResponse importExamResults(MultipartFile file) {
        List<ExcelImportRowError> errors = new ArrayList<>();
        int totalRows = 0;
        int successCount = 0;

        try (InputStream inputStream = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(inputStream)) {

            Sheet sheet = workbook.getSheetAt(0);

            for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row == null || isRowEmpty(row)) {
                    continue;
                }

                totalRows++;
                int excelRowNumber = rowIndex + 1; // kullanıcıya gösterilecek satır no (Excel'deki gerçek satır)

                try {
                    ExamResultRequest request = parseRow(row);
                    validateRequest(request);
                    examResultService.create(request);
                    successCount++;
                } catch (Exception ex) {
                    errors.add(new ExcelImportRowError(excelRowNumber, ex.getMessage()));
                }
            }

        } catch (IOException e) {
            throw new IllegalArgumentException("Excel dosyası okunamadı: " + e.getMessage());
        }

        return new ExcelImportResponse(totalRows, successCount, errors.size(), errors);
    }

    private ExamResultRequest parseRow(Row row) {
        String examCode = getStringCell(row, 0);
        String candidateTcNo = getStringCell(row, 1);
        String candidateFullName = getStringCell(row, 2);
        String status = getStringCell(row, 3);
        String explanation = getStringCell(row, 4);

        if (examCode == null || examCode.isBlank()) {
            throw new IllegalArgumentException("Sınav kodu (examCode) boş olamaz");
        }
        if (candidateTcNo == null || candidateTcNo.isBlank()) {
            throw new IllegalArgumentException("TC no (candidateTcNo) boş olamaz");
        }
        if (candidateFullName == null || candidateFullName.isBlank()) {
            throw new IllegalArgumentException("Aday adı (candidateFullName) boş olamaz");
        }

        ExamResultRequest request = new ExamResultRequest();
        request.setExamId(resolveExamId(examCode));
        request.setCandidateTcNo(candidateTcNo.trim());
        request.setCandidateFullName(candidateFullName.trim());
        request.setStatus(status != null && !status.isBlank() ? status.trim().toUpperCase() : null);
        request.setExplanation(explanation != null && !explanation.isBlank() ? explanation.trim() : null);

        return request;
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
            throw new IllegalArgumentException(message);
        }
    }

    private java.util.UUID resolveExamId(String examCode) {
        return examResultService.findExamIdByCode(examCode)
                .orElseThrow(() -> new ResourceNotFoundException("Sınav kodu bulunamadı: " + examCode));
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
        if (cell.getCellType() == CellType.STRING) {
            return cell.getStringCellValue();
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            double numValue = cell.getNumericCellValue();
            if (numValue == Math.floor(numValue)) {
                return String.valueOf((long) numValue);
            }
            return String.valueOf(numValue);
        }
        return cell.toString();
    }
}
