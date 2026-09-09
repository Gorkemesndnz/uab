package com.uab.backend.service;

import com.uab.backend.crypto.TcNoProtector;
import com.uab.backend.dto.ExamResultResponse;
import com.uab.backend.entity.ExamResult;
import com.uab.backend.repository.ExamResultRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CandidateService {

    private final ExamResultRepository examResultRepository;
    private final TcNoProtector tcNoProtector;

    public CandidateService(ExamResultRepository examResultRepository, TcNoProtector tcNoProtector) {
        this.examResultRepository = examResultRepository;
        this.tcNoProtector = tcNoProtector;
    }

    /**
     * Aday kendi sonuclarini listeler. Kayitlar TC'nin kendisiyle degil
     * parmak iziyle bulunuyor; veritabaninda acik TC durmuyor.
     */
    public List<ExamResultResponse> getMyResults(String tcNo) {
        return examResultRepository.findByCandidateTcHash(tcNoProtector.searchHash(tcNo)).stream()
                .map(result -> toResponse(result, tcNo))
                .toList();
    }

    /**
     * Aday zaten kendi TC'siyle giris yapmis durumda, dolayisiyla kendi
     * numarasini gormesinde sakinca yok. Sifreli sutunu cozmek yerine
     * oturumdaki degeri kullaniyoruz: gereksiz cozme islemi yapmiyoruz.
     */
    private ExamResultResponse toResponse(ExamResult result, String tcNo) {
        return new ExamResultResponse(
                result.getId(),
                result.getExam().getId(),
                result.getExam().getExamName(),
                result.getExam().getExamCode(),
                result.getExam().getExamDate(),
                tcNo,
                result.getCandidateFullName(),
                result.getStatus().name(),
                result.getExplanation(),
                result.getCreatedAt(),
                result.getUpdatedAt()
        );
    }
}
