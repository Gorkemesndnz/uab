package com.uab.backend.service;

import com.uab.backend.audit.Audited;
import com.uab.backend.crypto.TcNoProtector;
import com.uab.backend.audit.FieldChanges;
import com.uab.backend.audit.StatusLabels;
import com.uab.backend.dto.ExamResultRequest;
import com.uab.backend.dto.ExamResultResponse;
import com.uab.backend.dto.TcNoRevealResponse;
import com.uab.backend.entity.Exam;
import com.uab.backend.entity.ExamResult;
import com.uab.backend.entity.ResultStatus;
import com.uab.backend.exception.DuplicateResourceException;
import com.uab.backend.exception.ResourceNotFoundException;
import com.uab.backend.repository.ExamRepository;
import com.uab.backend.repository.ExamResultRepository;
import com.uab.backend.dto.PagedResponse;
import com.uab.backend.repository.UserRepository;
import com.uab.backend.security.RateLimitService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ExamResultService {

    private final ExamResultRepository examResultRepository;
    private final ExamRepository examRepository;
    private final UserRepository userRepository;
    private final TcNoProtector tcNoProtector;
    private final RateLimitService rateLimitService;

    public ExamResultService(ExamResultRepository examResultRepository, ExamRepository examRepository,
                              UserRepository userRepository, TcNoProtector tcNoProtector,
                              RateLimitService rateLimitService,
                              @Value("${app.security.rate-limit.tc-reveal-per-minute:60}") int tcAcmaLimiti) {
        this.examResultRepository = examResultRepository;
        this.examRepository = examRepository;
        this.userRepository = userRepository;
        this.tcNoProtector = tcNoProtector;
        this.rateLimitService = rateLimitService;
        this.tcAcmaLimiti = tcAcmaLimiti;
    }

    /**
     * TC acma ucunun dakikalik siniri.
     *
     * NEDEN 60: panelde yonetici bir kaydin TC'sini gormek icin tek tek
     * tikliyor. Dakikada 60 tiklama, gercek bir insanin elle yapabileceginin
     * cok uzerinde -- yani normal kullanimi hic engellemiyor. Buna karsilik
     * calinmis bir oturumla butun veritabanini bosaltmak isteyen bir
     * script'i saatler suren bir ise cevirir; o sure icinde denetim
     * kaydindaki VIEW_TC yigilmasi fark edilebilir hale gelir.
     */
    private final int tcAcmaLimiti;
    private static final Duration TC_ACMA_PENCERESI = Duration.ofMinutes(1);

    private static final int MAX_PAGE_SIZE = 200;
    private static final int DEFAULT_PAGE_SIZE = 20;

    private static final List<String> SORTABLE_FIELDS =
            List.of("createdAt", "candidateFullName", "status");

    /**
     * Filtreli ve sayfali sonuc listesi.
     *
     * Arama metni aday adi ve sinav adinda kismi olarak aranir. TC icin
     * kismi arama mumkun degil: veritabaninda TC'nin kendisi degil HMAC
     * parmak izi duruyor ve parmak izinin parcasi aranamaz. Bu yuzden
     * arama metni 11 haneli bir sayiysa onu TC kabul edip parmak izini
     * hesapliyoruz ve tam eslesme ariyoruz.
     */
    public PagedResponse<ExamResultResponse> search(String search, String status, UUID examId,
                                                    int page, int size, String sort, String direction) {

        ResultStatus statusFilter = parseStatus(status);
        Pageable pageable = buildPageable(page, size, sort, direction);

        String searchText = blankToNull(search);
        Page<ExamResult> result = examResultRepository.search(
                searchText, tcSearchHash(searchText), statusFilter, examId, pageable);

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
        return examResultRepository.findByCandidateTcHash(tcNoProtector.searchHash(tcNo)).stream()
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

        String tcHash = tcNoProtector.searchHash(request.getCandidateTcNo());

        examResultRepository.findByExamIdAndCandidateTcHash(request.getExamId(), tcHash)
                .ifPresent(existing -> {
                    // Mesajda TC'nin tamami gecmiyor: hata metinleri log'a ve
                    // ekrana dusuyor, kisisel veriyi oralara tasimayalim.
                    throw new DuplicateResourceException(
                            "Bu sınav için bu TC no'ya ait sonuç zaten kayıtlı: "
                                    + TcNoProtector.mask(request.getCandidateTcNo()));
                });

        ExamResult result = new ExamResult();
        result.setExam(exam);
        result.setCandidateTcHash(tcHash);
        result.setCandidateTcCipher(tcNoProtector.encrypt(request.getCandidateTcNo()));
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
        result.setCandidateTcHash(tcNoProtector.searchHash(candidateTcNo));
        result.setCandidateTcCipher(tcNoProtector.encrypt(candidateTcNo));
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
        return userRepository.findByTcHash(tcNoProtector.searchHash(tcNo))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Giriş yapan admin bulunamadı: " + TcNoProtector.mask(tcNo)))
                .getId();
    }

    /**
     * Bir kaydin acik TC kimlik numarasini dondurur.
     *
     * Ayri bir uc olmasinin sebebi: TC listede maskeli gorunuyor. Tamamini
     * gormek bilincli bir istek olmali ve iz birakmali. @Audited sayesinde
     * bu cagri denetim kaydina duser: kim, ne zaman, hangi adayin numarasina
     * bakti sorusu sonradan cevaplanabilir.
     */
    @Audited(action = "VIEW_TC", entityType = "ExamResult")
    public TcNoRevealResponse revealTcNo(UUID id) {
        /*
         * Hiz siniri kaydi OKUMADAN once uygulaniyor.
         *
         * Sirasi onemli: sonra uygulansaydi sinira takilan cagri da
         * veritabanini okumus olurdu, yani sinirin durdurmasi gereken
         * yuku yine de uretirdi. Ayrica var olmayan bir id ile yapilan
         * cagrilar sayilmadan gecerdi -- saldirgan rastgele id deneyerek
         * sayaci bosa harcatabilirdi.
         */
        rateLimitService.kontrolEt(
                anahtar("tc-acma", mevcutKullanici()),
                tcAcmaLimiti,
                TC_ACMA_PENCERESI,
                "Çok fazla TC kimlik numarası görüntüleme isteği yapıldı. "
                        + "Lütfen bir dakika sonra tekrar deneyin.");

        ExamResult result = examResultRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sonuç bulunamadı: " + id));

        return new TcNoRevealResponse(
                result.getId(),
                tcNoProtector.decrypt(result.getCandidateTcCipher()),
                result.getCandidateFullName());
    }

    /**
     * Hiz sinirinin anahtari: cagriyi yapan yonetici.
     *
     * NEDEN IP DEGIL: buradaki tehdit "disaridan gelen yabanci" degil,
     * ELE GECMIS ya da kotuye kullanilan bir yonetici oturumu. Ayni
     * kurumda calisan yoneticiler tek bir dis IP'nin arkasindan
     * gorunebilir; IP'ye gore sinirlasaydik birinin yogun calismasi
     * digerlerini de kilitlerdi. Kullanici adi (TC) ise cagriyi yapani
     * dogru sekilde ayirir.
     */
    /**
     * Uc adi + kullanici birlestirir; kullanici yoksa NULL dondurur.
     *
     * Duz metin birlestirme ("tc-acma:" + kullanici) burada YANLIS olurdu:
     * kullanici null oldugunda anahtar "tc-acma:null" METNINE donusurdu --
     * yani null degil, gecerli bir anahtar. RateLimitService'in null
     * korumasi devreye girmez, ve kimligi cikarilamayan butun cagrilar
     * TEK ORTAK kovaya duserdi. Uclar kimlik dogrulamali oldugu icin bu
     * pratikte olusmaz, ama sessizce yanlis davranan bir kod birakmanin
     * anlami yok.
     */
    private static String anahtar(String uc, String kullanici) {
        return kullanici == null ? null : uc + ":" + kullanici;
    }

    private String mevcutKullanici() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : auth.getName();
    }

    /**
     * Arama metni 11 haneli bir sayiysa TC kabul edilip parmak izi uretilir;
     * degilse null doner ve sorgu TC kosulunu hic uygulamaz.
     */
    private String tcSearchHash(String search) {
        if (search == null || search.length() != 11 || !search.chars().allMatch(Character::isDigit)) {
            return null;
        }
        return tcNoProtector.searchHash(search);
    }

    private ExamResultResponse toResponse(ExamResult result) {
        return new ExamResultResponse(
                result.getId(),
                result.getExam().getId(),
                result.getExam().getExamName(),
                result.getExam().getExamCode(),
                result.getExam().getExamDate(),
                // Listede TC maskeli gorunur (*********01). Tamamini gormek
                // ayri bir uc uzerinden ve denetim kaydiyla yapiliyor.
                TcNoProtector.mask(tcNoProtector.decrypt(result.getCandidateTcCipher())),
                result.getCandidateFullName(),
                result.getStatus().name(),
                result.getExplanation(),
                result.getCreatedAt(),
                result.getUpdatedAt()
        );
    }
}
