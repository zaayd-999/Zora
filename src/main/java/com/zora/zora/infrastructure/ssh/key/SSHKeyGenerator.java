package com.zora.zora.infrastructure.ssh.key;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;
import com.zora.zora.infrastructure.ssh.key.factory.SSHKeyGeneratorFactory;
import com.zora.zora.infrastructure.ssh.key.factory.SSHKeyGeneratorFactoryProvider;
import com.zora.zora.infrastructure.ssh.key.utils.privatekey.SSHPrivateKeyUtils;
import com.zora.zora.infrastructure.ssh.key.utils.privatekey.SSHPrivateKeyUtilsProvider;
import com.zora.zora.infrastructure.ssh.key.utils.publickey.SSHPublicKeyUtils;
import com.zora.zora.infrastructure.ssh.key.utils.publickey.SSHPublicKeyUtilsProvider;

import java.io.IOError;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.PrivateKey;



public final class SSHKeyGenerator {

    private final SSHKeyGeneratorFactoryProvider sshKeyGeneratorFactoryProvider = SSHKeyGeneratorFactoryProvider.getInstance();
    private final SSHPublicKeyUtilsProvider sshPublicKeyUtilsProvider = SSHPublicKeyUtilsProvider.getInstance();
    private final SSHPrivateKeyUtilsProvider sshPrivateKeyUtilsProvider = SSHPrivateKeyUtilsProvider.getInstance();

    private static class Holder {
        private static SSHKeyGenerator INSTANCE = new SSHKeyGenerator();
    }

    private SSHKeyGenerator() {}

    public static SSHKeyGenerator getInstance() {
        return Holder.INSTANCE;
    }

    public SSHKeyPair generate(SSHKeyAlgorithm algorithm) throws IOException,GeneralSecurityException {
        SSHKeyGeneratorFactory factory = sshKeyGeneratorFactoryProvider.getFactory(algorithm);
        KeyPairGenerator generator = factory.create();

        KeyPair pair = generator.generateKeyPair();

        //return new SSHKeyPair(algorithm, pair.getPublic().toString(), pair.getPrivate().toString());

        SSHPublicKeyUtils publicKeyUtils = sshPublicKeyUtilsProvider.getStrategy(algorithm);
        SSHPrivateKeyUtils privateKeyUtils = sshPrivateKeyUtilsProvider.getStrategy(algorithm);

        String publicKey = publicKeyUtils.encode(pair.getPublic());
        String privateKey = privateKeyUtils.encode(pair.getPrivate());

        return new SSHKeyPair(algorithm, publicKey, privateKey);
    }

}
