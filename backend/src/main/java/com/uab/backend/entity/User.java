package com.uab.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {
            @Id
            @GeneratedValue(strategy = GenerationType.UUID)
            private UUID id;

            @Column(name="first_name",nullable = false, length = 100)
            private String firstName;

            @Column(name="last_name",nullable = false, length = 100)
            private String lastName;

            @Column(name="password_hash", nullable=false, length = 255)
            private String passwordHash;

            /** HMAC-SHA256(TC): aranabilir, geri cevrilemez. Girislerde bu kullanilir. */
            @Column(name="tc_hash", length=64)
            private String tcHash;

            /** AES-256-GCM(TC): gosterim gerektiginde cozulur. */
            @Column(name="tc_cipher", length=255)
            private String tcCipher;
            @Enumerated(EnumType.STRING)
            @Column(nullable=false, length = 20)
            private Role role;

            /**
             * Hesabin hangi yoldan giris yapabilecegi.
             *
             * EDEVLET olan hesaplarda sifre dogrulamasi her halukarda
             * reddedilir -- bos sifre denemesi dahil.
             */
            @Enumerated(EnumType.STRING)
            @Column(name="login_method", nullable=false, length = 20)
            private LoginMethod loginMethod = LoginMethod.PASSWORD;

            /**
             * Kayit e-devlet girisiyle kendiliginden mi acildi.
             * Denetim acisindan onemli: bir hesabin nereden geldigi sorulabilmeli.
             */
            @Column(name="created_via_edevlet", nullable=false)
            private boolean createdViaEdevlet = false;

            @Column(nullable=false)
            private boolean active=true;

            @CreationTimestamp
            @Column(name="created_at",nullable=false,updatable=false)
            private LocalDateTime createdAt;

            @UpdateTimestamp
            @Column(name="updated_at",nullable=false)
            private LocalDateTime updatedAt;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getTcHash() {
        return tcHash;
    }

    public void setTcHash(String tcHash) {
        this.tcHash = tcHash;
    }

    public String getTcCipher() {
        return tcCipher;
    }

    public void setTcCipher(String tcCipher) {
        this.tcCipher = tcCipher;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isActive() {
        return active;
    }

    public LoginMethod getLoginMethod() {
        return loginMethod;
    }

    public void setLoginMethod(LoginMethod loginMethod) {
        this.loginMethod = loginMethod;
    }

    public boolean isCreatedViaEdevlet() {
        return createdViaEdevlet;
    }

    public void setCreatedViaEdevlet(boolean createdViaEdevlet) {
        this.createdViaEdevlet = createdViaEdevlet;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
