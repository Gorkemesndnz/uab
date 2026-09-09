package com.uab.backend.security;

import com.uab.backend.crypto.TcNoProtector;
import com.uab.backend.entity.User;
import com.uab.backend.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class UserDetailsServiceImpl implements UserDetailsService{
    private final UserRepository userRepository;
    private final TcNoProtector tcNoProtector;

    public UserDetailsServiceImpl(UserRepository userRepository, TcNoProtector tcNoProtector){
        this.userRepository = userRepository;
        this.tcNoProtector = tcNoProtector;
    }

    /**
     * Kullanici, TC'nin kendisiyle degil parmak iziyle aranir; veritabaninda
     * acik TC durmuyor. Girilen TC ayni ise parmak izi de ayni olur.
     *
     * Hata mesajinda TC'nin tamami gecmiyor: bu metin log'a dusuyor ve orada
     * kimlik numarasi birakmak istemiyoruz.
     */
    @Override
    public UserDetails loadUserByUsername(String tcNo) throws UsernameNotFoundException{
        User user = userRepository.findByTcHash(tcNoProtector.searchHash(tcNo))
                .orElseThrow(() -> new UsernameNotFoundException(
                        "Kullanıcı bulunamadı: " + TcNoProtector.mask(tcNo)));

        return org.springframework.security.core.userdetails.User
                // Oturum boyunca kimlik olarak girilen TC tasiniyor (JWT konusu da bu).
                // Kayitli TC'yi cozup buraya koymuyoruz: gereksiz yere acik hale gelirdi.
                .withUsername(tcNo)
                .password(user.getPasswordHash())
                .authorities("ROLE_"+user.getRole().name())
                .disabled(!user.isActive())
                .build();
    }

}