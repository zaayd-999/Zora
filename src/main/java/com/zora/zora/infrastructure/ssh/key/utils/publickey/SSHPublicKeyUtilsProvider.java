package com.zora.zora.infrastructure.ssh.key.utils.publickey;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;

import lombok.NonNull;

import java.util.EnumMap;


public final class SSHPublicKeyUtilsProvider implements SSHPublicKeyStrategyProvider {
    
    private Map<SSHKeyAlgorithm, SSHPublicKeyUtils> strategies;
    
    private static final class Holder {
        private static final SSHPublicKeyUtilsProvider INSTANCE = new SSHPublicKeyUtilsProvider();
    }

    private SSHPublicKeyUtilsProvider() {
        strategies = new EnumMap<>(SSHKeyAlgorithm.class);

        strategies.put(SSHKeyAlgorithm.RSA, new RSAPublicKeyUtils());
        strategies.put(SSHKeyAlgorithm.ED25519, new Ed25519PublicKeyUtils());

    }

    public static SSHPublicKeyUtilsProvider getInstance() {
        return Holder.INSTANCE;
    }

    public SSHPublicKeyUtils getStrategy(@NonNull SSHKeyAlgorithm algorithm) {
        return Optional.ofNullable(strategies.get(algorithm))
            .orElseThrow(() -> new NoSuchElementException("No mapping for " + algorithm));
    }
}
