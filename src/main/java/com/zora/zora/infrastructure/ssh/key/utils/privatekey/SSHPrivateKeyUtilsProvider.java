package com.zora.zora.infrastructure.ssh.key.utils.privatekey;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;

import java.util.EnumMap;
import lombok.NonNull;

public final class SSHPrivateKeyUtilsProvider implements SSHPrivateKeyStrategyProvider {
    
    private final Map<SSHKeyAlgorithm, SSHPrivateKeyUtils> strategies;

    private SSHPrivateKeyUtilsProvider() {
        strategies = new EnumMap<>(SSHKeyAlgorithm.class);

        strategies.put(SSHKeyAlgorithm.RSA, new PKCS8PrivateKeyUtils(SSHKeyAlgorithm.RSA));
        
        strategies.put(SSHKeyAlgorithm.ED25519, new PKCS8PrivateKeyUtils(SSHKeyAlgorithm.ED25519));
    }

    private static final class Holder {
        private static final SSHPrivateKeyUtilsProvider INSTANCE = new SSHPrivateKeyUtilsProvider();
    }

    public static SSHPrivateKeyUtilsProvider getInstance() {
        return Holder.INSTANCE;
    }

    public SSHPrivateKeyUtils getStrategy(@NonNull SSHKeyAlgorithm algorithm) {
        return Optional.ofNullable(strategies.get(algorithm))
            .orElseThrow(() -> new NoSuchElementException("No mapping for " + algorithm));
    }
}
