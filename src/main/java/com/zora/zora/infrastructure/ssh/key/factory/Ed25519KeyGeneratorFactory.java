package com.zora.zora.infrastructure.ssh.key.factory;

import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.spec.NamedParameterSpec;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;

public final class Ed25519KeyGeneratorFactory implements SSHKeyGeneratorFactory {

    @Override
    public KeyPairGenerator create() throws GeneralSecurityException {
        SSHKeyAlgorithm algorithm = SSHKeyAlgorithm.ED25519;
        KeyPairGenerator generator = KeyPairGenerator.getInstance(algorithm.getAlgorithm());
        generator.initialize(NamedParameterSpec.ED25519);
        return generator;
    }
}
