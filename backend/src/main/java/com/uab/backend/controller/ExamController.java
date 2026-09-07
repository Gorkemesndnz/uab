package com.uab.backend.controller;

import com.uab.backend.dto.ExamRequest;
import com.uab.backend.dto.ExamResponse;
import com.uab.backend.dto.PagedResponse;
import com.uab.backend.service.ExamService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/admin/exams")
public class ExamController {

    private final ExamService examService;

    public ExamController(ExamService examService) {
        this.examService = examService;
    }

    /**
     * Sayfali sinav listesi.
     * Parametre verilmezse ilk 20 kayit sinav tarihine gore azalan siralı doner.
     */
    @GetMapping
    public PagedResponse<ExamResponse> search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "examDate") String sort,
            @RequestParam(defaultValue = "desc") String direction) {

        return examService.search(search, status, page, size, sort, direction);
    }

    @GetMapping("/{id}")
    public ExamResponse getById(@PathVariable UUID id) {
        return examService.getById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ExamResponse create(@Valid @RequestBody ExamRequest request) {
        return examService.create(request);
    }

    @PutMapping("/{id}")
    public ExamResponse update(@PathVariable UUID id, @Valid @RequestBody ExamRequest request) {
        return examService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        examService.delete(id);
    }
}
