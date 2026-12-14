package com.zora.zora.infrastructure.ssh.encryption.provider;

import javax.crypto.SecretKey;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public interface EncryptionKeyProvider {

    @NotNull
    SecretKey getKey(@Min(1) int version);

    @Min(1)
    int getCurrentVersion();

    
}
