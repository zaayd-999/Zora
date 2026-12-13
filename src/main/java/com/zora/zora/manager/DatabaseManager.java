package com.zora.zora.manager;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.zora.zora.database.oracle.connection.OracleDatabaseService;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class DatabaseManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(DatabaseManager.class);

    private final ConcurrentHashMap<UUID, OracleDatabaseService> connections = new ConcurrentHashMap<>();
    private boolean closed;

    public synchronized OracleDatabaseService getOrConnect(
            UUID serverId, String host, int port, String serviceName, String username, String password) {
        if (closed) {
            throw new IllegalStateException("Database manager is closed");
        }
        return connections.computeIfAbsent(serverId, id -> {
            var database = new OracleDatabaseService(host, port, serviceName, username, password);
            database.connect();
            return database;
        });
    }

    public synchronized void disconnect(UUID serverId) {
        OracleDatabaseService database = connections.get(serverId);
        if (database != null) {
            database.disconnect();
            connections.remove(serverId);
        }
    }

    @PreDestroy
    public synchronized void close() {
        closed = true;
        connections.forEach((serverId, database) -> {
            try {
                database.disconnect();
            } catch (RuntimeException failure) {
                LOGGER.warn("Failed to close Oracle connection for server {}", serverId, failure);
            }
        });
        connections.clear();
    }
}
