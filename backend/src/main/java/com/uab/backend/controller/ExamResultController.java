package com.uab.backend.controller;

import com.uab.backend.dto.ExamResultRequest;
import com.uab.backend.dto.ExamResultResponse;
import com.uab.backend.dto.ExcelImportResponse;
import com.uab.backend.dto.PagedResponse;
import com.uab.backend.dto.TcNoRevealResponse;
import com.uab.backend.service.ExamResultService;
import com.uab.backend.service.ExcelImportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/exam-results")
public class ExamResultController {

    private final ExamResultService examResultService;
    private final ExcelImportService excelImportService;

    public ExamResultController(ExamResultService examResultService, ExcelImportService excelImportService) {
        this.examResultService = examResultService;
        this.excelImportService = excelImportService;
    }

    /**
     * Sayfali sonuc listesi.
     * Parametre verilmezse ilk 20 kayit olusturulma tarihine gore azalan sirali doner.
     */
    @GetMapping
    public PagedResponse<ExamResultResponse> search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID examId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sort,
            @RequestParam(defaultValue = "desc") String direction) {

        return examResultService.search(search, status, examId, page, size, sort, direction);
    }

    @GetMapping("/{id}")
    public ExamResultResponse getById(@PathVariable UUID id) {
        return examResultService.getById(id);
    }

    /**
     * Bir kaydin acik TC kimlik numarasi.
     *
     * Liste ucu TC'yi maskeli donduruyor; tamamini gormek icin bu uc
     * cagrilir ve cagri denetim kaydina duser (bkz. ExamResultService).
     */
    @GetMapping("/{id}/tc-no")
    public TcNoRevealResponse revealTcNo(@PathVariable UUID id) {
        return examResultService.revealTcNo(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ExamResultResponse create(@Valid @RequestBody ExamResultRequest request) {
        return examResultService.create(request);
    }

    @PutMapping("/{id}")
    public ExamResultResponse update(@PathVariable UUID id, @RequestBody ExamResultRequest request) {
        return examResultService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        examResultService.delete(id);
    }

    @PostMapping("/import")
    public ExcelImportResponse importExcel(@RequestParam("file") MultipartFile file) {
        return excelImportService.importExamResults(file);
    }
}
