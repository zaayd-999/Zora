
package com.zora.zora.infrastructure.ssh.service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;

import net.schmizz.sshj.SSHClient;
import net.schmizz.sshj.userauth.keyprovider.KeyProvider;

import com.zora.zora.infrastructure.ssh.connection.SSHConnection;
import com.zora.zora.infrastructure.ssh.credentials.SSHCredentials;
import com.zora.zora.infrastructure.ssh.enums.SSHHostKeyVerificationStatus;
import com.zora.zora.infrastructure.ssh.exception.SSHConnectionException;
import com.zora.zora.infrastructure.ssh.repository.SSHServerRepository;
import com.zora.zora.infrastructure.ssh.verification.SSHHostKeyVerifier;
import com.zora.zora.infrastructure.ssh.verification.SSHHostKeyVerificationResult;
import com.zora.zora.infrastructure.ssh.key.SSHKeyProviderFactory;

@Service
public class SSHConnectionService {

    private static final int CONNECT_TIMEOUT = 10_000;
    private static final int READ_TIMEOUT = 30_000;

    private final SSHCredentialService credentialService;
    private final SSHServerRepository repository;

    public SSHConnectionService(
            SSHCredentialService credentialService,
            SSHServerRepository repository) {
        this.credentialService = credentialService;
        this.repository = repository;
    }

    // ==========================================
    // Establish authenticated SSH connection
    // ==========================================

    public SSHConnection connect(
            UUID userId,
            UUID serverId) throws IOException, GeneralSecurityException {

        SSHCredentials credentials = credentialService.getCredentials(userId, serverId);

        validateTrustedFingerprint(credentials);

        SSHHostKeyVerifier verifier = new SSHHostKeyVerifier(
                credentials.hostKeyFingerprint());

        SSHClient client = new SSHClient();

        try {

            configureClient(client, verifier);

            connectToServer(
                    client,
                    verifier,
                    credentials,
                    userId);

            authenticate(client, credentials);

            SSHConnection connection = new SSHConnection(serverId, client);

            markConnected(
                    userId,
                    credentials,
                    connection.getConnectedAt());

            return connection;

        } catch (IOException | RuntimeException exception) {

            closeOnFailure(client, exception);

            throw exception;
        }
    }

    // ==========================================
    // Configure SSH client
    // ==========================================

    private void configureClient(
            SSHClient client,
            SSHHostKeyVerifier verifier) {

        client.setConnectTimeout(CONNECT_TIMEOUT);
        client.setTimeout(READ_TIMEOUT);

        client.addHostKeyVerifier(verifier);
    }

    // ==========================================
    // Connect and verify remote host
    // ==========================================

    private void connectToServer(
            SSHClient client,
            SSHHostKeyVerifier verifier,
            SSHCredentials credentials,
            UUID userId) throws IOException {

        try {

            client.connect(
                    credentials.host(),
                    credentials.port());

        } catch (IOException exception) {

            SSHHostKeyVerificationResult result = verifier.getVerificationResult();

            if (Objects.nonNull(result)
                    && result.status() == SSHHostKeyVerificationStatus.MISMATCHED) {

                SSHConnectionException failure = new SSHConnectionException(
                        "Remote SSH host key has changed",
                        exception);

                try {

                    markHostKeyChanged(userId, credentials);

                } catch (RuntimeException persistenceException) {

                    failure.addSuppressed(persistenceException);
                }

                throw failure;
            }

            throw new SSHConnectionException(
                    "Unable to establish SSH connection",
                    exception);
        }

        SSHHostKeyVerificationResult result = verifier.getVerificationResult();

        if (Objects.isNull(result) || !result.isTrusted()) {

            throw new SSHConnectionException(
                    "Remote SSH host key verification failed");
        }
    }

    // ==========================================
    // Public key authentication
    // ==========================================

    private void authenticate(
            SSHClient client,
            SSHCredentials credentials) throws IOException {

        try {

            KeyProvider keyProvider = SSHKeyProviderFactory.create(credentials);

            client.authPublickey(
                    credentials.sshUsername(),
                    keyProvider);

        } catch (IOException | GeneralSecurityException exception) {

            throw new SSHConnectionException(
                    "SSH public key authentication failed",
                    exception);
        }

        if (!client.isAuthenticated()) {

            throw new SSHConnectionException(
                    "SSH client is not authenticated");
        }
    }

    private void validateTrustedFingerprint(
            SSHCredentials credentials) throws SSHConnectionException {

        String fingerprint = credentials.hostKeyFingerprint();

        if (Objects.isNull(fingerprint)
                || fingerprint.isBlank()) {

            throw new SSHConnectionException(
                    "SSH server has no approved host key fingerprint");
        }
    }

    private void markConnected(
            UUID userId,
            SSHCredentials credentials,
            Instant connectedAt) throws SSHConnectionException {

        int affectedRows = repository.markConnected(
                credentials.serverId(),
                userId,
                credentials.hostKeyFingerprint(),
                connectedAt);

        if (affectedRows != 1) {

            throw new SSHConnectionException(
                    "Server state changed during SSH connection");
        }
    }

    private void markHostKeyChanged(
            UUID userId,
            SSHCredentials credentials) {

        int affectedRows = repository.markHostKeyChanged(
                credentials.serverId(),
                userId,
                credentials.hostKeyFingerprint(),
                Instant.now());

        if (affectedRows != 1) {

            throw new IllegalStateException(
                    "Server state changed during host key verification");
        }
    }

    private void closeOnFailure(
            SSHClient client,
            Throwable originalException) {

        try {

            client.close();

        } catch (IOException | RuntimeException closeException) {

            originalException.addSuppressed(closeException);
        }
    }
}
