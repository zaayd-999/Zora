package com.zora.zora.infrastructure.ssh.encryption.exception;

import java.security.GeneralSecurityException;

public class SSHKeyEncryptionException extends GeneralSecurityException {

    private static final long serialVersionUID = 1L;

    public SSHKeyEncryptionException(String message) {
        super(message);
    }

    public SSHKeyEncryptionException(String message, Throwable cause) {
        super(message, cause);
    }
}
