package com.zora.zora.infrastructure.ssh.encryption.strategy;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.NoSuchElementException;
import java.util.Objects;

import javax.crypto.SecretKey;

import com.zora.zora.infrastructure.ssh.encryption.EncryptedSSHKey;
import com.zora.zora.infrastructure.ssh.encryption.SSHKeyEncryption;
import com.zora.zora.infrastructure.ssh.encryption.context.SSHKeyEncryptionContext;
import com.zora.zora.infrastructure.ssh.encryption.enums.EncryptionAlgorithm;
import com.zora.zora.infrastructure.ssh.encryption.exception.SSHKeyEncryptionException;
import com.zora.zora.infrastructure.ssh.encryption.provider.EncryptionKeyProvider;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public class AESGCMKeyEncryption implements SSHKeyEncryption {

    private static final EncryptionAlgorithm ALGORITHM =
        EncryptionAlgorithm.AES_256_GCM;
    
    private static final int MAX_PRIVATE_KEY_SIZE = 16 * 1024;

    private static final int PAYLOAD_OVERHEAD =
            ALGORITHM.getNonceSize() + ALGORITHM.getTagSize() / 8;

    private static final int MAX_PAYLOAD_SIZE =
            MAX_PRIVATE_KEY_SIZE + PAYLOAD_OVERHEAD;

    private static final int MAX_BASE64_PAYLOAD_SIZE =
            4 * ((MAX_PAYLOAD_SIZE + 2) / 3);

    private final EncryptionKeyProvider keyProvider;
    private final SecureRandom secureRandom = new SecureRandom();

    public AESGCMKeyEncryption(EncryptionKeyProvider keyProvider) {
        this.keyProvider = keyProvider;
    }

   @Override
    public EncryptedSSHKey encrypt(
            String privateKey,
            SSHKeyEncryptionContext context)
            throws GeneralSecurityException {

        validatePrivateKey(privateKey);
        validateContext(context);

        try {
            int version = keyProvider.getCurrentVersion();
            SecretKey key = keyProvider.getKey(version);

            byte[] nonce = new byte[ALGORITHM.getNonceSize()];
            secureRandom.nextBytes(nonce);

            Cipher cipher = Cipher.getInstance(
                ALGORITHM.getTransformation()
            );

            GCMParameterSpec spec = new GCMParameterSpec(
                ALGORITHM.getTagSize(),
                nonce
            );

            cipher.init(Cipher.ENCRYPT_MODE, key, spec);

            cipher.updateAAD(buildAAD(context, version));

            byte[] encrypted = cipher.doFinal(
                privateKey.getBytes(StandardCharsets.UTF_8)
            );

            ByteBuffer buffer = ByteBuffer.allocate(
                nonce.length + encrypted.length
            );

            buffer.put(nonce);
            buffer.put(encrypted);

            byte[] payload = buffer.array();

            String encodedPayload = Base64.getEncoder()
                .encodeToString(payload);

            return new EncryptedSSHKey(encodedPayload, version);

        } catch (GeneralSecurityException | NoSuchElementException e) {
            throw new SSHKeyEncryptionException(
                "Failed to encrypt SSH private key",
                e
            );
        }
    }

    @Override
    public String decrypt(EncryptedSSHKey encryptedKey, SSHKeyEncryptionContext context) throws GeneralSecurityException {
        validateContext(context);
        validateEncryptedKey(encryptedKey);

        byte[] payload;

        try {
            payload = Base64.getDecoder().decode(
                encryptedKey.payload()
            );

        } catch (IllegalArgumentException e) {
            throw new SSHKeyEncryptionException(
                "Invalid encrypted SSH key payload",
                e
            );
        }

        if (payload.length <= PAYLOAD_OVERHEAD
                || payload.length > MAX_PAYLOAD_SIZE) {

            throw new SSHKeyEncryptionException(
                "Invalid encrypted payload length"
            );
        }

        try {
            int version = encryptedKey.version();
            SecretKey masterKey = keyProvider.getKey(version);

            ByteBuffer buffer = ByteBuffer.wrap(payload);

            byte[] nonce = new byte[ALGORITHM.getNonceSize()];
            buffer.get(nonce);

            byte[] encrypted = new byte[buffer.remaining()];
            buffer.get(encrypted);

            Cipher cipher = Cipher.getInstance(
                ALGORITHM.getTransformation()
            );

            GCMParameterSpec spec = new GCMParameterSpec(
                ALGORITHM.getTagSize(),
                nonce
            );

            cipher.init(Cipher.DECRYPT_MODE, masterKey, spec);

            cipher.updateAAD(buildAAD(context, version));

            return new String(
                cipher.doFinal(encrypted),
                StandardCharsets.UTF_8
            );

        } catch (GeneralSecurityException | NoSuchElementException e) {
            throw new SSHKeyEncryptionException(
                "Failed to decrypt SSH private key",
                e
            );
        }
    }

    private byte[] buildAAD( SSHKeyEncryptionContext context, int version ) {
        ByteBuffer buffer = ByteBuffer.allocate(4 * Long.BYTES + Integer.BYTES);

        buffer.putLong(context.userId().getMostSignificantBits());
        buffer.putLong(context.userId().getLeastSignificantBits());

        buffer.putLong(context.serverId().getMostSignificantBits());
        buffer.putLong(context.serverId().getLeastSignificantBits());

        buffer.putInt(version);

        return buffer.array();
    }

    private void validatePrivateKey(String privateKey) throws SSHKeyEncryptionException {

        if (Objects.isNull(privateKey)) {
            throw new SSHKeyEncryptionException(
                "Private key must not be null"
            );
        }

        if (privateKey.length() > MAX_PRIVATE_KEY_SIZE) {
            throw new SSHKeyEncryptionException(
                "Private key exceeds maximum allowed size"
            );
        }

        if (privateKey.isBlank()) {
            throw new SSHKeyEncryptionException(
                "Private key must not be blank"
            );
        }

        if (privateKey.getBytes(StandardCharsets.UTF_8).length
                > MAX_PRIVATE_KEY_SIZE) {

            throw new SSHKeyEncryptionException(
                "Private key exceeds maximum allowed byte size"
            );
        }
    }

    private void validateContext(SSHKeyEncryptionContext context)  throws SSHKeyEncryptionException {

        if (Objects.isNull(context) || Objects.isNull(context.userId()) || Objects.isNull(context.serverId())) {
            throw new SSHKeyEncryptionException("Encryption context, user ID and server ID must not be null");
        }

    }

    private void validateEncryptedKey(EncryptedSSHKey encryptedKey) throws SSHKeyEncryptionException {

        if (Objects.isNull(encryptedKey)
            || Objects.isNull(encryptedKey.payload())
            || encryptedKey.version() < 1) {

            throw new SSHKeyEncryptionException(
                "Invalid encrypted SSH key or key version"
            );
        }

        if (encryptedKey.payload().length() > MAX_BASE64_PAYLOAD_SIZE) {
            throw new SSHKeyEncryptionException(
                "Encrypted SSH key exceeds maximum allowed size"
            );
        }

        if (encryptedKey.payload().isBlank()) {
            throw new SSHKeyEncryptionException(
                "Encrypted SSH key payload must not be blank"
            );
        }

    }
}