package com.zora.zora.infrastructure.ssh.key;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SSHKeyPair(

        @NotNull(message = "SSH key algorithm is required")
        SSHKeyAlgorithm algorithm,

        @NotBlank(message = "Public key cannot be blank")
        String publicKey,

        @NotBlank(message = "Private key cannot be blank")
        String privateKey

) {

    @Override
    public String toString() {
        return "SSHKeyPair[algorithm=" + algorithm
                + ", privateKey=REDACTED]";
    }
}
