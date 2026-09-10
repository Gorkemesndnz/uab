package com.uab.backend.repository;

import com.uab.backend.entity.RevokedToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface RevokedTokenRepository extends JpaRepository<RevokedToken, String> {

    /**
     * Suresi gecmis iptal kayitlarini siler.
     *
     * Silmek guvenli: suresi dolmus bir token bu tabloda olmasa bile JWT
     * dogrulamasindan gecemez. Temizlik olmasaydi tablo her cikista bir
     * satir daha alarak suresiz buyurdu.
     */
    @Modifying
    @Query("DELETE FROM RevokedToken r WHERE r.expiresAt < :simdi")
    int deleteExpired(@Param("simdi") Instant simdi);
}
