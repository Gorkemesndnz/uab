package com.uab.backend.dto;

import com.uab.backend.audit.Auditable;

import java.util.UUID;

/**
 * Bir sonuc kaydinin acik TC kimlik numarasi.
 *
 * Ayri bir DTO olmasinin sebebi: bu bilgi normal listede DONMEZ. Listede TC
 * maskeli gorunur (*********01); tamamini gormek ayri ve bilincli bir istek
 * gerektirir, o istek de denetim kaydina duser.
 *
 * Auditable'i uyguluyor ki denetim satirinda "hangi adayin TC'si goruntulendi"
 * yazsin -- yalniz UUID yazsaydi kayit pratikte okunamazdi.
 */
public class TcNoRevealResponse implements Auditable {

    private final UUID id;
    private final String candidateTcNo;
    private final String candidateFullName;

    public TcNoRevealResponse(UUID id, String candidateTcNo, String candidateFullName) {
        this.id = id;
        this.candidateTcNo = candidateTcNo;
        this.candidateFullName = candidateFullName;
    }

    public UUID getId() {
        return id;
    }

    public String getCandidateTcNo() {
        return candidateTcNo;
    }

    public String getCandidateFullName() {
        return candidateFullName;
    }

    /**
     * Denetim kaydinin kendisi TC'nin TAMAMINI tasimaz. Amac "kim, kimin
     * numarasina bakti" sorusunu cevaplamak; numaranin kendisini bir de
     * denetim tablosuna kopyalamak korumayi anlamsiz kilardi.
     */
    @Override
    public String auditLabel() {
        // Eylemin adini ("TC goruntulendi") aspect zaten basa ekliyor;
        // burada yalnizca hangi kayit oldugunu soyluyoruz.
        return candidateFullName;
    }
}
