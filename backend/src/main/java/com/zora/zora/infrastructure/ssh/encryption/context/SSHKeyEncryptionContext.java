package com.zora.zora.infrastructure.ssh.encryption.context;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record SSHKeyEncryptionContext(@NotNull UUID userId,@NotNull UUID serverId) {}
