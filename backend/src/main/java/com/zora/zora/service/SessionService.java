package com.zora.zora.service;

import com.zora.zora.model.User;
import com.zora.zora.model.UserSession;
import com.zora.zora.repository.UserRepository;
import com.zora.zora.repository.UserSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Optional;

@Service
@Profile("legacy-auth")
public class SessionService {

    private final UserSessionRepository sessionRepository;
    private final UserRepository userRepository;

    public SessionService(UserSessionRepository sessionRepository, UserRepository userRepository) {
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public UserSession createSession(User user, String refreshToken) {
        return createSession(user, refreshToken, null);
    }

    @Transactional
    public UserSession createSession(User user, String refreshToken, String ipAddress) {
        OffsetDateTime now = OffsetDateTime.now();
        UserSession session = new UserSession();
        // Leave the id null: Spring Data JDBC then issues an INSERT and lets the
        // database/JDBC layer generate the UUID. Pre-setting it made save() an
        // UPDATE of a row that did not exist yet.
        session.setUserId(user.getId());
        session.setRefreshTokenHash(sha256(refreshToken));
        session.setIssuedAt(now);
        session.setExpiresAt(now.plusDays(7));
        session.setIpAddress(ipAddress);
        return sessionRepository.save(session);
    }

    @Transactional
    public Optional<User> findUserForRefreshToken(String refreshToken) {
        Optional<UserSession> session = sessionRepository.findByRefreshTokenHash(sha256(refreshToken));
        if (session.isEmpty()) return Optional.empty();
        UserSession active = session.get();
        if (active.getRevokedAt() != null || active.getExpiresAt().isBefore(OffsetDateTime.now())) {
            return Optional.empty();
        }
        return userRepository.findById(active.getUserId());
    }

    @Transactional
    public Optional<UserSession> rotateRefreshToken(String refreshToken, String newRefreshToken) {
        Optional<UserSession> existing = sessionRepository.findByRefreshTokenHash(sha256(refreshToken));
        if (existing.isEmpty()) return Optional.empty();
        UserSession session = existing.get();
        if (session.getRevokedAt() != null || session.getExpiresAt().isBefore(OffsetDateTime.now())) {
            return Optional.empty();
        }
        OffsetDateTime now = OffsetDateTime.now();
        session.setRefreshTokenHash(sha256(newRefreshToken));
        session.setIssuedAt(now);
        session.setExpiresAt(now.plusDays(7));
        return Optional.of(sessionRepository.save(session));
    }

    @Transactional
    public boolean revokeRefreshToken(String refreshToken) {
        Optional<UserSession> session = sessionRepository.findByRefreshTokenHash(sha256(refreshToken));
        if (session.isEmpty()) return false;
        UserSession active = session.get();
        active.setRevokedAt(OffsetDateTime.now());
        sessionRepository.save(active);
        return true;
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
