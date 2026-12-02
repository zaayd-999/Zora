package com.zora.zora.service;

import com.zora.zora.dto.AuthPayload;
import com.zora.zora.dto.LoginInput;
import com.zora.zora.model.User;
import com.zora.zora.repository.RegistrationVerificationCodeRepository;
import com.zora.zora.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AuthServiceLoginTests {

    private static final String USERNAME = "zaayd_kaiche";
    private static final String EMAIL = "zaaydkaiche@gmail.com";
    private static final String PASSWORD = "correct horse battery staple";

    /**
     * Public Spring Security test vector: a BCrypt $2a$ hash of the string "password".
     * It is generated outside this application and proves that externally created
     * (for example Supabase/pgcrypto) $2a$ hashes are accepted by the configured encoder.
     */
    private static final String EXTERNAL_BCRYPT_2A_HASH =
            "$2a$10$dXJ3SW6G7P50lGmMkkmwe.20cQQubK3.HZWzG3YB1tlRy.fqvM/BG";

    private UserRepository userRepository;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        jwtService = mock(JwtService.class);
        authService = new AuthService(
                userRepository,
                mock(RegistrationVerificationCodeRepository.class),
                mock(JdbcAggregateTemplate.class),
                new BCryptPasswordEncoder(),
                jwtService,
                mock(MailService.class)
        );
    }

    @Test
    void logsInByUsernameAndAcceptsASupabaseStyle2aHash() {
        BCryptPasswordEncoder supabaseStyleEncoder =
                new BCryptPasswordEncoder(BCryptPasswordEncoder.BCryptVersion.$2A, 10);
        String hash = supabaseStyleEncoder.encode(PASSWORD);
        assertTrue(hash.startsWith("$2a$"));

        User user = user(hash);
        when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(user));
        stubTokenIssue(user, "access-token", "refresh-token");

        AuthPayload payload = authService.login(new LoginInput("  " + USERNAME + "  ", PASSWORD));

        assertEquals("access-token", payload.accessToken());
        assertEquals("refresh-token", payload.refreshToken());
        assertEquals(USERNAME, payload.user().username());
        assertEquals(EMAIL, payload.user().email());
        assertNotNull(user.getRefreshTokenHash());
        assertEquals(64, user.getRefreshTokenHash().length());
        assertNotEquals("refresh-token", user.getRefreshTokenHash());
        verify(userRepository).findByUsername(USERNAME);
        verify(userRepository, never()).findByEmail(any(String.class));
        verify(userRepository).save(user);
    }

    @Test
    void acceptsAnExternallyGeneratedBcrypt2aHash() {
        User user = user(EXTERNAL_BCRYPT_2A_HASH);
        when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(user));
        stubTokenIssue(user, "access-token", "refresh-token");

        AuthPayload payload = authService.login(new LoginInput(USERNAME, "password"));

        assertEquals("access-token", payload.accessToken());
        assertEquals(USERNAME, payload.user().username());
    }

    @Test
    void logsInByEmailCaseInsensitively() {
        User user = user(new BCryptPasswordEncoder().encode(PASSWORD));
        when(userRepository.findByUsername("ZAAYDKAICHE@GMAIL.COM")).thenReturn(Optional.empty());
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        stubTokenIssue(user, "access-token", "refresh-token");

        AuthPayload payload = authService.login(new LoginInput(" ZAAYDKAICHE@GMAIL.COM ", PASSWORD));

        assertEquals(EMAIL, payload.user().email());
        verify(userRepository).findByUsername("ZAAYDKAICHE@GMAIL.COM");
        verify(userRepository).findByEmail(EMAIL);
    }

    @Test
    void returnsTheSameGenericErrorForWrongPasswordAndUnknownAccount() {
        User user = user(new BCryptPasswordEncoder().encode(PASSWORD));
        when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(user));
        when(userRepository.findByUsername("missing-user")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("missing-user")).thenReturn(Optional.empty());

        IllegalArgumentException wrongPassword = assertThrows(
                IllegalArgumentException.class,
                () -> authService.login(new LoginInput(USERNAME, "not-the-password"))
        );
        IllegalArgumentException unknownAccount = assertThrows(
                IllegalArgumentException.class,
                () -> authService.login(new LoginInput("missing-user", PASSWORD))
        );

        assertEquals("Invalid credentials", wrongPassword.getMessage());
        assertEquals(wrongPassword.getMessage(), unknownAccount.getMessage());
        verifyNoInteractions(jwtService);
        verify(userRepository, never()).save(any(User.class));
    }

    private void stubTokenIssue(User user, String accessToken, String refreshToken) {
        when(jwtService.generateAccessToken(user)).thenReturn(accessToken);
        when(jwtService.generateRefreshToken(user)).thenReturn(refreshToken);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static User user(String passwordHash) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername(USERNAME);
        user.setEmail(EMAIL);
        user.setPasswordHash(passwordHash);
        user.setCreatedAt(OffsetDateTime.now().minusDays(1));
        user.setUpdatedAt(OffsetDateTime.now().minusDays(1));
        return user;
    }
}
