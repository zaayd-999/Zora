package com.zora.zora.infrastructure.ssh.dto;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;
import com.zora.zora.infrastructure.ssh.enums.SSHServerStatus;

@Builder
public record SSHServerResponse(

        @NotNull
        UUID id,

        @NotBlank
        @Size(max = 100)
        String name,

        @NotBlank
        @Size(max = 255)
        String host,

        @Min(1)
        @Max(65535)
        int port,

        @NotBlank
        @Size(max = 100)
        String sshUsername,

        @NotBlank
        String publicKey,

        @NotNull
        SSHKeyAlgorithm keyAlgorithm,

        @NotNull
        SSHServerStatus status,

        String hostKeyFingerprint,

        @NotNull
        Instant createdAt,

        @NotNull
        Instant updatedAt,

        Instant verifiedAt,

        Instant lastConnectedAt

) {}