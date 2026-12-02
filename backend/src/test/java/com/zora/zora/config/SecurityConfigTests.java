package com.zora.zora.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityConfigTests {

    @Test
    void passwordEncoderProducesAndMatchesBCryptHashes() {
        PasswordEncoder encoder = new SecurityConfig().passwordEncoder();
        String hash = encoder.encode("password");

        assertNotEquals("password", hash);
        assertTrue(encoder.matches("password", hash));
    }
}
