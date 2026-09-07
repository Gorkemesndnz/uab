package com.uab.backend;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public class PasswordHashGeneratorTest {
    @Test
    void generateHashes(){
        BCryptPasswordEncoder encoder= new BCryptPasswordEncoder();

        System.out.println("Admin hash: "+encoder.encode("111111111"));
        System.out.println("Candidate hash: "+encoder.encode("123456789"));
    }
}
