package com.uab.backend.repository;

import com.uab.backend.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, String> {

    /**
     * Bir oturum zincirinin tamamini iptal eder.
     *
     * Hirsizlik tespitinde cagrilir: calinti bir token tespit edildiginde
     * tek tek degil, o oturuma ait butun token'lar birden kapatilir.
     * Saldirgan da mesru kullanici da disari atilir -- hangisinin kim
     * oldugunu ayirt edemedigimiz icin guvenli taraf bu.
     */
    @Modifying
    @Query("UPDATE RefreshToken r SET r.revokedAt = :simdi "
            + "WHERE r.familyId = :familyId AND r.revokedAt IS NULL")
    int revokeFamily(@Param("familyId") String familyId, @Param("simdi") Instant simdi);

    /** Bir kullanicinin butun oturumlarini kapatir. */
    @Modifying
    @Query("UPDATE RefreshToken r SET r.revokedAt = :simdi "
            + "WHERE r.userId = :userId AND r.revokedAt IS NULL")
    int revokeAllForUser(@Param("userId") UUID userId, @Param("simdi") Instant simdi);

    /**
     * Suresi gecmis kayitlari siler.
     *
     * Suresi dolmus token zaten reddediliyor; tabloda durmasinin tek
     * etkisi sisirmek.
     */
    @Modifying
    @Query("DELETE FROM RefreshToken r WHERE r.expiresAt < :simdi")
    int deleteExpired(@Param("simdi") Instant simdi);
}
