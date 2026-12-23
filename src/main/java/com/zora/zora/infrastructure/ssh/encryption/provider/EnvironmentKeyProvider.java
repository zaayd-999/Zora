package com.zora.zora.infrastructure.ssh.encryption.provider;

import java.util.Map;
import java.util.Optional;
import java.util.Base64;
import java.util.HashMap;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import java.util.NoSuchElementException;

import com.zora.zora.config.EnvLoader;

public final class EnvironmentKeyProvider implements EncryptionKeyProvider {
    
    private final Map<Integer, SecretKey> keys;
    private final int currentVersion;

    private static final class Holder {
        private static final EnvironmentKeyProvider INSTANCE = new EnvironmentKeyProvider();
    }

    public static EnvironmentKeyProvider getInstance() {
        return Holder.INSTANCE;
    }

    private EnvironmentKeyProvider() {

        keys = new HashMap<>();

        currentVersion = Integer.parseInt(
                EnvLoader.getInstance()
                        .get("ZORA_SSH_MASTER_KEY_CURRENT_VERSION")
        );

        if (currentVersion < 1) {
            throw new IllegalStateException(
                    "Current master key version must be positive"
            );
        }

        for (int i = 1; i <= currentVersion; i++) {

            SecretKey key = loadKey(i);

            if (key != null) {
                keys.put(i, key);
            }
        }

        if (!keys.containsKey(currentVersion)) {
            throw new IllegalStateException(
                    "Current master key is missing"
            );
        }
    }

    @Override
    public SecretKey getKey(int version) {
        if (version < 1) {
            throw new IllegalArgumentException(
                    "Key version must be greater than or equal to 1"
            );
        }

        return Optional.ofNullable(keys.get(version))
            .orElseThrow(() -> new NoSuchElementException("No mapping for " + version));
    }

    @Override
    public int getCurrentVersion() {
        return currentVersion;
    }


    private SecretKey loadKey(int version) {
        String variableName = "ZORA_SSH_MASTER_KEY_V" + version;

        String encodedKey = EnvLoader.getInstance().get(variableName);

        if(encodedKey == null) return null;

        byte[] decodedKey;

        try{
            decodedKey = Base64.getDecoder().decode(encodedKey);
        } catch(IllegalArgumentException e) {
            throw new IllegalStateException("Invalid Base64 master key for version " + version);
        }

        if (decodedKey.length != 32) {
            throw new IllegalStateException(
                "Master key V" + version + " must be 256 bits"
            );
        }

        return new SecretKeySpec(decodedKey, "AES");
    }
}
