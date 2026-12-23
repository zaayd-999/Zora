
package com.zora.zora.infrastructure.ssh.key;

import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Objects;

import net.schmizz.sshj.common.KeyType;
import net.schmizz.sshj.userauth.keyprovider.KeyProvider;

public final class SSHJavaKeyProvider implements KeyProvider {

    private final PrivateKey privateKey;
    private final PublicKey publicKey;
    private final KeyType type;

    public SSHJavaKeyProvider(
            PrivateKey privateKey,
            PublicKey publicKey
    ) {

        this.privateKey = Objects.requireNonNull(
            privateKey,
            "Private key must not be null"
        );

        this.publicKey = Objects.requireNonNull(
            publicKey,
            "Public key must not be null"
        );

        this.type = KeyType.fromKey(publicKey);

        if (type == KeyType.UNKNOWN) {
            throw new IllegalArgumentException(
                "Unsupported SSH key type"
            );
        }
    }

    @Override
    public PrivateKey getPrivate() {
        return privateKey;
    }

    @Override
    public PublicKey getPublic() {
        return publicKey;
    }

    @Override
    public KeyType getType() {
        return type;
    }
}
