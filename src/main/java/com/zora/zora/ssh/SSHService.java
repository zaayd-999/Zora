package com.zora.zora.ssh;

import net.schmizz.sshj.SSHClient;

import java.io.IOException;
import java.nio.file.Path;

public final class SSHService implements AutoCloseable {

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int AUTH_TIMEOUT_MS = 15_000;

    private final SSHClient client;

    private SSHService(SSHClient client) {
        this.client = client;
    }

    public static SSHService connect(String host, int port, String username, String privateKey, Path knownHosts)
            throws IOException {
        SSHClient client = new SSHClient();
        try {
            client.setConnectTimeout(CONNECT_TIMEOUT_MS);
            client.setTimeout(AUTH_TIMEOUT_MS);
            client.loadKnownHosts(knownHosts.toFile());
            var key = client.loadKeys(privateKey, null, null);
            client.connect(host, port);
            client.authPublickey(username, key);
            client.setTimeout(0);
            return new SSHService(client);
        } catch (IOException | RuntimeException failure) {
            try {
                client.close();
            } catch (IOException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    public boolean isConnected() {
        return client.isConnected() && client.isAuthenticated();
    }

    @Override
    public void close() throws IOException {
        client.close();
    }
}
