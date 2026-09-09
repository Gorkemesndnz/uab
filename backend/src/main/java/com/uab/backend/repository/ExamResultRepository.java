package com.uab.backend.repository;

import com.uab.backend.entity.ExamResult;
import com.uab.backend.entity.ResultStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExamResultRepository extends JpaRepository<ExamResult, UUID> {

    Optional<ExamResult> findByExamIdAndCandidateTcHash(UUID examId, String candidateTcHash);

    /**
     * Excel ice aktarmada mukerrer kontrolu icin: ilgili sinavlara ait mevcut
     * TC no'lar tek sorguda okunur, karsilastirma bellekte yapilir. Satir basina
     * ayri "var mi" sorgusu atmanin maliyeti dosya buyudukce dogrusal artiyordu.
     */
    @Query("SELECT r.exam.id, r.candidateTcHash FROM ExamResult r WHERE r.exam.id IN :examIds")
    List<Object[]> findExamIdAndTcHashByExamIdIn(@Param("examIds") Collection<UUID> examIds);

    List<ExamResult> findByCandidateTcHash(String candidateTcHash);

    /**
     * Filtreli sonuc sorgusu. search; aday adi ve sinav adinda kismi,
     * TC'de ise TAM eslesme ile aranir. Null gecilen filtre yok sayilir.
     *
     * TC neden kismi aranamiyor: veritabaninda TC'nin kendisi degil HMAC
     * parmak izi duruyor. Parmak izi tum degerden uretildigi icin parcasi
     * aranamaz -- "555 ile baslayanlar" gibi bir sorgu matematiksel olarak
     * mumkun degil. Bu yuzden cagiran taraf, arama metni 11 haneli bir TC
     * gibi gorunuyorsa onun parmak izini searchTcHash olarak geciriyor
     * (bkz. ExamResultService).
     *
     * JOIN FETCH sart: exam iliskisi LAZY, DTO'ya cevirirken her satir icin
     * sinav adi/kodu/tarihi okunuyor. Fetch olmadan sayfa basina bir sorgu
     * yerine satir sayisi kadar ek sorgu calisirdi (N+1).
     * JOIN FETCH kullanildiginda Spring toplam sayiyi kendisi cikaramadigi icin
     * countQuery ayrica yaziliyor.
     */
    @Query(value = """
            SELECT r FROM ExamResult r
            JOIN FETCH r.exam e
            WHERE (CAST(:search AS string) IS NULL
                   OR LOWER(r.candidateFullName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(e.examName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR (:searchTcHash IS NOT NULL AND r.candidateTcHash = :searchTcHash))
              AND (:status IS NULL OR r.status = :status)
              AND (:examId IS NULL OR e.id = :examId)
            """,
            countQuery = """
            SELECT COUNT(r) FROM ExamResult r
            JOIN r.exam e
            WHERE (CAST(:search AS string) IS NULL
                   OR LOWER(r.candidateFullName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(e.examName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR (:searchTcHash IS NOT NULL AND r.candidateTcHash = :searchTcHash))
              AND (:status IS NULL OR r.status = :status)
              AND (:examId IS NULL OR e.id = :examId)
            """)
    Page<ExamResult> search(@Param("search") String search,
                            @Param("searchTcHash") String searchTcHash,
                            @Param("status") ResultStatus status,
                            @Param("examId") UUID examId,
                            Pageable pageable);
}
