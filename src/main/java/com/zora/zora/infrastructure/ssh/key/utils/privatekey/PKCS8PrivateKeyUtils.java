package com.zora.zora.infrastructure.ssh.key.utils.privatekey;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.util.Base64;
import java.security.spec.PKCS8EncodedKeySpec;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;

public final class PKCS8PrivateKeyUtils implements SSHPrivateKeyUtils {
    
    private final SSHKeyAlgorithm algorithm;

    public PKCS8PrivateKeyUtils(SSHKeyAlgorithm algorithm) {
        this.algorithm = algorithm;
    }

    @Override
    public String encode(PrivateKey privateKey) {
        byte[] encoded = privateKey.getEncoded();

        String base64 = Base64.getMimeEncoder(
                64,
                new byte[]{'\n'}
        ).encodeToString(encoded);

        return "-----BEGIN PRIVATE KEY-----\n"
                + base64
                + "\n-----END PRIVATE KEY-----\n";
    }

    @Override
    public PrivateKey decode(String encodedKey)
            throws GeneralSecurityException {

        String base64 = encodedKey
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s+", "");

        byte[] decoded = Base64.getDecoder().decode(base64);

        PKCS8EncodedKeySpec keySpec =
                new PKCS8EncodedKeySpec(decoded);

        KeyFactory keyFactory =
                KeyFactory.getInstance(algorithm.getAlgorithm());

        return keyFactory.generatePrivate(keySpec);
    }

}
