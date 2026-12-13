package com.zora.zora.auth.repository;

import com.zora.zora.auth.model.UserSession;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.UUID;
import java.util.List;
import java.util.Optional;

@Repository 
public interface UserSessionRepository extends CrudRepository<UserSession, UUID> {
    
    Optional<UserSession> findByIdAndRevokedAtIsNull(UUID sessionId);
    List<UserSession> findAllByDeviceIdAndRevokedAtIsNull(UUID deviceId);

    @Modifying
    @Query("""
            UPDATE user_sessions SET revoked_at = :now
            WHERE user_id = :userId AND device_id = :deviceId
              AND revoked_at IS NULL
            """)
    void revokeSessionsForUserAndDevice(UUID userId, UUID deviceId, Instant now);

    @Modifying
    @Query("UPDATE user_sessions SET revoked_at = :now WHERE id = :sessionId AND revoked_at IS NULL")
    boolean revokeSession(UUID sessionId, Instant now);

    @Modifying
    @Query("UPDATE user_sessions SET revoked_at = :now WHERE user_id = :userId AND revoked_at IS NULL")
    void revokeSessionsForUser(UUID userId, Instant now);
}
