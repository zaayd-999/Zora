package com.zora.zora.infrastructure.ssh.key.factory;


import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;

import lombok.NonNull;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.EnumMap;

public final class SSHKeyGeneratorFactoryProvider implements SSHKeyFactoryProvider {
    
    private final Map<SSHKeyAlgorithm, SSHKeyGeneratorFactory> factories;

    private static final class Holder {
        private static final SSHKeyGeneratorFactoryProvider INSTANCE = new SSHKeyGeneratorFactoryProvider();
    }

    private SSHKeyGeneratorFactoryProvider() {
        factories = new EnumMap<>(SSHKeyAlgorithm.class);
        factories.put(SSHKeyAlgorithm.RSA, new RSAKeyGeneratorFactory());
        factories.put(SSHKeyAlgorithm.ED25519, new Ed25519KeyGeneratorFactory());
    }

    public static SSHKeyGeneratorFactoryProvider getInstance() {
        return Holder.INSTANCE;
    }

    public SSHKeyGeneratorFactory getFactory(@NonNull SSHKeyAlgorithm algorithm ) {
        return Optional.ofNullable(factories.get(algorithm))
            .orElseThrow(() -> new NoSuchElementException("No mapping for " + algorithm));
    }
}
