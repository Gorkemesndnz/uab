package com.uab.backend.repository;

import com.uab.backend.entity.Exam;
import com.uab.backend.entity.ExamStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExamRepository extends JpaRepository<Exam, UUID> {

    Optional<Exam> findByExamCode(String examCode);

    /**
     * Excel ice aktarmada kullanilir: dosyadaki tum sinav kodlari tek sorguda
     * cekilir. Satir basina ayri sorgu atmak 20 bin satirlik dosyada 20 bin
     * gidis-donus demekti.
     */
    List<Exam> findByExamCodeIn(Collection<String> examCodes);

    /**
     * Filtreli sinav sorgusu. search sinav adi ve kodunda birlikte aranir,
     * status verilmezse tum durumlar doner. Null gecilen filtre yok sayilir.
     */
    @Query("""
            SELECT e FROM Exam e
            WHERE (CAST(:search AS string) IS NULL
                   OR LOWER(e.examName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(e.examCode) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))
              AND (:status IS NULL OR e.status = :status)
            """)
    Page<Exam> search(@Param("search") String search,
                      @Param("status") ExamStatus status,
                      Pageable pageable);
}
