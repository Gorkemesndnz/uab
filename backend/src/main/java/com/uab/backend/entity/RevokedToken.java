package com.uab.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Cikis yapilmis (iptal edilmis) bir oturum token'inin kaydi.
 *
 * Burada token'in KENDISI degil, yalnizca icine gomulu rastgele oturum
 * kimligi (jti) durur. Token bir kimlik bilgisidir; kopyasini veritabaninda
 * tutmak, calinabilecek seyin bir ornegini daha uretmek olurdu. jti ise
 * sizsa bile imzali token olmadan hicbir ise yaramaz.
 */
@Entity
@Table(name = "revoked_tokens")
public class RevokedToken {

    @Id
    @Column(name = "jti", nullable = false, length = 64)
    private String jti;

    /**
     * Token'in kendi son kullanma ani.
     *
     * Kaydin ne zamana kadar tutulacagini belirler: bu andan sonra token
     * zaten imza dogrulamasinda reddedilir, listede durmasinin anlami kalmaz.
     */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at", nullable = false)
    private Instant revokedAt;

    protected RevokedToken() {
        // JPA icin.
    }

    public RevokedToken(String jti, Instant expiresAt, Instant revokedAt) {
        this.jti = jti;
        this.expiresAt = expiresAt;
        this.revokedAt = revokedAt;
    }

    public String getJti() {
        return jti;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
