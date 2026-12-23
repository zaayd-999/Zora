package com.zora.zora.infrastructure.ssh.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.zora.zora.infrastructure.ssh.model.SSHServer;

@Repository
public interface SSHServerRepository extends CrudRepository<SSHServer, UUID> {
        @Modifying
        @Query("""
                        UPDATE public.servers_ssh
                        SET host_key_fingerprint = :fingerprint,
                                updated_at = :updatedAt
                        WHERE id = :serverId
                        AND user_id = :userId
                        AND status = 'pending_setup'
                        AND host_key_fingerprint IS NULL
                        """)
        int approveHostKey(
                        @Param("serverId") UUID serverId,
                        @Param("userId") UUID userId,
                        @Param("fingerprint") String fingerprint,
                        @Param("updatedAt") Instant updatedAt);

        @Modifying
        @Query("""
                        UPDATE public.servers_ssh
                        SET status = 'host_key_changed',
                                updated_at = :updatedAt
                        WHERE id = :serverId
                        AND user_id = :userId
                        AND status IN ('verified', 'pending_setup')
                        AND host_key_fingerprint = :expectedFingerprint
                        """)
        int markHostKeyChanged(
                        @Param("serverId") UUID serverId,
                        @Param("userId") UUID userId,
                        @Param("expectedFingerprint") String expectedFingerprint,
                        @Param("updatedAt") Instant updatedAt);

        @Modifying
        @Query("""
                        UPDATE public.servers_ssh
                        SET status = 'verified',
                            verified_at = COALESCE(verified_at, :connectedAt),
                            last_connected_at = :connectedAt,
                            updated_at = :connectedAt
                        WHERE id = :serverId
                          AND user_id = :userId
                          AND status IN ('pending_setup', 'verified')
                          AND host_key_fingerprint = :expectedFingerprint
                        """)
        int markConnected(
                        @Param("serverId") UUID serverId,
                        @Param("userId") UUID userId,
                        @Param("expectedFingerprint") String expectedFingerprint,
                        @Param("connectedAt") Instant connectedAt);

        Optional<SSHServer> findByIdAndUserId(
                        UUID id,
                        UUID userId);

        List<SSHServer> findAllByUserId(UUID userId);

        boolean existsByUserIdAndHostAndPortAndSshUsername(
                        UUID userId,
                        String host,
                        int port,
                        String sshUsername);

        boolean existsByIdAndUserId(
                        UUID id,
                        UUID userId);
}