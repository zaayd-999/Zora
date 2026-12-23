
package com.zora.zora.infrastructure.ssh.verification;

import java.io.IOException;
import java.util.Objects;

import net.schmizz.sshj.SSHClient;

import com.zora.zora.infrastructure.ssh.enums.SSHHostKeyVerificationStatus;

public final class SSHHostKeyDiscovery {

    private static final int CONNECT_TIMEOUT = 10_000;
    private static final int READ_TIMEOUT = 10_000;

    public SSHHostKeyVerificationResult discover(
            String host,
            int port
    ) throws IOException {

        validateHost(host);
        validatePort(port);

        SSHHostKeyVerifier verifier =
                new SSHHostKeyVerifier(null);

        try (SSHClient client = new SSHClient()) {

            client.setConnectTimeout(CONNECT_TIMEOUT);
            client.setTimeout(READ_TIMEOUT);

            client.addHostKeyVerifier(verifier);

            try {

                client.connect(host, port);

            } catch (IOException exception) {

                SSHHostKeyVerificationResult result =
                        verifier.getVerificationResult();

                if (Objects.nonNull(result)
                        && result.status()
                        == SSHHostKeyVerificationStatus.NOT_TRUSTED) {

                    return result;
                }

                throw exception;
            }

            throw new IOException(
                "Unexpected successful connection during host key discovery"
            );
        }
    }

    private void validateHost(String host) {

        if (Objects.isNull(host) || host.isBlank()) {
            throw new IllegalArgumentException(
                "Host must not be null or blank"
            );
        }
    }

    private void validatePort(int port) {

        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException(
                "Port must be between 1 and 65535"
            );
        }
    }
}
