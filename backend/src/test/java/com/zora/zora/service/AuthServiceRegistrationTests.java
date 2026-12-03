package com.zora.zora.service;

import com.zora.zora.dto.RegistrationCodeInput;
import com.zora.zora.dto.RegisterInput;
import com.zora.zora.dto.VerifyRegistrationCodeInput;
import com.zora.zora.model.RegistrationVerificationCode;
import com.zora.zora.model.User;
import com.zora.zora.repository.RegistrationVerificationCodeRepository;
import com.zora.zora.repository.UserRepository;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceRegistrationTests {

    private static final String EMAIL = "new.user@example.com";

    private UserRepository userRepository;
    private RegistrationVerificationCodeRepository codeRepository;
    private JdbcAggregateTemplate jdbcAggregateTemplate;
    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private MailService mailService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        codeRepository = mock(RegistrationVerificationCodeRepository.class);
        jdbcAggregateTemplate = mock(JdbcAggregateTemplate.class);
        passwordEncoder = mock(PasswordEncoder.class);
        jwtService = mock(JwtService.class);
        mailService = mock(MailService.class);
        authService = new AuthService(
                userRepository,
                codeRepository,
                jdbcAggregateTemplate,
                passwordEncoder,
                jwtService,
                mailService
        );
    }

    @Test
    void sendsAHashedCodeWithoutCreatingAnAccount() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(codeRepository.existsByEmailAndPurposeAndIssuedAtAfter(
                eq(EMAIL), eq(AuthService.PURPOSE_REGISTRATION), any(OffsetDateTime.class)))
                .thenReturn(false);
        when(passwordEncoder.encode(any(String.class))).thenReturn("bcrypt-code-hash");
        when(jdbcAggregateTemplate.insert(any(RegistrationVerificationCode.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertTrue(authService.sendRegistrationCode(new RegistrationCodeInput(" New.User@Example.com ")));

        var savedCode = org.mockito.ArgumentCaptor.forClass(RegistrationVerificationCode.class);
        verify(jdbcAggregateTemplate).insert(savedCode.capture());
        verify(codeRepository, never()).save(any(RegistrationVerificationCode.class));
        assertEquals(EMAIL, savedCode.getValue().getEmail());
        assertEquals("bcrypt-code-hash", savedCode.getValue().getCodeHash());
        assertEquals(AuthService.PURPOSE_REGISTRATION, savedCode.getValue().getPurpose());
        assertTrue(savedCode.getValue().getExpiresAt().isAfter(savedCode.getValue().getIssuedAt()));

        var mailedCode = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(mailService).sendRegistrationCode(eq(EMAIL), mailedCode.capture());
        assertTrue(mailedCode.getValue().matches("\\d{6}"));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void doesNotRevealWhetherAnEmailAlreadyHasAnAccount() {
        when(userRepository.existsByEmail(EMAIL)).thenReturn(true);
        when(codeRepository.existsByEmailAndPurposeAndIssuedAtAfter(
                eq(EMAIL), eq(AuthService.PURPOSE_REGISTRATION), any(OffsetDateTime.class)))
                .thenReturn(false);
        when(passwordEncoder.encode(any(String.class))).thenReturn("dummy-code-hash");
        when(codeRepository.save(any(RegistrationVerificationCode.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertTrue(authService.sendRegistrationCode(new RegistrationCodeInput(EMAIL)));
        verify(mailService, never()).sendRegistrationCode(eq(EMAIL), any(String.class));
    }

    @Test
    void rejectsWrongCodesAndPersistsAnAttemptCount() {
        RegistrationVerificationCode code = verificationCode();
        when(codeRepository.findFirstByEmailAndPurposeAndUsedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(
                eq(EMAIL),
                eq(AuthService.PURPOSE_REGISTRATION),
                any(OffsetDateTime.class)
        )).thenReturn(Optional.of(code));
        when(passwordEncoder.matches("000000", "bcrypt-code-hash")).thenReturn(false);

        assertThrows(
                IllegalArgumentException.class,
                () -> authService.verifyRegistrationCode(
                        new VerifyRegistrationCodeInput(EMAIL, "000000")
                )
        );

        assertEquals(1, code.getAttempts());
        verify(codeRepository).save(code);
        verify(jwtService, never()).generateRegistrationVerificationToken(any(String.class));
    }

    @Test
    void returnsAVerificationTokenOnlyAfterConsumingACorrectCode() {
        RegistrationVerificationCode code = verificationCode();
        when(codeRepository.findFirstByEmailAndPurposeAndUsedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(
                eq(EMAIL),
                eq(AuthService.PURPOSE_REGISTRATION),
                any(OffsetDateTime.class)
        )).thenReturn(Optional.of(code));
        when(passwordEncoder.matches("123456", "bcrypt-code-hash")).thenReturn(true);
        when(jwtService.generateRegistrationVerificationToken(EMAIL)).thenReturn("signed-email-token");

        assertEquals(
                "signed-email-token",
                authService.verifyRegistrationCode(new VerifyRegistrationCodeInput(EMAIL, "123456"))
        );
        assertNotNull(code.getUsedAt());
        verify(codeRepository).save(code);
    }

    @Test
    void refusesToCreateAnAccountWithoutAnEmailVerificationToken() {
        Claims claims = mock(Claims.class);
        when(jwtService.parseToken("not-an-email-token")).thenReturn(claims);
        when(claims.get("type", String.class)).thenReturn("access");

        assertThrows(
                IllegalArgumentException.class,
                () -> authService.register(new RegisterInput(
                        "new-user",
                        EMAIL,
                        "secure-password",
                        "not-an-email-token"
                ))
        );
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void createsTheAccountOnlyForAVerificationTokenBoundToThatEmail() {
        Claims claims = mock(Claims.class);
        when(jwtService.parseToken("verified-email-token")).thenReturn(claims);
        when(claims.get("type", String.class)).thenReturn("email_verification");
        when(claims.get("email", String.class)).thenReturn(EMAIL);
        when(claims.getSubject()).thenReturn(EMAIL);
        when(userRepository.existsByUsername("new-user")).thenReturn(false);
        when(userRepository.existsByEmail(EMAIL)).thenReturn(false);
        when(passwordEncoder.encode("secure-password")).thenReturn("password-hash");
        when(jwtService.generateAccessToken(any(User.class))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(any(User.class))).thenReturn("refresh-token");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            if (user.getId() == null) user.setId(UUID.randomUUID());
            return user;
        });

        var result = authService.register(new RegisterInput(
                "new-user",
                EMAIL,
                "secure-password",
                "verified-email-token"
        ));

        assertEquals("access-token", result.accessToken());
        assertEquals(EMAIL, result.user().email());
        assertEquals("new-user", result.user().username());
        assertNotNull(result.user().id());
        assertDoesNotThrow(() -> OffsetDateTime.parse(result.user().createdAt()));
        verify(userRepository, org.mockito.Mockito.times(2)).save(any(User.class));
    }

    private static RegistrationVerificationCode verificationCode() {
        RegistrationVerificationCode code = new RegistrationVerificationCode();
        code.setId(UUID.randomUUID());
        code.setEmail(EMAIL);
        code.setCodeHash("bcrypt-code-hash");
        code.setIssuedAt(OffsetDateTime.now().minusMinutes(1));
        code.setExpiresAt(OffsetDateTime.now().plusMinutes(9));
        code.setPurpose(AuthService.PURPOSE_REGISTRATION);
        return code;
    }
}
