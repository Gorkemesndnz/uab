package com.uab.backend.controller;

import com.uab.backend.dto.ExamResultResponse;
import com.uab.backend.service.CandidateService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Sadece giriş yapan adayın KENDİ sonuçlarını gösterir -- salt okunur.
 * TC no, URL'den değil, JWT'den (SecurityContext) okunur; böylece bir aday
 * başka bir adayın sonucunu asla göremez.
 */
@RestController
@RequestMapping("/api/candidate")
public class CandidateController {

    private final CandidateService candidateService;

    public CandidateController(CandidateService candidateService) {
        this.candidateService = candidateService;
    }

    @GetMapping("/results")
    public List<ExamResultResponse> getMyResults(Authentication authentication) {
        String tcNo = authentication.getName();
        return candidateService.getMyResults(tcNo);
    }
}
