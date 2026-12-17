package com.zora.zora.service;

import com.zora.zora.config.EnvLoader;
import com.zora.zora.common.error.ApiException;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;
import java.util.function.Supplier;

@Component
public class ServerCredentialCipher {
    private static final int NONCE_BYTES = 12;
    private final SecureRandom random = new SecureRandom();

    private final Supplier<String> configuredKey;

    public ServerCredentialCipher() {
        this(() -> EnvLoader.getInstance().get("ZORA_SERVER_CREDENTIAL_KEY"));
    }

    ServerCredentialCipher(Supplier<String> configuredKey) {
        this.configuredKey = configuredKey;
    }

    public String encrypt(UUID id, String password) {
        if (password == null || password.isEmpty()) return null;
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        byte[] encrypted = crypt(Cipher.ENCRYPT_MODE, id, nonce, password.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(ByteBuffer.allocate(nonce.length + encrypted.length)
                .put(nonce).put(encrypted).array());
    }

    public String decrypt(UUID id, String encoded) {
        if (encoded == null) return null;
        ByteBuffer bytes = ByteBuffer.wrap(Base64.getDecoder().decode(encoded));
        if (bytes.remaining() < NONCE_BYTES + 16) throw new IllegalStateException("Invalid stored Oracle credential");
        byte[] nonce = new byte[NONCE_BYTES];
        bytes.get(nonce);
        byte[] encrypted = new byte[bytes.remaining()];
        bytes.get(encrypted);
        return new String(crypt(Cipher.DECRYPT_MODE, id, nonce, encrypted), StandardCharsets.UTF_8);
    }

    private byte[] crypt(int mode, UUID id, byte[] nonce, byte[] value) {
        byte[] key = encryptionKey();
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(id.toString().getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(value);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not process the stored Oracle credential", e);
        }
    }

    private byte[] encryptionKey() {
        try {
            String configured = configuredKey.get();
            if (configured != null && !configured.isBlank()) {
                byte[] decoded = Base64.getDecoder().decode(configured);
                if (decoded.length == 32) return decoded;
            }
        } catch (IllegalArgumentException ignored) {
            // The configuration is missing or invalid. Never expose its value.
        }
        throw new ApiException("Server credential encryption is not configured. Contact the Zora administrator.",
                "SERVER_CREDENTIAL_KEY_INVALID", ErrorType.INTERNAL_ERROR);
    }
}
