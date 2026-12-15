package com.zora.zora.infrastructure.ssh.enums;

import java.util.Arrays;

public enum SSHKeyAlgorithm {

    ED25519("ed25519", "Ed25519", "ssh-ed25519", 256),
    RSA("rsa", "RSA", "ssh-rsa", 4096);

    private final String name;
    private final String algorithm;
    private final String sshAlgorithm;
    private final int keySize;

    SSHKeyAlgorithm(
            String name,
            String algorithm,
            String sshAlgorithm,
            int keySize
    ) {
        this.name = name;
        this.algorithm = algorithm;
        this.sshAlgorithm = sshAlgorithm;
        this.keySize = keySize;
    }

    public String getName() {
        return name;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public String getSshAlgorithm() {
        return sshAlgorithm;
    }

    public int getKeySize() {
        return keySize;
    }

    public static SSHKeyAlgorithm fromName(String name) {
        return Arrays.stream(SSHKeyAlgorithm.values())
                .filter(value -> value.name.equalsIgnoreCase(name))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unsupported SSH key algorithm: " + name
                ));
    }
}
