package com.uab.backend.service;

import com.uab.backend.dto.ExamResultResponse;
import com.uab.backend.entity.ExamResult;
import com.uab.backend.repository.ExamResultRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CandidateService {

    private final ExamResultRepository examResultRepository;

    public CandidateService(ExamResultRepository examResultRepository) {
        this.examResultRepository = examResultRepository;
    }

    public List<ExamResultResponse> getMyResults(String tcNo) {
        return examResultRepository.findByCandidateTcNo(tcNo).stream()
                .map(this::toResponse)
                .toList();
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
