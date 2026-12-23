
package com.zora.zora.infrastructure.ssh.exception;

import java.io.IOException;

public class SSHCommandException extends IOException {

    public SSHCommandException(String message) {
        super(message);
    }

    public SSHCommandException(
            String message,
            Throwable cause
    ) {
        super(message, cause);
    }
}
