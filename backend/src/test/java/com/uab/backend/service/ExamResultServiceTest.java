package com.uab.backend.service;

import com.uab.backend.crypto.TcNoProtector;
import com.uab.backend.dto.ExamResultRequest;
import com.uab.backend.dto.ExamResultResponse;
import com.uab.backend.entity.Exam;
import com.uab.backend.entity.ExamResult;
import com.uab.backend.entity.ResultStatus;
import com.uab.backend.entity.Role;
import com.uab.backend.entity.User;
import com.uab.backend.exception.DuplicateResourceException;
import com.uab.backend.exception.ResourceNotFoundException;
import com.uab.backend.repository.ExamRepository;
import com.uab.backend.repository.ExamResultRepository;
import com.uab.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * ExamResultService birim testleri. Servis, giriş yapan admin'in TC no'sunu
 * SecurityContextHolder'dan okuduğu için, admin gerektiren testlerde
 * SecurityContextHolder önce elle dolduruluyor (gerçek bir HTTP isteği yok).
 *
 * TcNoProtector bilinçli olarak mock DEĞİL, gerçek nesne: TC artık parmak
 * izine çevrilerek aranıyor ve şifrelenerek saklanıyor. Mock'lasaydık
 * "aranan parmak izi ile kaydedilen parmak izi aynı mı" sorusu testin
 * dışında kalırdı -- oysa aramanın çalışması tam olarak buna bağlı.
 */
@ExtendWith(MockitoExtension.class)
class ExamResultServiceTest {

    @Mock
    private ExamResultRepository examResultRepository;

    @Mock
    private ExamRepository examRepository;

    @Mock
    private UserRepository userRepository;

    // Testte sabit anahtar: parmak izleri tekrarlanabilir olsun.
    private final TcNoProtector tcNoProtector = new TcNoProtector(
            Base64.getEncoder().encodeToString("test-tc-arama-anahtari-32-bayt!!".getBytes()),
            Base64.getEncoder().encodeToString("test-tc-sifreleme-anahtari-32b!!".getBytes()));

    private ExamResultService examResultService;

    private Exam exam;
    private User admin;

    @BeforeEach
    void setUp() {
        // Hiz siniri bu testin konusu degil; gercek servis verilip esik
        // cok yuksek tutuluyor ki buradaki cagrilar sinira takilmasin.
        // Sinirin kendisi RateLimitServiceTest ve
        // RateLimitIntegrationTest'te sinaniyor.
        examResultService = new ExamResultService(
                examResultRepository, examRepository, userRepository, tcNoProtector,
                new com.uab.backend.security.RateLimitService(), 1_000_000);

        exam = new Exam();
        exam.setId(UUID.randomUUID());
        exam.setExamName("ALES 2026");
        exam.setExamCode("ALES-2026-C");
        exam.setExamDate(LocalDate.of(2026, 5, 10));

        admin = new User();
        admin.setId(UUID.randomUUID());
        admin.setTcHash(tcNoProtector.searchHash("11111111111"));
        admin.setRole(Role.ADMIN);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("11111111111", null, List.of()));
    }

    @Test
    void create_savesResult_whenNoDuplicateExists() {
        ExamResultRequest request = new ExamResultRequest();
        request.setExamId(exam.getId());
        request.setCandidateTcNo("12345678901");
        request.setCandidateFullName("Aday Bir");
        request.setStatus("APPROVED");

        when(examRepository.findById(exam.getId())).thenReturn(Optional.of(exam));
        when(examResultRepository.findByExamIdAndCandidateTcHash(
                exam.getId(), tcNoProtector.searchHash("12345678901")))
                .thenReturn(Optional.empty());
        when(userRepository.findByTcHash(tcNoProtector.searchHash("11111111111")))
                .thenReturn(Optional.of(admin));
        when(examResultRepository.save(any(ExamResult.class))).thenAnswer(invocation -> {
            ExamResult saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        ExamResultResponse response = examResultService.create(request);

        // TC listede maskeli döner; tamamını görmek ayrı bir uç ve denetim kaydı işi.
        assertThat(response.getCandidateTcNo()).isEqualTo("*********01");
        assertThat(response.getStatus()).isEqualTo("APPROVED");
        verify(examResultRepository).save(any(ExamResult.class));
    }

    @Test
    void create_throwsDuplicateResourceException_whenSameExamAndTcNoAlreadyExists() {
        ExamResultRequest request = new ExamResultRequest();
        request.setExamId(exam.getId());
        request.setCandidateTcNo("12345678901");
        request.setCandidateFullName("Aday Bir");

        ExamResult existing = new ExamResult();
        existing.setId(UUID.randomUUID());

        when(examRepository.findById(exam.getId())).thenReturn(Optional.of(exam));
        when(examResultRepository.findByExamIdAndCandidateTcHash(
                exam.getId(), tcNoProtector.searchHash("12345678901")))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> examResultService.create(request))
                .isInstanceOf(DuplicateResourceException.class)
                // Hata metni log'a ve ekrana düşüyor; TC'nin tamamı geçmemeli.
                .hasMessageContaining("*********01")
                .hasMessageNotContaining("12345678901");

        verify(examResultRepository, never()).save(any());
    }

    @Test
    void create_throwsResourceNotFoundException_whenExamDoesNotExist() {
        UUID missingExamId = UUID.randomUUID();
        ExamResultRequest request = new ExamResultRequest();
        request.setExamId(missingExamId);
        request.setCandidateTcNo("12345678901");
        request.setCandidateFullName("Aday Bir");

        when(examRepository.findById(missingExamId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> examResultService.create(request))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(examResultRepository, never()).save(any());
    }

    @Test
    void getById_throwsResourceNotFoundException_whenResultDoesNotExist() {
        UUID missingId = UUID.randomUUID();
        when(examResultRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> examResultService.getById(missingId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void update_onlyChangesProvidedFields() {
        ExamResult existing = new ExamResult();
        existing.setId(UUID.randomUUID());
        existing.setExam(exam);
        existing.setCandidateTcCipher(tcNoProtector.encrypt("12345678901"));
        existing.setCandidateFullName("Eski İsim");
        existing.setStatus(ResultStatus.PENDING);

        ExamResultRequest request = new ExamResultRequest();
        request.setStatus("APPROVED");
        // candidateFullName ve explanation gönderilmiyor -- değişmemeli

        when(examResultRepository.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(examResultRepository.save(any(ExamResult.class))).thenAnswer(inv -> inv.getArgument(0));

        ExamResultResponse response = examResultService.update(existing.getId(), request);

        assertThat(response.getStatus()).isEqualTo("APPROVED");
        assertThat(response.getCandidateFullName()).isEqualTo("Eski İsim");
    }

    /**
     * Denetim kaydi icin: sadece gercekten degisen alan yazilmali.
     * Ayni aday adi tekrar gonderildiginde o alan detayda gorunmemeli.
     */
    @Test
    void update_recordsOnlyChangedFieldsForAudit() {
        ExamResult existing = new ExamResult();
        existing.setId(UUID.randomUUID());
        existing.setExam(exam);
        existing.setCandidateTcCipher(tcNoProtector.encrypt("12345678901"));
        existing.setCandidateFullName("Aday Bir");
        existing.setStatus(ResultStatus.PENDING);

        ExamResultRequest request = new ExamResultRequest();
        request.setStatus("APPROVED");
        request.setCandidateFullName("Aday Bir");

        when(examResultRepository.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(examResultRepository.save(any(ExamResult.class))).thenAnswer(i -> i.getArgument(0));

        ExamResultResponse response = examResultService.update(existing.getId(), request);

        assertThat(response.auditChanges()).isEqualTo("Durum: Beklemede -> Basarili");
    }

    /** Hicbir alan degismediyse denetim kaydi bos degisiklik metni tasimali. */
    @Test
    void update_recordsNoChanges_whenNothingActuallyChanged() {
        ExamResult existing = new ExamResult();
        existing.setId(UUID.randomUUID());
        existing.setExam(exam);
        existing.setCandidateTcCipher(tcNoProtector.encrypt("12345678901"));
        existing.setCandidateFullName("Aday Bir");
        existing.setStatus(ResultStatus.PENDING);

        ExamResultRequest request = new ExamResultRequest();
        request.setStatus("PENDING");
        request.setCandidateFullName("Aday Bir");

        when(examResultRepository.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(examResultRepository.save(any(ExamResult.class))).thenAnswer(i -> i.getArgument(0));

        ExamResultResponse response = examResultService.update(existing.getId(), request);

        assertThat(response.auditChanges()).isEmpty();
    }

    /** Silinen kaydin son hali denetim kaydina yazilmali; kayit artik geri getirilemez. */
    @Test
    void delete_recordsFinalStateForAudit() {
        ExamResult existing = new ExamResult();
        existing.setId(UUID.randomUUID());
        existing.setExam(exam);
        existing.setCandidateTcCipher(tcNoProtector.encrypt("12345678901"));
        existing.setCandidateFullName("Aday Bir");
        existing.setStatus(ResultStatus.REJECTED);

        when(examResultRepository.findById(existing.getId())).thenReturn(Optional.of(existing));

        ExamResultResponse silinen = examResultService.delete(existing.getId());

        assertThat(silinen.auditChanges()).contains("Durum: Basarisiz");
    }
}
