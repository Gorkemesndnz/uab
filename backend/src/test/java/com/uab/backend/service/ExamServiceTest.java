package com.uab.backend.service;

import com.uab.backend.dto.ExamRequest;
import com.uab.backend.dto.ExamResponse;
import com.uab.backend.entity.Exam;
import com.uab.backend.entity.ExamStatus;
import com.uab.backend.exception.DuplicateResourceException;
import com.uab.backend.exception.ResourceNotFoundException;
import com.uab.backend.repository.ExamRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * ExamService birim testleri -- gerçek veritabanına dokunmadan,
 * ExamRepository sahte (mock) yapılarak sadece servis mantığı test edilir.
 */
@ExtendWith(MockitoExtension.class)
class ExamServiceTest {

    @Mock
    private ExamRepository examRepository;

    @InjectMocks
    private ExamService examService;

    private Exam existingExam;

    @BeforeEach
    void setUp() {
        existingExam = new Exam();
        existingExam.setId(UUID.randomUUID());
        existingExam.setExamName("KPSS 2026");
        existingExam.setExamCode("KPSS-2026-A");
        existingExam.setExamDate(LocalDate.of(2026, 7, 15));
        existingExam.setStatus(ExamStatus.ACTIVE);
    }

    @Test
    void create_savesExam_whenExamCodeIsUnique() {
        ExamRequest request = new ExamRequest();
        request.setExamName("YDS 2026");
        request.setExamCode("YDS-2026-B");
        request.setExamDate(LocalDate.of(2026, 8, 1));
        request.setStatus("ACTIVE");

        when(examRepository.findByExamCode("YDS-2026-B")).thenReturn(Optional.empty());
        when(examRepository.save(any(Exam.class))).thenAnswer(invocation -> {
            Exam saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        ExamResponse response = examService.create(request);

        assertThat(response.getExamCode()).isEqualTo("YDS-2026-B");
        assertThat(response.getExamName()).isEqualTo("YDS 2026");
        verify(examRepository).save(any(Exam.class));
    }

    @Test
    void create_throwsDuplicateResourceException_whenExamCodeAlreadyExists() {
        ExamRequest request = new ExamRequest();
        request.setExamCode("KPSS-2026-A");
        request.setExamName("KPSS 2026 Tekrar");
        request.setExamDate(LocalDate.of(2026, 7, 15));

        when(examRepository.findByExamCode("KPSS-2026-A")).thenReturn(Optional.of(existingExam));

        assertThatThrownBy(() -> examService.create(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("KPSS-2026-A");

        verify(examRepository, never()).save(any());
    }

    @Test
    void getById_throwsResourceNotFoundException_whenExamDoesNotExist() {
        UUID missingId = UUID.randomUUID();
        when(examRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> examService.getById(missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(missingId.toString());
    }

    @Test
    void getById_returnsExam_whenExamExists() {
        when(examRepository.findById(existingExam.getId())).thenReturn(Optional.of(existingExam));

        ExamResponse response = examService.getById(existingExam.getId());

        assertThat(response.getId()).isEqualTo(existingExam.getId());
        assertThat(response.getExamCode()).isEqualTo("KPSS-2026-A");
    }

    @Test
    void delete_removesExam_whenExamExists() {
        when(examRepository.findById(existingExam.getId())).thenReturn(Optional.of(existingExam));

        examService.delete(existingExam.getId());

        verify(examRepository).delete(existingExam);
    }

    @Test
    void update_throwsDuplicateResourceException_whenNewCodeBelongsToAnotherExam() {
        Exam otherExam = new Exam();
        otherExam.setId(UUID.randomUUID());
        otherExam.setExamCode("YDS-2026-B");

        ExamRequest request = new ExamRequest();
        request.setExamName("KPSS 2026 Güncel");
        request.setExamCode("YDS-2026-B");
        request.setExamDate(LocalDate.of(2026, 7, 15));

        when(examRepository.findById(existingExam.getId())).thenReturn(Optional.of(existingExam));
        when(examRepository.findByExamCode("YDS-2026-B")).thenReturn(Optional.of(otherExam));

        assertThatThrownBy(() -> examService.update(existingExam.getId(), request))
                .isInstanceOf(DuplicateResourceException.class);

        verify(examRepository, never()).save(any());
    }

    /** Denetim kaydi icin: degisen alanlar "eskisi -> yenisi" seklinde yazilmali. */
    @Test
    void update_recordsChangedFieldsForAudit() {
        ExamRequest request = new ExamRequest();
        request.setExamName("KPSS 2026 Ek Yerlestirme");
        request.setExamCode("KPSS-2026-A");
        request.setExamDate(LocalDate.of(2026, 7, 15));
        request.setStatus("PASSIVE");

        when(examRepository.findById(existingExam.getId())).thenReturn(Optional.of(existingExam));
        when(examRepository.findByExamCode("KPSS-2026-A")).thenReturn(Optional.of(existingExam));
        when(examRepository.save(any(Exam.class))).thenAnswer(i -> i.getArgument(0));

        ExamResponse response = examService.update(existingExam.getId(), request);

        assertThat(response.auditChanges())
                .isEqualTo("Sinav adi: KPSS 2026 -> KPSS 2026 Ek Yerlestirme | Durum: Aktif -> Pasif");
    }

    /** Olusturmada kaydin dogdugu haldeki alanlar denetim kaydina yazilmali. */
    @Test
    void create_recordsInitialFieldsForAudit() {
        ExamRequest request = new ExamRequest();
        request.setExamName("YDS 2026");
        request.setExamCode("YDS-2026-B");
        request.setExamDate(LocalDate.of(2026, 8, 1));
        request.setStatus("ACTIVE");

        when(examRepository.findByExamCode("YDS-2026-B")).thenReturn(Optional.empty());
        when(examRepository.save(any(Exam.class))).thenAnswer(i -> i.getArgument(0));

        ExamResponse response = examService.create(request);

        // Sinav adi ve kodu denetim etiketinde zaten gectigi icin burada tekrarlanmaz.
        assertThat(response.auditChanges())
                .isEqualTo("Sinav tarihi: 2026-08-01 | Durum: Aktif");
    }
}
