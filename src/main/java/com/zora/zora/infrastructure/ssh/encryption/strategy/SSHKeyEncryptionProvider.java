package com.zora.zora.infrastructure.ssh.encryption.strategy;

import java.util.Map;
import java.util.EnumMap;
import java.util.NoSuchElementException;
import java.util.Optional;

import com.zora.zora.infrastructure.ssh.encryption.SSHKeyEncryption;
import com.zora.zora.infrastructure.ssh.encryption.enums.EncryptionAlgorithm;
import com.zora.zora.infrastructure.ssh.encryption.provider.EnvironmentKeyProvider;

import jakarta.annotation.Nonnull;

public final class SSHKeyEncryptionProvider implements SSHKeyEncryptionStrategyProvider {
    
    private final Map<EncryptionAlgorithm, SSHKeyEncryption> strategies;
     
    private SSHKeyEncryptionProvider() {
        strategies = new EnumMap<>(EncryptionAlgorithm.class);

        strategies.put(EncryptionAlgorithm.AES_256_GCM, new AESGCMKeyEncryption(EnvironmentKeyProvider.getInstance()));
    }

    public SSHKeyEncryption getStrategy(@Nonnull EncryptionAlgorithm algorithm) {
        return Optional.ofNullable(strategies.get(algorithm))
            .orElseThrow(() -> new NoSuchElementException("No mapping for " + algorithm));
    }


    private final static class Holder {
        private static final SSHKeyEncryptionProvider INSTANCE = new SSHKeyEncryptionProvider();
    } 

    public final static SSHKeyEncryptionProvider getInstance() {
        return Holder.INSTANCE;
    }
}
