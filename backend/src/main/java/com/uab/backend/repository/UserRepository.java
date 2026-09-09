package com.uab.backend.repository;

import com.uab.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User,UUID> {

    /**
     * Giris ve yetkilendirme bu sorgudan geciyor. Acik TC ile degil,
     * HMAC parmak izi ile ariyoruz -- TC artik veritabaninda acik durmuyor.
     */
    Optional<User> findByTcHash(String tcHash);

}
