package com.zora.zora.infrastructure.ssh.model;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;
import com.zora.zora.infrastructure.ssh.enums.SSHServerStatus;

@Table("servers_ssh")
public record SSHServer(

        @Id
        UUID id,

        @Column("user_id")
        UUID userId,

        @Column("name")
        String name,

        @Column("host")
        String host,

        @Column("port")
        int port,

        @Column("ssh_username")
        String sshUsername,

        @Column("created_at")
        Instant createdAt,

        @Column("updated_at")
        Instant updatedAt,

        @Column("private_key_encrypted")
        String privateKeyEncrypted,

        @Column("public_key")
        String publicKey,

        @Column("key_algorithm")
        SSHKeyAlgorithm keyAlgorithm,

        @Column("host_key_fingerprint")
        String hostKeyFingerprint,

        @Column("encryption_key_version")
        int encryptionKeyVersion,

        @Column("status")
        SSHServerStatus status,

        @Column("verified_at")
        Instant verifiedAt,

        @Column("last_connected_at")
        Instant lastConnectedAt

) {

    @Override
    public String toString() {
        return "SSHServer[id=" + id
                + ", userId=" + userId
                + ", keyAlgorithm=" + keyAlgorithm
                + ", encryptionKeyVersion=" + encryptionKeyVersion
                + ", status=" + status
                + "]";
    }
}