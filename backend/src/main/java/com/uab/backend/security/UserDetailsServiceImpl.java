package com.uab.backend.security;

import com.uab.backend.entity.User;
import com.uab.backend.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class UserDetailsServiceImpl implements UserDetailsService{
    private final UserRepository userRepository;

    public UserDetailsServiceImpl(UserRepository userRepository){
        this.userRepository = userRepository;
    }
    @Override
    public UserDetails loadUserByUsername(String tcNo) throws UsernameNotFoundException{
        User user=userRepository.findByTcNo(tcNo).orElseThrow(() ->new UsernameNotFoundException("Kullanıcı bulunamadı:"+tcNo));

        return org.springframework.security.core.userdetails.User
                .withUsername(user.getTcNo())
                .password(user.getPasswordHash())
                .authorities("ROLE_"+user.getRole().name())
                .disabled(!user.isActive())
                .build();
    }

}