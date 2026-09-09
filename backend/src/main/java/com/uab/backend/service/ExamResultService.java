package com.uab.backend.service;

import com.uab.backend.audit.Audited;
import com.uab.backend.audit.FieldChanges;
import com.uab.backend.audit.StatusLabels;
import com.uab.backend.dto.ExamResultRequest;
import com.uab.backend.dto.ExamResultResponse;
import com.uab.backend.entity.Exam;
import com.uab.backend.entity.ExamResult;
import com.uab.backend.entity.ResultStatus;
import com.uab.backend.exception.DuplicateResourceException;
import com.uab.backend.exception.ResourceNotFoundException;
import com.uab.backend.repository.ExamRepository;
import com.uab.backend.repository.ExamResultRepository;
import com.uab.backend.dto.PagedResponse;
import com.uab.backend.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ExamResultService {

    private final ExamResultRepository examResultRepository;
    private final ExamRepository examRepository;
    private final UserRepository userRepository;

    public ExamResultService(ExamResultRepository examResultRepository, ExamRepository examRepository,
                              UserRepository userRepository) {
        this.examResultRepository = examResultRepository;
        this.examRepository = examRepository;
        this.userRepository = userRepository;
    }

    private static final int MAX_PAGE_SIZE = 200;
    private static final int DEFAULT_PAGE_SIZE = 20;

    private static final List<String> SORTABLE_FIELDS =
            List.of("createdAt", "candidateFullName", "candidateTcNo", "status");

    /**
     * Filtreli ve sayfali sonuc listesi.
     * search; aday adi, TC no ve sinav adinda birlikte aranir.
     */
    public PagedResponse<ExamResultResponse> search(String search, String status, UUID examId,
                                                    int page, int size, String sort, String direction) {

        ResultStatus statusFilter = parseStatus(status);
        Pageable pageable = buildPageable(page, size, sort, direction);

        Page<ExamResult> result = examResultRepository.search(
                blankToNull(search), statusFilter, examId, pageable);

        return PagedResponse.from(result, this::toResponse);
    }

    private ResultStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ResultStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Gecersiz sonuc durumu: " + status);
        }
    }

    private Pageable buildPageable(int page, int size, String sort, String direction) {
        int safePage = Math.max(page, 0);
        int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);

        String sortField = SORTABLE_FIELDS.contains(sort) ? sort : "createdAt";
        Sort.Direction sortDirection = "asc".equalsIgnoreCase(direction)
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;

        return PageRequest.of(safePage, safeSize, Sort.by(sortDirection, sortField));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public ExamResultResponse getById(UUID id) {
        return toResponse(findResultOrThrow(id));
    }

    public List<ExamResultResponse> getByCandidateTcNo(String tcNo) {
        return examResultRepository.findByCandidateTcNo(tcNo).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Excel import sırasında satır içindeki examCode'dan gerçek exam id'yi bulmak için kullanılır.
     */
    public Optional<UUID> findExamIdByCode(String examCode) {
        return examRepository.findByExamCode(examCode).map(Exam::getId);
    }

    @Audited(action = "CREATE", entityType = "ExamResult")
    public ExamResultResponse create(ExamResultRequest request) {
        Exam exam = findExamOrThrow(request.getExamId());

        examResultRepository.findByExamIdAndCandidateTcNo(request.getExamId(), request.getCandidateTcNo())
                .ifPresent(existing -> {
                    throw new DuplicateResourceException(
                            "Bu sınav için bu TC no'ya ait sonuç zaten kayıtlı: " + request.getCandidateTcNo());
                });

        ExamResult result = new ExamResult();
        result.setExam(exam);
        result.setCandidateTcNo(request.getCandidateTcNo());
        result.setCandidateFullName(request.getCandidateFullName());
        result.setStatus(request.getStatus() != null
                ? ResultStatus.valueOf(request.getStatus())
                : ResultStatus.PENDING);
        result.setExplanation(request.getExplanation());
        result.setCreatedByAdminId(getCurrentAdminId());

        ExamResult saved = examResultRepository.save(result);

        // Aday adi ve TC no zaten etikette gectigi icin burada tekrarlanmiyor;
        // denetim satirinin ayni bilgiyi iki kere tasimasinin faydasi yok.
        ExamResultResponse response = toResponse(saved);
        response.setAuditChanges(FieldChanges.before()
                .snapshot("Durum", StatusLabels.of(saved.getStatus()))
                .snapshot("Aciklama", saved.getExplanation())
                .describe());
        return response;
    }

    /**
     * Excel ice aktarma icin toplu kayit.
     *
     * Neden ayri bir metot: {@link #create} her cagrisinda sinavi ve giris yapan
     * yoneticiyi veritabanindan yeniden okuyor, ustelik @Audited her satir icin
     * ayri bir denetim kaydi yaziyor. Tek tek cagrildiginda 2.000 satir icin
     * 8.000 sorgu demekti. Burada sinav nesnesi ve yonetici id'si disaridan
     * hazir geliyor, denetim kaydini da ice aktarma sonunda tek satirda
     * ozetliyoruz (bkz. ExcelImportService).
     *
     * Mukerrer kontrolu cagiran tarafta (bellekte) yapiliyor; veritabanindaki
     * benzersizlik kisiti yine son savunma hatti olarak duruyor.
     */
    public ExamResult createForImport(Exam exam, String candidateTcNo, String candidateFullName,
                                      String status, String explanation, UUID adminId) {
        ExamResult result = new ExamResult();
        result.setExam(exam);
        result.setCandidateTcNo(candidateTcNo);
        result.setCandidateFullName(candidateFullName);
        result.setStatus(status != null ? ResultStatus.valueOf(status) : ResultStatus.PENDING);
        result.setExplanation(explanation);
        result.setCreatedByAdminId(adminId);
        return examResultRepository.save(result);
    }

    /** Excel ice aktarmada her satirda tekrar okumamak icin bir kez cagrilir. */
    public UUID currentAdminId() {
        return getCurrentAdminId();
    }

    @Audited(action = "UPDATE", entityType = "ExamResult")
    public ExamResultResponse update(UUID id, ExamResultRequest request) {
        ExamResult result = findResultOrThrow(id);

        // Bkz. ExamService.update: eski degerler kayit degismeden once aliniyor.
        FieldChanges changes = FieldChanges.before()
                .field("Durum", StatusLabels.of(result.getStatus()))
                .field("Aday adi", result.getCandidateFullName())
                .field("Aciklama", result.getExplanation());

        if (request.getStatus() != null) {
            result.setStatus(ResultStatus.valueOf(request.getStatus()));
        }
        if (request.getCandidateFullName() != null) {
            result.setCandidateFullName(request.getCandidateFullName());
        }
        if (request.getExplanation() != null) {
            result.setExplanation(request.getExplanation());
        }

        ExamResult saved = examResultRepository.save(result);

        changes.after("Durum", StatusLabels.of(saved.getStatus()))
                .after("Aday adi", saved.getCandidateFullName())
                .after("Aciklama", saved.getExplanation());

        ExamResultResponse response = toResponse(saved);
        response.setAuditChanges(changes.describe());
        return response;
    }

    /**
     * Bkz. ExamService.delete: silinen kaydin ozeti denetim kaydina yazilabilsin
     * diye silmeden once cikariliyor ve geri donduruluyor.
     */
    @Audited(action = "DELETE", entityType = "ExamResult")
    public ExamResultResponse delete(UUID id) {
        ExamResult result = findResultOrThrow(id);

        ExamResultResponse silinen = toResponse(result);
        silinen.setAuditChanges(FieldChanges.before()
                .snapshot("Durum", StatusLabels.of(result.getStatus()))
                .snapshot("Aciklama", result.getExplanation())
                .describe());

        examResultRepository.delete(result);
        return silinen;
    }

    private Exam findExamOrThrow(UUID examId) {
        return examRepository.findById(examId)
                .orElseThrow(() -> new ResourceNotFoundException("Sınav bulunamadı: " + examId));
    }

    private ExamResult findResultOrThrow(UUID id) {
        return examResultRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sonuç bulunamadı: " + id));
    }

    private UUID getCurrentAdminId() {
        // JWT'de sadece TC no (subject) taşınıyor; gerçek admin UUID'si SecurityContext'teki
        // kullanıcı adından (TC no) UserRepository ile geri çekiliyor.
        String tcNo = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByTcNo(tcNo)
                .orElseThrow(() -> new ResourceNotFoundException("Giriş yapan admin bulunamadı: " + tcNo))
                .getId();
    }

    private ExamResultResponse toResponse(ExamResult result) {
        return new ExamResultResponse(
                result.getId(),
                result.getExam().getId(),
                result.getExam().getExamName(),
                result.getExam().getExamCode(),
                result.getExam().getExamDate(),
                result.getCandidateTcNo(),
                result.getCandidateFullName(),
                result.getStatus().name(),
                result.getExplanation(),
                result.getCreatedAt(),
                result.getUpdatedAt()
        );
    }
}
