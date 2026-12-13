package com.zora.zora.manager;

import com.zora.zora.ssh.SSHService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;

@Service
public class SSHManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(SSHManager.class);

    private final ConcurrentHashMap<UUID, SSHService> sessions = new ConcurrentHashMap<>();
    private final ReentrantReadWriteLock lifecycle = new ReentrantReadWriteLock();
    private boolean closed;

    public SSHService getOrConnect(UUID serverId, String host, int port, String username,
                                   String privateKey, Path knownHosts) throws IOException {
        lifecycle.readLock().lock();
        try {
            if (closed) {
                throw new IllegalStateException("SSH session manager is closed");
            }
            return sessions.compute(serverId, (id, session) -> {
                if (session != null && session.isConnected()) {
                    return session;
                }
                closeSession(id, session);
                try {
                    return SSHService.connect(host, port, username, privateKey, knownHosts);
                } catch (IOException failure) {
                    throw new UncheckedIOException(failure);
                }
            });
        } catch (UncheckedIOException failure) {
            throw failure.getCause();
        } finally {
            lifecycle.readLock().unlock();
        }
    }

    public void disconnect(UUID serverId) {
        lifecycle.readLock().lock();
        try {
            sessions.computeIfPresent(serverId, (id, session) -> {
                closeSession(id, session);
                return null;
            });
        } finally {
            lifecycle.readLock().unlock();
        }
    }

    @PreDestroy
    public void close() {
        lifecycle.writeLock().lock();
        try {
            closed = true;
            sessions.forEach(this::closeSession);
            sessions.clear();
        } finally {
            lifecycle.writeLock().unlock();
        }
    }

    private void closeSession(UUID serverId, SSHService session) {
        if (session != null) {
            try {
                session.close();
            } catch (IOException failure) {
                LOGGER.warn("Failed to close SSH session for server {}", serverId, failure);
            }
        }
    }
}
