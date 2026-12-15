package com.zora.zora.auth.service;

import com.zora.zora.auth.repository.UserRepository;
import com.zora.zora.model.RegistrationVerificationCode;
import com.zora.zora.repository.RegistrationVerificationCodeRepository;
import com.zora.zora.service.MailService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;

@Service
public class SignupVerificationService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PURPOSE = "registration";
    private static final int MAX_ATTEMPTS = 5;

    private final UserRepository users;
    private final RegistrationVerificationCodeRepository codes;
    private final JdbcAggregateTemplate jdbc;
    private final PasswordEncoder encoder;
    private final com.zora.zora.service.JwtService verificationTokens;
    private final MailService mail;

    public SignupVerificationService(UserRepository users, RegistrationVerificationCodeRepository codes,
                                     JdbcAggregateTemplate jdbc, PasswordEncoder encoder,
                                     com.zora.zora.service.JwtService verificationTokens, MailService mail) {
        this.users = users;
        this.codes = codes;
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.verificationTokens = verificationTokens;
        this.mail = mail;
    }

    @Transactional
    public boolean sendRegistrationCode(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        OffsetDateTime now = OffsetDateTime.now();
        if (codes.existsByEmailAndPurposeAndIssuedAtAfter(email, PURPOSE, now.minusSeconds(60))) {
            throw new IllegalArgumentException("Please wait before requesting another verification code.");
        }

        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        RegistrationVerificationCode entry = new RegistrationVerificationCode();
        entry.setId(UUID.randomUUID());
        entry.setEmail(email);
        entry.setCodeHash(encoder.encode(code));
        entry.setIssuedAt(now);
        entry.setExpiresAt(now.plusMinutes(10));
        entry.setPurpose(PURPOSE);
        jdbc.insert(entry);

        if (!users.existsByEmail(email)) {
            mail.sendRegistrationCode(email, code);
        }
        return true;
    }

    @Transactional(noRollbackFor = InvalidCodeException.class)
    public String verifyRegistrationCode(String rawEmail, String code) {
        String email = normalizeEmail(rawEmail);
        OffsetDateTime now = OffsetDateTime.now();
        RegistrationVerificationCode entry = codes
                .findFirstByEmailAndPurposeAndUsedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(
                        email, PURPOSE, now)
                .orElseThrow(InvalidCodeException::new);

        if (entry.getAttempts() >= MAX_ATTEMPTS) {
            throw new InvalidCodeException();
        }
        if (!encoder.matches(code, entry.getCodeHash())) {
            entry.setAttempts(entry.getAttempts() + 1);
            codes.save(entry);
            throw new InvalidCodeException();
        }

        entry.setUsedAt(now);
        codes.save(entry);
        return verificationTokens.generateRegistrationVerificationToken(email);
    }

    public void validateRegistrationToken(String email, String token) {
        try {
            Claims claims = verificationTokens.parseToken(token);
            if (!"email_verification".equals(claims.get("type", String.class))
                    || !email.equals(claims.get("email", String.class))
                    || !email.equals(claims.getSubject())) {
                throw new IllegalArgumentException("Email verification is required before registration.");
            }
        } catch (JwtException | IllegalArgumentException exception) {
            throw new IllegalArgumentException("Email verification is invalid or expired.", exception);
        }
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email is required.");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static final class InvalidCodeException extends IllegalArgumentException {
        private InvalidCodeException() {
            super("Invalid or expired verification code.");
        }
    }
}
