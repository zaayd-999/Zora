
package com.zora.zora.infrastructure.ssh.exception;

import java.io.IOException;

public class SSHConnectionException extends IOException {

    public SSHConnectionException(String message) {
        super(message);
    }

    public SSHConnectionException(
            String message,
            Throwable cause
    ) {
        super(message, cause);
    }
}
