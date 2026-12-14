package com.zora.zora.infrastructure.ssh.key.factory;

import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.GeneralSecurityException;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;

public final class RSAKeyGeneratorFactory implements SSHKeyGeneratorFactory {

    @Override
    public KeyPairGenerator create() throws GeneralSecurityException {
        SSHKeyAlgorithm algorithm = SSHKeyAlgorithm.RSA;
        KeyPairGenerator generator = KeyPairGenerator.getInstance(algorithm.getAlgorithm());
        generator.initialize(algorithm.getKeySize());
        return generator;
    }
}
