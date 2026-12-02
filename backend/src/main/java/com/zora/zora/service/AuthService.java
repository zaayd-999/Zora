package com.zora.zora.service;

import com.zora.zora.dto.AuthPayload;
import com.zora.zora.dto.AuthUser;
import com.zora.zora.dto.LoginInput;
import com.zora.zora.dto.RegistrationCodeInput;
import com.zora.zora.dto.RegisterInput;
import com.zora.zora.dto.VerifyRegistrationCodeInput;
import com.zora.zora.model.RegistrationVerificationCode;
import com.zora.zora.model.User;
import com.zora.zora.repository.RegistrationVerificationCodeRepository;
import com.zora.zora.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int MAX_VERIFICATION_ATTEMPTS = 5;

    private final UserRepository userRepository;
    private final RegistrationVerificationCodeRepository verificationCodeRepository;
    private final JdbcAggregateTemplate jdbcAggregateTemplate;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final MailService mailService;

    public AuthService(
            UserRepository userRepository,
            RegistrationVerificationCodeRepository verificationCodeRepository,
            JdbcAggregateTemplate jdbcAggregateTemplate,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            MailService mailService
    ) {
        this.userRepository = userRepository;
        this.verificationCodeRepository = verificationCodeRepository;
        this.jdbcAggregateTemplate = jdbcAggregateTemplate;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.mailService = mailService;
    }

    @Transactional
    public boolean sendRegistrationCode(RegistrationCodeInput input) {
        String email = normalizeEmail(input.email());
        boolean accountExists = userRepository.existsByEmail(email);

        OffsetDateTime now = OffsetDateTime.now();
        if (verificationCodeRepository.existsByEmailAndIssuedAtAfter(email, now.minusSeconds(60))) {
            throw new IllegalArgumentException("Please wait before requesting another verification code.");
        }

        String code = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000));
        RegistrationVerificationCode verificationCode = new RegistrationVerificationCode();
        verificationCode.setId(UUID.randomUUID());
        verificationCode.setEmail(email);
        verificationCode.setCodeHash(passwordEncoder.encode(code));
        verificationCode.setIssuedAt(now);
        verificationCode.setExpiresAt(now.plusMinutes(10));
        jdbcAggregateTemplate.insert(verificationCode);

        if (!accountExists) mailService.sendRegistrationCode(email, code);
        return true;
    }

    @Transactional(noRollbackFor = InvalidRegistrationCodeException.class)
    public String verifyRegistrationCode(VerifyRegistrationCodeInput input) {
        String email = normalizeEmail(input.email());
        OffsetDateTime now = OffsetDateTime.now();
        RegistrationVerificationCode verificationCode = verificationCodeRepository
                .findFirstByEmailAndUsedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(email, now)
                .orElseThrow(InvalidRegistrationCodeException::new);

        if (verificationCode.getAttempts() >= MAX_VERIFICATION_ATTEMPTS) {
            throw new InvalidRegistrationCodeException();
        }
        if (!passwordEncoder.matches(input.code(), verificationCode.getCodeHash())) {
            verificationCode.setAttempts(verificationCode.getAttempts() + 1);
            verificationCodeRepository.save(verificationCode);
            throw new InvalidRegistrationCodeException();
        }

        verificationCode.setUsedAt(now);
        verificationCodeRepository.save(verificationCode);
        return jwtService.generateRegistrationVerificationToken(email);
    }

    @Transactional
    public AuthPayload register(RegisterInput input) {
        String username = input.username().trim();
        String email = normalizeEmail(input.email());

        validateRegistrationToken(email, input.verificationToken());

        if(userRepository.existsByUsername(username)) {
            throw new IllegalArgumentException("Username is already in use");
        }

        if((userRepository.existsByEmail(email))) {
            throw new IllegalArgumentException("Email is already in use");
        }

        OffsetDateTime now = OffsetDateTime.now();
        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(input.password()));
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        user = userRepository.save(user);

        return issueTokens(user);
    }

    private void validateRegistrationToken(String email, String token) {
        try {
            Claims claims = jwtService.parseToken(token);
            if (!"email_verification".equals(claims.get("type", String.class))
                    || !email.equals(claims.get("email", String.class))
                    || !email.equals(claims.getSubject())) {
                throw new IllegalArgumentException("Email verification is required before registration.");
            }
        } catch (JwtException | IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "Email verification is invalid or expired. Request a new code.",
                    exception
            );
        }
    }

    public AuthPayload login(LoginInput input) {
        String identifier = input.usernameOrEmail().trim();

        User user = userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmail(normalizeEmail(identifier)))
                .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));

        if(!passwordEncoder.matches(input.password(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid credentials");
        }

        return issueTokens(user);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private AuthPayload issueTokens(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = jwtService.generateRefreshToken(user);

        user.setRefreshTokenHash(sha256(refreshToken));
        user.setUpdatedAt(OffsetDateTime.now());
        User authenticatedUser = userRepository.save(user);

        return new AuthPayload(
                accessToken,
                refreshToken,
                new AuthUser(
                        authenticatedUser.getId().toString(),
                        authenticatedUser.getUsername(),
                        authenticatedUser.getEmail(),
                        authenticatedUser.getCreatedAt().toString()
                )
        );
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static class InvalidRegistrationCodeException extends IllegalArgumentException {
        private InvalidRegistrationCodeException() {
            super("The verification code is invalid, expired, or has already been used.");
        }
    }
}
