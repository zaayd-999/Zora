package com.zora.zora.infrastructure.ssh.service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.stereotype.Service;

import jakarta.validation.Validator;
import jakarta.validation.ConstraintViolationException;

import com.zora.zora.common.api.ApiResponse;
import com.zora.zora.common.api.ApiResponseInfo;

import com.zora.zora.infrastructure.ssh.dto.SSHServerResponse;
import com.zora.zora.infrastructure.ssh.dto.SSHServerRegistrationRequest;
import com.zora.zora.infrastructure.ssh.enums.SSHServerStatus;
import com.zora.zora.infrastructure.ssh.mapper.SSHServerMapper;
import com.zora.zora.infrastructure.ssh.model.SSHServer;
import com.zora.zora.infrastructure.ssh.repository.SSHServerRepository;

import com.zora.zora.infrastructure.ssh.key.SSHKeyGenerator;
import com.zora.zora.infrastructure.ssh.key.SSHKeyPair;

import com.zora.zora.infrastructure.ssh.encryption.EncryptedSSHKey;
import com.zora.zora.infrastructure.ssh.encryption.SSHKeyEncryption;
import com.zora.zora.infrastructure.ssh.encryption.context.SSHKeyEncryptionContext;
import com.zora.zora.infrastructure.ssh.encryption.enums.EncryptionAlgorithm;
import com.zora.zora.infrastructure.ssh.encryption.strategy.SSHKeyEncryptionProvider;

@Service
public class SSHServerService {

    private final SSHServerRepository repository;
    private final JdbcAggregateTemplate aggregateTemplate;
    private final SSHServerMapper mapper;
    private final Validator validator;

    private final SSHKeyGenerator keyGenerator;
    private final SSHKeyEncryption keyEncryption;

    public SSHServerService(
            SSHServerRepository repository,
            JdbcAggregateTemplate aggregateTemplate,
            SSHServerMapper mapper,
            Validator validator
    ) {
        this.repository = repository;
        this.aggregateTemplate = aggregateTemplate;
        this.mapper = mapper;
        this.validator = validator;

        this.keyGenerator = SSHKeyGenerator.getInstance();

        this.keyEncryption = SSHKeyEncryptionProvider
                .getInstance()
                .getStrategy(EncryptionAlgorithm.AES_256_GCM);
    }

    public ApiResponse<SSHServerResponse> registerServer(
            UUID userId,
            SSHServerRegistrationRequest request
    ) throws GeneralSecurityException, IOException {

        Objects.requireNonNull(userId, "User ID must not be null");
        Objects.requireNonNull(request, "Request must not be null");

        var violations = validator.validate(request);

        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }

        if (repository.existsByUserIdAndHostAndPortAndSshUsername(
                userId,
                request.host(),
                request.port(),
                request.sshUsername()
        )) {
            throw new IllegalStateException(
                    "SSH server already registered"
            );
        }

        UUID serverId = UUID.randomUUID();

        SSHKeyPair keyPair = keyGenerator.generate(
                request.keyAlgorithm()
        );

        SSHKeyEncryptionContext context =
                new SSHKeyEncryptionContext(userId, serverId);

        EncryptedSSHKey encryptedKey = keyEncryption.encrypt(
                keyPair.privateKey(),
                context
        );

        Instant now = Instant.now();

        SSHServer server = new SSHServer(
                serverId,
                userId,
                request.name(),
                request.host(),
                request.port(),
                request.sshUsername(),
                now,
                now,
                encryptedKey.payload(),
                keyPair.publicKey(),
                request.keyAlgorithm(),
                null,
                encryptedKey.version(),
                SSHServerStatus.PENDING_SETUP,
                null,
                null
        );

        SSHServer savedServer = aggregateTemplate.insert(server);

        return new ApiResponse<>(
                mapper.toResponse(savedServer),
                new ApiResponseInfo(
                        "SSH server registered successfully",
                        "SSH_SERVER_REGISTERED"
                )
        );
    }
}