package com.uab.backend.service;

import com.uab.backend.audit.Audited;
import com.uab.backend.audit.FieldChanges;
import com.uab.backend.audit.StatusLabels;
import com.uab.backend.dto.ExamRequest;
import com.uab.backend.dto.ExamResponse;
import com.uab.backend.entity.Exam;
import com.uab.backend.entity.ExamStatus;
import com.uab.backend.exception.DuplicateResourceException;
import com.uab.backend.exception.ResourceNotFoundException;
import com.uab.backend.dto.PagedResponse;
import com.uab.backend.repository.ExamRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class ExamService {

    private final ExamRepository examRepository;

    public ExamService(ExamRepository examRepository) {
        this.examRepository = examRepository;
    }

    /** Sayfa boyutu ust siniri: istemci ne isterse istesin tek seferde bundan fazlasi donmez. */
    private static final int MAX_PAGE_SIZE = 200;
    private static final int DEFAULT_PAGE_SIZE = 20;

    private static final List<String> SORTABLE_FIELDS =
            List.of("examDate", "examName", "examCode", "status", "createdAt");

    /**
     * Filtreli ve sayfali sinav listesi.
     * search sinav adi ve kodunda aranir; status verilmezse tum durumlar doner.
     */
    public PagedResponse<ExamResponse> search(String search, String status,
                                              int page, int size, String sort, String direction) {

        ExamStatus statusFilter = parseStatus(status);
        Pageable pageable = buildPageable(page, size, sort, direction);

        Page<Exam> result = examRepository.search(blankToNull(search), statusFilter, pageable);
        return PagedResponse.from(result, this::toResponse);
    }

    /**
     * Gecersiz bir durum degeri filtreyi sessizce yok saymak yerine hata verir;
     * aksi halde istemci yaptigi yazim hatasini fark etmeden "tum kayitlar" alir.
     */
    private ExamStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ExamStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Gecersiz sinav durumu: " + status);
        }
    }

    private Pageable buildPageable(int page, int size, String sort, String direction) {
        int safePage = Math.max(page, 0);
        int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);

        String sortField = SORTABLE_FIELDS.contains(sort) ? sort : "examDate";
        Sort.Direction sortDirection = "asc".equalsIgnoreCase(direction)
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;

        return PageRequest.of(safePage, safeSize, Sort.by(sortDirection, sortField));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public ExamResponse getById(UUID id) {
        Exam exam = findExamOrThrow(id);
        return toResponse(exam);
    }

    @Audited(action = "CREATE", entityType = "Exam")
    public ExamResponse create(ExamRequest request) {
        if (examRepository.findByExamCode(request.getExamCode()).isPresent()) {
            throw new DuplicateResourceException("Bu sınav kodu zaten kayıtlı: " + request.getExamCode());
        }

        Exam exam = new Exam();
        exam.setExamName(request.getExamName());
        exam.setExamCode(request.getExamCode());
        exam.setExamDate(request.getExamDate());
        exam.setStatus(request.getStatus() != null
                ? ExamStatus.valueOf(request.getStatus())
                : ExamStatus.ACTIVE);

        Exam saved = examRepository.save(exam);

        // Olusturmada karsilastirilacak eski deger yok; kaydin dogdugu haldeki
        // alanlari yaziyoruz ki sonraki degisiklikler neyin uzerine geldi belli olsun.
        // Sinav adi ve kodu etikette zaten gectigi icin burada tekrarlanmiyor.
        ExamResponse response = toResponse(saved);
        response.setAuditChanges(FieldChanges.before()
                .snapshot("Sinav tarihi", saved.getExamDate())
                .snapshot("Durum", StatusLabels.of(saved.getStatus()))
                .describe());
        return response;
    }

    @Audited(action = "UPDATE", entityType = "Exam")
    public ExamResponse update(UUID id, ExamRequest request) {
        Exam exam = findExamOrThrow(id);

        examRepository.findByExamCode(request.getExamCode())
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new DuplicateResourceException("Bu sınav kodu zaten kayıtlı: " + request.getExamCode());
                });

        // Alanlarin eski hali degistirilmeden once yakalaniyor; denetim kaydini
        // yazan aspect metot bittikten sonra devreye girdigi icin o ana kadar
        // eski degerler kaybolmus oluyor.
        FieldChanges changes = FieldChanges.before()
                .field("Sinav adi", exam.getExamName())
                .field("Sinav kodu", exam.getExamCode())
                .field("Sinav tarihi", exam.getExamDate())
                .field("Durum", StatusLabels.of(exam.getStatus()));

        exam.setExamName(request.getExamName());
        exam.setExamCode(request.getExamCode());
        exam.setExamDate(request.getExamDate());
        if (request.getStatus() != null) {
            exam.setStatus(ExamStatus.valueOf(request.getStatus()));
        }

        Exam saved = examRepository.save(exam);

        changes.after("Sinav adi", saved.getExamName())
                .after("Sinav kodu", saved.getExamCode())
                .after("Sinav tarihi", saved.getExamDate())
                .after("Durum", StatusLabels.of(saved.getStatus()));

        ExamResponse response = toResponse(saved);
        response.setAuditChanges(changes.describe());
        return response;
    }

    /**
     * Silinen kaydin bilgisi geriye donuyor cunku denetim kaydi metot bittikten
     * sonra yaziliyor; o an kayit veritabaninda olmadigi icin adini/kodunu
     * silmeden once yakalamak zorundayiz. Controller donen degeri kullanmiyor.
     */
    @Audited(action = "DELETE", entityType = "Exam")
    public ExamResponse delete(UUID id) {
        Exam exam = findExamOrThrow(id);

        ExamResponse silinen = toResponse(exam);
        // Kayit gittikten sonra geriye sadece denetim satiri kaliyor; son hali
        // oraya yazilmazsa neyin silindigi hicbir yerden geri getirilemez.
        silinen.setAuditChanges(FieldChanges.before()
                .snapshot("Sinav tarihi", exam.getExamDate())
                .snapshot("Durum", StatusLabels.of(exam.getStatus()))
                .describe());

        examRepository.delete(exam);
        return silinen;
    }

    private Exam findExamOrThrow(UUID id) {
        return examRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sınav bulunamadı: " + id));
    }

    private ExamResponse toResponse(Exam exam) {
        return new ExamResponse(
                exam.getId(),
                exam.getExamName(),
                exam.getExamCode(),
                exam.getExamDate(),
                exam.getStatus().name(),
                exam.getCreatedAt(),
                exam.getUpdatedAt()
        );
    }
}
