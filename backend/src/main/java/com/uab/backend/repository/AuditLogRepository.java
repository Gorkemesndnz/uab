package com.uab.backend.repository;

import com.uab.backend.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    /**
     * Filtreli denetim kaydi sorgusu. Metin filtreleri null gecilebilir;
     * null olan filtre yok sayilir (":x IS NULL OR ..." kalibi).
     *
     * Tarih araligi bunun disinda: PostgreSQL null bir timestamp parametresinin
     * tipini cikaramadigi icin ("cannot cast type bytea to timestamp") servis
     * katmani filtre verilmediginde cok genis alt/ust sinir gonderiyor.
     * Boylece sorgu her zaman gercek bir tarihle calisir.
     */
    @Query("""
            SELECT a FROM AuditLog a
            WHERE (CAST(:actorUsername AS string) IS NULL
                   OR LOWER(a.actorUsername) LIKE LOWER(CONCAT('%', CAST(:actorUsername AS string), '%')))
              AND (CAST(:action AS string) IS NULL OR a.action = CAST(:action AS string))
              AND (CAST(:entityType AS string) IS NULL OR a.entityType = CAST(:entityType AS string))
              AND a.occurredAt >= :from
              AND a.occurredAt <= :to
            """)
    Page<AuditLog> search(@Param("actorUsername") String actorUsername,
                          @Param("action") String action,
                          @Param("entityType") String entityType,
                          @Param("from") LocalDateTime from,
                          @Param("to") LocalDateTime to,
                          Pageable pageable);
}
