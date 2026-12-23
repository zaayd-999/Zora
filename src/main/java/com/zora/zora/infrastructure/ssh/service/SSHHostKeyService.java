
package com.zora.zora.infrastructure.ssh.service;

import java.io.IOException;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.zora.zora.infrastructure.ssh.enums.SSHServerStatus;
import com.zora.zora.infrastructure.ssh.enums.SSHHostKeyVerificationStatus;
import com.zora.zora.infrastructure.ssh.model.SSHServer;
import com.zora.zora.infrastructure.ssh.repository.SSHServerRepository;
import com.zora.zora.infrastructure.ssh.verification.SSHHostKeyDiscovery;
import com.zora.zora.infrastructure.ssh.verification.SSHHostKeyVerificationResult;

@Service
public class SSHHostKeyService {

    private final SSHServerRepository repository;
    private final SSHHostKeyDiscovery discovery;

    private static final String FINGERPRINT_PREFIX = "SHA256:";

    public SSHHostKeyService(SSHServerRepository repository) {
        this.repository = repository;
        this.discovery = new SSHHostKeyDiscovery();
    }

    public SSHHostKeyVerificationResult discoverHostKey(
            UUID userId,
            UUID serverId) throws IOException {

        SSHServer server = findOwnedServer(userId, serverId);

        validateServerStatus(server.status());

        return discoverAndCompare(server);
    }

    public SSHHostKeyVerificationResult approveHostKey(
            UUID userId,
            UUID serverId,
            String expectedFingerprint) throws IOException {

        validateFingerprint(expectedFingerprint);

        SSHServer server = findOwnedServer(userId, serverId);

        if (server.status() != SSHServerStatus.PENDING_SETUP) {
            throw new IllegalStateException(
                    "Only pending servers can approve an initial host key");
        }

        if (Objects.nonNull(server.hostKeyFingerprint())) {
            throw new IllegalStateException(
                    "Server already has a trusted host key fingerprint");
        }

        SSHHostKeyVerificationResult discovered = discovery.discover(server.host(), server.port());

        String actualFingerprint = discovered.actualFingerprint();

        if (!expectedFingerprint.equals(actualFingerprint)) {
            return new SSHHostKeyVerificationResult(
                    SSHHostKeyVerificationStatus.MISMATCHED,
                    expectedFingerprint,
                    actualFingerprint);
        }

        int affectedRows = repository.approveHostKey(
                server.id(),
                server.userId(),
                expectedFingerprint,
                Instant.now());

        if (affectedRows != 1) {
            throw new IllegalStateException(
                    "Server state changed during host key approval");
        }

        return new SSHHostKeyVerificationResult(
                SSHHostKeyVerificationStatus.MATCHED,
                expectedFingerprint,
                actualFingerprint);
    }

    public SSHHostKeyVerificationResult verifyHostKey(
            UUID userId,
            UUID serverId) throws IOException {

        SSHServer server = findOwnedServer(userId, serverId);

        validateServerStatus(server.status());

        SSHHostKeyVerificationResult result = discoverAndCompare(server);

        if (result.status() == SSHHostKeyVerificationStatus.MISMATCHED) {

            int affectedRows = repository.markHostKeyChanged(
                    server.id(),
                    server.userId(),
                    server.hostKeyFingerprint(),
                    Instant.now());

            if (affectedRows != 1) {
                throw new IllegalStateException(
                        "Server state changed during host key verification");
            }
        }

        return result;
    }

    private SSHHostKeyVerificationResult discoverAndCompare(
            SSHServer server) throws IOException {

        String expectedFingerprint = server.hostKeyFingerprint();

        if (Objects.nonNull(expectedFingerprint)) {
            validateFingerprint(expectedFingerprint);
        }

        if (server.status() == SSHServerStatus.VERIFIED
                && Objects.isNull(expectedFingerprint)) {

            throw new IllegalStateException(
                    "Verified server has no trusted host key fingerprint");
        }

        SSHHostKeyVerificationResult discovered = discovery.discover(server.host(), server.port());

        String actualFingerprint = discovered.actualFingerprint();

        if (Objects.isNull(expectedFingerprint)) {

            return new SSHHostKeyVerificationResult(
                    SSHHostKeyVerificationStatus.NOT_TRUSTED,
                    null,
                    actualFingerprint);
        }

        SSHHostKeyVerificationStatus status = expectedFingerprint.equals(actualFingerprint)
                ? SSHHostKeyVerificationStatus.MATCHED
                : SSHHostKeyVerificationStatus.MISMATCHED;

        return new SSHHostKeyVerificationResult(
                status,
                expectedFingerprint,
                actualFingerprint);
    }

    private SSHServer findOwnedServer(
            UUID userId,
            UUID serverId) {

        if (Objects.isNull(userId)) {
            throw new IllegalArgumentException(
                    "User ID must not be null");
        }

        if (Objects.isNull(serverId)) {
            throw new IllegalArgumentException(
                    "Server ID must not be null");
        }

        return repository.findByIdAndUserId(serverId, userId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "SSH server not found or access denied"));
    }

    private void validateServerStatus(SSHServerStatus status) {

        if (status != SSHServerStatus.PENDING_SETUP
                && status != SSHServerStatus.VERIFIED) {

            throw new IllegalStateException(
                    "Server status does not allow host key verification");
        }
    }

    private void validateFingerprint(String fingerprint) {

        if (Objects.isNull(fingerprint)
                || fingerprint.isBlank()) {

            throw new IllegalArgumentException(
                    "Fingerprint must not be null or blank");
        }

        if (!fingerprint.startsWith(FINGERPRINT_PREFIX)) {

            throw new IllegalArgumentException(
                    "Fingerprint must use SHA-256 format");
        }

        String encoded = fingerprint.substring(
                FINGERPRINT_PREFIX.length());

        if (encoded.length() != 43) {

            throw new IllegalArgumentException(
                    "Invalid SHA-256 fingerprint length");
        }

        byte[] decoded;

        try {

            decoded = Base64.getDecoder().decode(encoded);

        } catch (IllegalArgumentException exception) {

            throw new IllegalArgumentException(
                    "Invalid fingerprint Base64 encoding",
                    exception);
        }

        if (decoded.length != 32) {

            throw new IllegalArgumentException(
                    "SHA-256 fingerprint must contain 32 bytes");
        }

        String canonical = Base64.getEncoder()
                .withoutPadding()
                .encodeToString(decoded);

        if (!canonical.equals(encoded)) {

            throw new IllegalArgumentException(
                    "Fingerprint must use canonical Base64 encoding");
        }
    }
}