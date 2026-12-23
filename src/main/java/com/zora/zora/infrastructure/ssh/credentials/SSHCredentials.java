package com.zora.zora.infrastructure.ssh.credentials;

import java.util.UUID;
import java.util.Objects;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

public record SSHCredentials(
        @NotNull UUID serverId,
        @NotBlank String host,
        @Min(1) @Max(65535) int port,
        @NotBlank String sshUsername,
        @NotBlank String publicKey,
        @NotBlank String privateKey,
        @NotNull SSHKeyAlgorithm algorithm,
        String hostKeyFingerprint
) {

    public SSHCredentials {

        if (Objects.isNull(serverId)) {
            throw new IllegalArgumentException(
                    "Server ID must not be null"
            );
        }

        if (Objects.isNull(host) || host.isBlank()) {
            throw new IllegalArgumentException(
                    "Host must not be null or blank"
            );
        }

        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException(
                    "Port must be between 1 and 65535"
            );
        }

        if (Objects.isNull(sshUsername) || sshUsername.isBlank()) {
            throw new IllegalArgumentException(
                    "SSH username must not be null or blank"
            );
        }

        if (Objects.isNull(publicKey) || publicKey.isBlank()) {
            throw new IllegalArgumentException(
                "Public key must not be null or blank"
            );
        }

        if (Objects.isNull(privateKey) || privateKey.isBlank()) {
            throw new IllegalArgumentException(
                    "Private key must not be null or blank"
            );
        }

        if (Objects.isNull(algorithm)) {
            throw new IllegalArgumentException(
                    "SSH key algorithm must not be null"
            );
        }

        if (Objects.nonNull(hostKeyFingerprint)
                && hostKeyFingerprint.isBlank()) {
            throw new IllegalArgumentException(
                    "Host key fingerprint must not be blank"
            );
        }
    }

    @Override
    public String toString() {
        return "SSHCredentials[" +
                "serverId=" + serverId +
                ", host=" + host +
                ", port=" + port +
                ", sshUsername=" + sshUsername +
                ", privateKey=[REDACTED]" +
                ", algorithm=" + algorithm.getName() +
                ", hostKeyFingerprint=" + hostKeyFingerprint +
                "]";
    }
}