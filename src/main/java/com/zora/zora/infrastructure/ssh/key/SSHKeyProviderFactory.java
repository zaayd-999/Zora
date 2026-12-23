
package com.zora.zora.infrastructure.ssh.key;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;

import net.schmizz.sshj.common.Buffer;
import net.schmizz.sshj.userauth.keyprovider.KeyProvider;

import com.zora.zora.infrastructure.ssh.credentials.SSHCredentials;

public final class SSHKeyProviderFactory {

    private SSHKeyProviderFactory() {
    }

    public static KeyProvider create(
            SSHCredentials credentials
    ) throws GeneralSecurityException, IOException {

        PrivateKey privateKey = decodePrivateKey(
            credentials.privateKey(),
            credentials.algorithm().getAlgorithm()
        );

        PublicKey publicKey = decodePublicKey(
            credentials.publicKey()
        );

        return new SSHJavaKeyProvider(
            privateKey,
            publicKey
        );
    }

    private static PrivateKey decodePrivateKey(
            String pem,
            String algorithm
    ) throws GeneralSecurityException {

        String content = pem
            .replace("-----BEGIN PRIVATE KEY-----", "")
            .replace("-----END PRIVATE KEY-----", "")
            .replaceAll("\\s+", "");

        byte[] decoded = Base64.getDecoder().decode(content);

        try {

            PKCS8EncodedKeySpec specification =
                new PKCS8EncodedKeySpec(decoded);

            KeyFactory factory =
                KeyFactory.getInstance(algorithm);

            return factory.generatePrivate(specification);

        } finally {

            Arrays.fill(decoded, (byte) 0);
        }
    }

    private static PublicKey decodePublicKey(
            String encodedKey
    ) throws IOException {

        String[] parts = encodedKey.trim().split("\\s+", 3);

        if (parts.length < 2) {
            throw new IOException(
                "Invalid SSH public key format"
            );
        }

        byte[] decoded = Base64.getDecoder().decode(parts[1]);

        return new Buffer.PlainBuffer(decoded).readPublicKey();
    }
}
