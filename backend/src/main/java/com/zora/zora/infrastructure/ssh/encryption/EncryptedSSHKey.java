package com.zora.zora.infrastructure.ssh.encryption;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record EncryptedSSHKey(
    @NotBlank(message = "Payload cannot be blank")
    String payload,

    @Min(value = 1, message = "Version must be positive")
    int version
) {
    @Override
    public String toString() {
        return "EncryptedSSHKey[version=" + version + "]";
    }
}
