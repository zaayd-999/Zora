package com.zora.zora.infrastructure.ssh.encryption;

import java.security.GeneralSecurityException;

import com.zora.zora.infrastructure.ssh.encryption.context.SSHKeyEncryptionContext;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Valid
public interface SSHKeyEncryption {
    EncryptedSSHKey encrypt(@NotBlank String key, @NotNull @Valid SSHKeyEncryptionContext context) throws GeneralSecurityException;
    String decrypt(@NotNull @Valid EncryptedSSHKey key, @NotNull @Valid SSHKeyEncryptionContext context) throws GeneralSecurityException;
}
