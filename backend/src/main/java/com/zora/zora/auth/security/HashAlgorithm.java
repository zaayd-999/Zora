package com.zora.zora.auth.security;

import java.util.Arrays;

public enum HashAlgorithm {

    SHA256("sha256", "SHA-256");

    private final String name;
    private final String algorithm;

    HashAlgorithm(String name, String algorithm) {
        this.name = name;
        this.algorithm = algorithm;
    }

    public String getName() {
        return name;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public static HashAlgorithm fromName(String name) {
        return Arrays.stream(HashAlgorithm.values())
                .filter(value -> value.name.equalsIgnoreCase(name))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unsupported hash algorithm: " + name
                ));
    }
}
