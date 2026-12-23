
package com.zora.zora.infrastructure.ssh.connection;

import java.io.IOException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import net.schmizz.sshj.SSHClient;
import net.schmizz.sshj.connection.channel.direct.Session;

public final class SSHConnection implements AutoCloseable {

    private final UUID serverId;
    private final SSHClient client;
    private final Instant connectedAt;

    private boolean closed;

    public SSHConnection(UUID serverId, SSHClient client) {

        this.serverId = Objects.requireNonNull(
            serverId, "Server ID must not be null"
        );

        this.client = Objects.requireNonNull(
            client, "SSH client must not be null"
        );

        validateClient(client);

        this.connectedAt = Instant.now();
        this.closed = false;
    }

    public synchronized Session openSession() throws IOException {

        ensureConnected();

        return client.startSession();
    }

    public synchronized boolean isConnected() {

        return !closed
                && client.isConnected()
                && client.isAuthenticated();
    }

    public synchronized boolean isClosed() {
        return closed;
    }

    public UUID getServerId() {
        return serverId;
    }

    public Instant getConnectedAt() {
        return connectedAt;
    }

    private void validateClient(SSHClient client) {

        if (!client.isConnected()) {
            throw new IllegalStateException(
                "SSH client is not connected"
            );
        }

        if (!client.isAuthenticated()) {
            throw new IllegalStateException(
                "SSH client is not authenticated"
            );
        }
    }

    private void ensureConnected() {

        if (closed) {
            throw new IllegalStateException(
                "SSH connection is closed"
            );
        }

        if (!client.isConnected()) {
            throw new IllegalStateException(
                "SSH client is disconnected"
            );
        }

        if (!client.isAuthenticated()) {
            throw new IllegalStateException(
                "SSH client is not authenticated"
            );
        }
    }

    @Override
    public synchronized void close() throws IOException {

        if (closed) {
            return;
        }

        closed = true;

        client.close();
    }

    @Override
    public synchronized String toString() {

        return "SSHConnection[" +
                "serverId=" + serverId +
                ", connectedAt=" + connectedAt +
                ", connected=" + isConnected() +
                ", closed=" + closed +
                "]";
    }
}
