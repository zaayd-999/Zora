package com.zora.zora.auth.service;

import com.zora.zora.auth.dto.CreatedSession;
import com.zora.zora.auth.model.Device;
import com.zora.zora.auth.model.UserSession;
import com.zora.zora.auth.repository.UserSessionRepository;
import com.zora.zora.auth.security.SecurityUtilityService;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;



import java.time.Instant;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Service
public class UserSessionService {

    public static final Duration SESSION_LIFETIME = Duration.ofDays(21);

    private final UserSessionRepository userSessionRepository;
    private final DeviceService deviceService;
    private final JdbcAggregateTemplate jdbcAggregateTemplate;

    public UserSessionService(UserSessionRepository userSessionRepository, DeviceService deviceService,
                              JdbcAggregateTemplate jdbcAggregateTemplate) {
        this.userSessionRepository = userSessionRepository;
        this.deviceService = deviceService;
        this.jdbcAggregateTemplate = jdbcAggregateTemplate;
    }

    public boolean isSessionActive(UUID sessionId, UUID deviceId, String refreshToken) {
        return findActiveSession(sessionId, deviceId, refreshToken).isPresent();
    }

    public Optional<UUID> findActiveUserId(UUID sessionId, UUID deviceId, String refreshToken) {
        return findActiveSession(sessionId, deviceId, refreshToken).map(UserSession::getUserId);
    }

    private Optional<UserSession> findActiveSession(UUID sessionId, UUID deviceId, String refreshToken) {
        if (sessionId == null || deviceId == null || refreshToken == null || refreshToken.isBlank()) {
            return Optional.empty();
        }
        return userSessionRepository.findByIdAndRevokedAtIsNull(sessionId)
                .filter(session -> deviceId.equals(session.getDeviceId()))
                .filter(session -> session.getExpiresAt() == null || session.getExpiresAt().isAfter(Instant.now()))
                .filter(session -> SecurityUtilityService.verifyHash(refreshToken, session.getRefreshToken()));
    }

    @Transactional
    public boolean revokeSession(UUID sessionId, UUID deviceId, String refreshToken) {
        return isSessionActive(sessionId, deviceId, refreshToken)
                && userSessionRepository.revokeSession(sessionId, Instant.now());
    }

    @Transactional
    public void revokeSessionsForUser(UUID userId, Instant now) {
        userSessionRepository.revokeSessionsForUser(userId, now);
    }

    @Transactional
    public CreatedSession createSession(UUID userId, UUID deviceId) {
        Device device = deviceService.findOrCreateDevice(deviceId);
        Instant now = Instant.now();
        userSessionRepository.revokeSessionsForUserAndDevice(userId, device.getId(), now);

        String refreshToken = SecurityUtilityService.generateRefreshToken();
        UserSession session = new UserSession();

        session.setId(UUID.randomUUID());
        session.setUserId(userId);
        session.setDeviceId(device.getId());

        session.setRefreshToken(SecurityUtilityService.hash(refreshToken, true));

        session.setIssuedAt(now);
        session.setExpiresAt(now.plus(SESSION_LIFETIME));

        session = jdbcAggregateTemplate.insert(session);

        return new CreatedSession(session.getId(), session.getDeviceId(), refreshToken);
    }


}
