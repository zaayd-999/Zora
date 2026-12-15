package com.zora.zora.infrastructure.ssh.encryption.enums;

import java.util.Arrays;

public enum EncryptionAlgorithm {

    AES_256_GCM(
        "aes-256-gcm",
        "AES",
        "AES/GCM/NoPadding",
        256,
        12,
        128
    );

    private final String name;
    private final String algorithm;
    private final String transformation;
    private final int keySize;
    private final int nonceSize;
    private final int tagSize;

    EncryptionAlgorithm(
        String name,
        String algorithm,
        String transformation,
        int keySize,
        int nonceSize,
        int tagSize
    ) {
        this.name = name;
        this.algorithm = algorithm;
        this.transformation = transformation;
        this.keySize = keySize;
        this.nonceSize = nonceSize;
        this.tagSize = tagSize;
    }

    public String getName() {
        return name;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public String getTransformation() {
        return transformation;
    }

    public int getKeySize() {
        return keySize;
    }

    public int getNonceSize() {
        return nonceSize;
    }

    public int getTagSize() {
        return tagSize;
    }

    public static EncryptionAlgorithm fromName(String name) {
        return Arrays.stream(EncryptionAlgorithm.values())
            .filter(value -> value.name.equalsIgnoreCase(name))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException(
                "Unsupported encryption algorithm: " + name
            ));
    }
}
