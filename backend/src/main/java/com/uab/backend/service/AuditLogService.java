package com.uab.backend.service;

import com.uab.backend.dto.AuditLogResponse;
import com.uab.backend.dto.PagedResponse;
import com.uab.backend.entity.AuditLog;
import com.uab.backend.repository.AuditLogRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Denetim kayıtlarının okunması.
 *
 * Bilinçli olarak yalnızca okuma var: audit kaydı yazma işi AuditService'in,
 * onu da @Audited/AuditAspect tetikliyor. Kayıtların sonradan değiştirilebilmesi
 * denetim izinin anlamını yok edeceği için create/update/delete metodu yok.
 */
@Service
public class AuditLogService {

    /** Tek seferde dönebilecek en fazla kayıt; çok büyük sayfa istekleri buna kırpılır. */
    private static final int MAX_PAGE_SIZE = 200;
    private static final int DEFAULT_PAGE_SIZE = 20;

    /**
     * Tarih filtresi verilmediğinde kullanılan sınırlar. Sorguya null timestamp
     * göndermek PostgreSQL'de tip hatası verdiği için, "filtre yok" durumu
     * pratikte tüm kayıtları kapsayan geniş bir aralıkla ifade ediliyor.
     */
    private static final LocalDateTime MIN_DATE = LocalDateTime.of(1970, 1, 1, 0, 0);
    private static final LocalDateTime MAX_DATE = LocalDateTime.of(9999, 12, 31, 23, 59, 59);

    /** İzin verilen sıralama alanları. Serbest bırakılırsa istemci istediği alana göre sıralayıp iç yapıyı dışarı sızdırır. */
    private static final List<String> SORTABLE_FIELDS =
            List.of("occurredAt", "actorUsername", "action", "entityType");

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public PagedResponse<AuditLogResponse> search(String actorUsername,
                                                  String action,
                                                  String entityType,
                                                  LocalDateTime from,
                                                  LocalDateTime to,
                                                  int page,
                                                  int size,
                                                  String sort,
                                                  String direction) {

        Pageable pageable = buildPageable(page, size, sort, direction);

        Page<AuditLog> result = auditLogRepository.search(
                blankToNull(actorUsername),
                blankToNull(action),
                blankToNull(entityType),
                from != null ? from : MIN_DATE,
                to != null ? to : MAX_DATE,
                pageable
        );

        return PagedResponse.from(result, this::toResponse);
    }

    private Pageable buildPageable(int page, int size, String sort, String direction) {
        int safePage = Math.max(page, 0);
        int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);

        String sortField = SORTABLE_FIELDS.contains(sort) ? sort : "occurredAt";
        Sort.Direction sortDirection = "asc".equalsIgnoreCase(direction)
                ? Sort.Direction.ASC
                : Sort.Direction.DESC;

        return PageRequest.of(safePage, safeSize, Sort.by(sortDirection, sortField));
    }

    /** Boş string gelen filtreyi "filtre yok" olarak ele alır. */
    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private AuditLogResponse toResponse(AuditLog log) {
        return new AuditLogResponse(
                log.getId(),
                log.getActorUserId(),
                log.getActorUsername(),
                log.getAction(),
                log.getEntityType(),
                log.getEntityId(),
                log.getDetail(),
                log.getOccurredAt(),
                log.getIpAddress()
        );
    }
}
