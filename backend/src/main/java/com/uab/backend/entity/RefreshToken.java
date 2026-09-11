package com.uab.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Uzun omurlu yenileme token'inin kaydi.
 *
 * TOKEN'IN KENDISI BURADA DURMAZ, yalnizca SHA-256 ozeti. Sifreler gibi
 * dusunun: veritabanini ele geciren biri buradaki degerlerle dogrudan
 * oturum acabilseydi, tabloyu calmak herkesin oturumunu calmak olurdu.
 *
 * ROTASYON: her yenilemede yeni bir token uretilir, eskisi kullanilmis
 * isaretlenir. Ayni oturumun butun token'lari ayni {@code familyId}
 * degerini tasir; boylece hirsizlik tespitinde zincirin tamami kapatilir.
 */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "family_id", nullable = false, length = 64)
    private String familyId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Yenileme yapildiginda doldurulur; ikinci kullanim hirsizlik isaretidir. */
    @Column(name = "used_at")
    private Instant usedAt;

    /** Cikis ya da hirsizlik tespitinde doldurulur. */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected RefreshToken() {
        // JPA icin.
    }

    public RefreshToken(String tokenHash, UUID userId, String familyId,
                        Instant expiresAt, Instant createdAt) {
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.familyId = familyId;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    /**
     * Token su anda kullanilabilir mi?
     *
     * Uc kosulun hepsi saglanmali. Tek tek bakmak yerine burada
     * toplanmasinin sebebi: cagiran her yerin ucunu birden hatirlamasi
     * gerekmesin -- biri unutulursa acik olusur.
     */
    public boolean kullanilabilir(Instant simdi) {
        return revokedAt == null
                && usedAt == null
                && expiresAt.isAfter(simdi);
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getFamilyId() {
        return familyId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    public void setUsedAt(Instant usedAt) {
        this.usedAt = usedAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Instant revokedAt) {
        this.revokedAt = revokedAt;
    }

    /**
     * toString'de token ozeti GECMEZ.
     *
     * Ozet geri cevrilemez, ama yine de bir oturumu isaret eden bir
     * tanimlayici. Log'a dusmesinin hicbir faydasi yok; aliskanligi
     * dogru kurmak icin bastan kapatiyoruz.
     */
    @Override
    public String toString() {
        return "RefreshToken[userId=" + userId + ", familyId=" + familyId
                + ", expiresAt=" + expiresAt + "]";
    }
}
