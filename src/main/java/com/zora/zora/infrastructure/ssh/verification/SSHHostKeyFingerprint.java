package com.zora.zora.infrastructure.ssh.verification;

import net.schmizz.sshj.common.Buffer;
import net.schmizz.sshj.common.KeyType;
import net.schmizz.sshj.common.SecurityUtils;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.util.Base64;
import java.util.Objects;

public class SSHHostKeyFingerprint {
    private SSHHostKeyFingerprint() {}

    public static String calculate(PublicKey publicKey) throws NoSuchAlgorithmException {
        Objects.requireNonNull(publicKey, "Public key must not be null.");

        byte[] encodedKey = new Buffer.PlainBuffer()
            .putPublicKey(publicKey)
            .getCompactData();

        byte[] hash = MessageDigest
            .getInstance("SHA-256")
            .digest(encodedKey);

        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(hash);
        
    }
}
