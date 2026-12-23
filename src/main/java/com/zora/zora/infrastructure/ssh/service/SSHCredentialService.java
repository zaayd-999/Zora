package com.zora.zora.infrastructure.ssh.service;

import java.security.GeneralSecurityException;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.zora.zora.infrastructure.ssh.credentials.SSHCredentials;
import com.zora.zora.infrastructure.ssh.encryption.EncryptedSSHKey;
import com.zora.zora.infrastructure.ssh.encryption.SSHKeyEncryption;
import com.zora.zora.infrastructure.ssh.encryption.context.SSHKeyEncryptionContext;
import com.zora.zora.infrastructure.ssh.encryption.enums.EncryptionAlgorithm;
import com.zora.zora.infrastructure.ssh.encryption.strategy.SSHKeyEncryptionProvider;
import com.zora.zora.infrastructure.ssh.enums.SSHServerStatus;
import com.zora.zora.infrastructure.ssh.model.SSHServer;
import com.zora.zora.infrastructure.ssh.repository.SSHServerRepository;

@Service
public class SSHCredentialService {
    private final SSHServerRepository repository;
    private final SSHKeyEncryption keyEncryption;
    private static final EncryptionAlgorithm ALGORITHM = EncryptionAlgorithm.AES_256_GCM;

    public SSHCredentialService(SSHServerRepository repository) {
        this.repository = repository;
        this.keyEncryption = SSHKeyEncryptionProvider.getInstance().getStrategy(SSHCredentialService.ALGORITHM);
    }

    public SSHCredentials getCredentials(UUID userId,UUID serverId) throws GeneralSecurityException {
        validateUserId(userId);
        validateServerId(serverId);

        SSHServer server = repository.findByIdAndUserId(serverId,userId).
            orElseThrow(() -> new IllegalArgumentException("SSH server not found or access denied"));

        validateServerStatus(server.status());
        validateHostKeyFingerprint(server);

        EncryptedSSHKey sshKey = new EncryptedSSHKey(server.privateKeyEncrypted(), server.encryptionKeyVersion());

        SSHKeyEncryptionContext context = new SSHKeyEncryptionContext(server.userId(), server.id());

        String privateKey = keyEncryption.decrypt(sshKey, context);

        return  new SSHCredentials(
            server.id(),
            server.host(),
            server.port(),
            server.sshUsername(),
            server.publicKey(),
            privateKey,
            server.keyAlgorithm(),
            server.hostKeyFingerprint()
        );
    }

    private void validateUserId(UUID userId) throws IllegalArgumentException {
        if(Objects.isNull(userId)) throw new IllegalArgumentException("User id must not be null");
    }

    private void validateServerId(UUID serverId) throws IllegalArgumentException {
        if(Objects.isNull(serverId)) throw new IllegalArgumentException("Server id must not be null");
    }

    private void validateServerStatus(SSHServerStatus status) throws IllegalStateException {
        if(status != SSHServerStatus.PENDING_SETUP && status != SSHServerStatus.VERIFIED) {
            throw new IllegalStateException("Server status does not allow credential retrieval");
        }
    }

    private void validateHostKeyFingerprint(SSHServer server) throws IllegalStateException {
        String fingerprint = server.hostKeyFingerprint();

        if(Objects.nonNull(fingerprint) && fingerprint.isBlank()) {
            throw new IllegalStateException(
                "Host key fingerprint must not be blank"
            );
        }

        if(server.status() == SSHServerStatus.VERIFIED && Objects.isNull(fingerprint)) {
            throw new IllegalStateException("Verified server must have a trusted host key fingerprint");
        }
    }
}
