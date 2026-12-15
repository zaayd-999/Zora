package com.zora.zora.service;

import com.zora.zora.dto.AuthPayload;
import com.zora.zora.dto.AuthUser;
import com.zora.zora.dto.LoginInput;
import com.zora.zora.dto.RegistrationCodeInput;
import com.zora.zora.dto.RegisterInput;
import com.zora.zora.dto.VerifyRegistrationCodeInput;
import com.zora.zora.dto.RequestPasswordResetInput;
import com.zora.zora.dto.ResetPasswordInput;
import com.zora.zora.exception.UnauthenticatedException;
import com.zora.zora.model.RegistrationVerificationCode;
import com.zora.zora.model.User;
import com.zora.zora.repository.RegistrationVerificationCodeRepository;
import com.zora.zora.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.HexFormat;
import java.util.UUID;

@Service
@Profile("legacy-auth")
public class AuthService {

    public static final String PURPOSE_REGISTRATION = "registration";
    public static final String PURPOSE_PASSWORD_RECOVERY = "password_recovery";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int MAX_VERIFICATION_ATTEMPTS = 5;

    private final UserRepository userRepository;
    private final RegistrationVerificationCodeRepository verificationCodeRepository;
    private final JdbcAggregateTemplate jdbcAggregateTemplate;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final MailService mailService;
    private final SessionService sessionService;

    public AuthService(
            UserRepository userRepository,
            RegistrationVerificationCodeRepository verificationCodeRepository,
            JdbcAggregateTemplate jdbcAggregateTemplate,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            MailService mailService
    ) {
        this(userRepository, verificationCodeRepository, jdbcAggregateTemplate, passwordEncoder,
                jwtService, mailService, null);
    }

    @Autowired
    public AuthService(
            UserRepository userRepository,
            RegistrationVerificationCodeRepository verificationCodeRepository,
            JdbcAggregateTemplate jdbcAggregateTemplate,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            MailService mailService,
            SessionService sessionService
    ) {
        this.userRepository = userRepository;
        this.verificationCodeRepository = verificationCodeRepository;
        this.jdbcAggregateTemplate = jdbcAggregateTemplate;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.mailService = mailService;
        this.sessionService = sessionService;
    }

    @Transactional
    public boolean sendRegistrationCode(RegistrationCodeInput input) {
        String email = normalizeEmail(input.email());
        boolean accountExists = userRepository.existsByEmail(email);

        OffsetDateTime now = OffsetDateTime.now();
        if (verificationCodeRepository.existsByEmailAndPurposeAndIssuedAtAfter(
                email, PURPOSE_REGISTRATION, now.minusSeconds(60))) {
            throw new IllegalArgumentException("Please wait before requesting another verification code.");
        }

        String code = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000));
        RegistrationVerificationCode verificationCode = new RegistrationVerificationCode();
        verificationCode.setId(UUID.randomUUID());
        verificationCode.setEmail(email);
        verificationCode.setCodeHash(passwordEncoder.encode(code));
        verificationCode.setIssuedAt(now);
        verificationCode.setExpiresAt(now.plusMinutes(10));
        verificationCode.setPurpose(PURPOSE_REGISTRATION);
        jdbcAggregateTemplate.insert(verificationCode);

        if (!accountExists) mailService.sendRegistrationCode(email, code);
        return true;
    }

    @Transactional(noRollbackFor = InvalidRegistrationCodeException.class)
    public String verifyRegistrationCode(VerifyRegistrationCodeInput input) {
        String email = normalizeEmail(input.email());
        OffsetDateTime now = OffsetDateTime.now();
        RegistrationVerificationCode verificationCode = verificationCodeRepository
                .findFirstByEmailAndPurposeAndUsedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(
                        email, PURPOSE_REGISTRATION, now)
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
        return registerInternal(input, null);
    }

    @Transactional
    public AuthPayload register(RegisterInput input, String ipAddress) {
        return registerInternal(input, ipAddress);
    }

    private AuthPayload registerInternal(RegisterInput input, String ipAddress) {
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
        user.setRole("viewer");
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        user = userRepository.save(user);

        return issueTokens(user, ipAddress);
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

    @Transactional
    public AuthPayload login(LoginInput input) {
        return loginInternal(input, null);
    }

    @Transactional
    public AuthPayload login(LoginInput input, String ipAddress) {
        return loginInternal(input, ipAddress);
    }

    private AuthPayload loginInternal(LoginInput input, String ipAddress) {
        String identifier = input.usernameOrEmail().trim();

        User user = userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmail(normalizeEmail(identifier)))
                .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));

        if(!passwordEncoder.matches(input.password(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid credentials");
        }

        return issueTokens(user, ipAddress);
    }

    @Transactional
    public boolean requestPasswordReset(RequestPasswordResetInput input) {
        String email = normalizeEmail(input.email());
        OffsetDateTime now = OffsetDateTime.now();
        if (userRepository.existsByEmail(email)) {
            String code = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000));
            RegistrationVerificationCode verificationCode = new RegistrationVerificationCode();
            verificationCode.setId(UUID.randomUUID());
            verificationCode.setEmail(email);
            verificationCode.setCodeHash(passwordEncoder.encode(code));
            verificationCode.setIssuedAt(now);
            verificationCode.setExpiresAt(now.plusMinutes(15));
            verificationCode.setPurpose(PURPOSE_PASSWORD_RECOVERY);
            jdbcAggregateTemplate.insert(verificationCode);
            mailService.sendRecoveryCode(email, code);
        }
        return true;
    }

    @Transactional
    public AuthPayload resetPassword(ResetPasswordInput input) {
        return resetPasswordInternal(input, null);
    }

    @Transactional
    public AuthPayload resetPassword(ResetPasswordInput input, String ipAddress) {
        return resetPasswordInternal(input, ipAddress);
    }

    private AuthPayload resetPasswordInternal(ResetPasswordInput input, String ipAddress) {
        String identifier = input.usernameOrEmail().trim();
        User user = userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmail(normalizeEmail(identifier)))
                .orElseThrow(() -> new IllegalArgumentException("Invalid password reset request"));
        OffsetDateTime now = OffsetDateTime.now();
        RegistrationVerificationCode verificationCode = verificationCodeRepository
                .findFirstByEmailAndPurposeAndUsedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(
                        user.getEmail(), PURPOSE_PASSWORD_RECOVERY, now)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired recovery code"));
        if (!passwordEncoder.matches(input.code(), verificationCode.getCodeHash())) {
            throw new IllegalArgumentException("Invalid or expired recovery code");
        }
        verificationCode.setUsedAt(now);
        verificationCodeRepository.save(verificationCode);
        user.setPasswordHash(passwordEncoder.encode(input.password()));
        user.setUpdatedAt(now);
        user = userRepository.save(user);
        return issueTokens(user, ipAddress);
    }

    @Transactional
    public AuthPayload refreshToken(String refreshToken) {
        try {
            Claims claims = jwtService.parseToken(refreshToken);
            if (!"refresh".equals(claims.get("type", String.class))) {
                throw new IllegalArgumentException("A valid refresh token is required");
            }
            UUID userId = UUID.fromString(claims.getSubject());
            if (sessionService == null) {
                throw new IllegalStateException("Session service is not available");
            }
            User user = sessionService.findUserForRefreshToken(refreshToken)
                    .filter(candidate -> candidate.getId().equals(userId))
                    .orElseThrow(() -> new IllegalArgumentException("A valid refresh token is required"));
            String accessToken = jwtService.generateAccessToken(user);
            String newRefreshToken = jwtService.generateRefreshToken(user);
            if (sessionService.rotateRefreshToken(refreshToken, newRefreshToken).isEmpty()) {
                throw new IllegalArgumentException("A valid refresh token is required");
            }
            return authPayload(accessToken, newRefreshToken, user);
        } catch (JwtException | IllegalArgumentException exception) {
            throw new IllegalArgumentException("A valid refresh token is required", exception);
        }
    }

    @Transactional
    public boolean logout(String refreshToken) {
        return sessionService != null && sessionService.revokeRefreshToken(refreshToken);
    }

    public AuthUser me(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(UnauthenticatedException::new);
        return toAuthUser(user);
    }

    public AuthUser me(String accessToken) {
        try {
            Claims claims = jwtService.parseToken(accessToken);
            if (!"access".equals(claims.get("type", String.class))) {
                throw new IllegalArgumentException("A valid access token is required");
            }
            return me(UUID.fromString(claims.getSubject()));
        } catch (JwtException | IllegalArgumentException exception) {
            throw new IllegalArgumentException("A valid access token is required", exception);
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private AuthPayload issueTokens(User user, String ipAddress) {
        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = jwtService.generateRefreshToken(user);
        user.setUpdatedAt(OffsetDateTime.now());
        if (sessionService != null) {
            sessionService.createSession(user, refreshToken, ipAddress);
        } else {
            userRepository.save(user);
        }
        return authPayload(accessToken, refreshToken, user);
    }

    private AuthPayload authPayload(String accessToken, String refreshToken, User user) {
        return new AuthPayload(accessToken, refreshToken, toAuthUser(user));
    }

    private AuthUser toAuthUser(User user) {
        return new AuthUser(
                user.getId().toString(),
                user.getUsername(),
                user.getEmail(),
                user.getCreatedAt().toString(),
                user.getRole() == null ? "viewer" : user.getRole()
        );
    }

    private static class InvalidRegistrationCodeException extends IllegalArgumentException {
        private InvalidRegistrationCodeException() {
            super("The verification code is invalid, expired, or has already been used.");
        }
    }
}
