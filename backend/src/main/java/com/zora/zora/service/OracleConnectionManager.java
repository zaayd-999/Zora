package com.zora.zora.service;

import com.zora.zora.model.Server;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Centralized Oracle connection management service.
 * Handles connection registration, creation, and validation for all Oracle services.
 */
@Service
public class OracleConnectionManager {

    private final List<RegisteredConnection> connections = new CopyOnWriteArrayList<>();

    /**
     * Registers a server connection. If a connection for this server already exists, it is replaced.
     *
     * @param server   The Oracle server to connect to
     * @param username Database username
     * @param password Database password
     */
    public void registerConnection(Server server, String username, String password) {
        connections.removeIf(connection -> connection.server().id().equals(server.id()));
        connections.add(new RegisteredConnection(server, username, password));
    }

    /**
     * Opens a JDBC connection to Oracle with the specified timeout.
     *
     * @param timeoutSeconds Query timeout in seconds
     * @return Active JDBC connection
     * @throws SQLException If connection fails
     */
    public Connection openConnection(int timeoutSeconds) throws SQLException {
        RegisteredConnection registered = requireConnection();
        return openConnection(registered, timeoutSeconds);
    }

    /**
     * Opens a JDBC connection using specific registered connection details.
     *
     * @param registered     The registered connection to use
     * @param timeoutSeconds Read timeout in seconds
     * @return Active JDBC connection
     * @throws SQLException If connection fails
     */
    public Connection openConnection(RegisteredConnection registered, int timeoutSeconds) throws SQLException {
        Server server = registered.server();

        validateServer(server, registered);

        int port = server.port() == null ? 1521 : server.port();
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Oracle server port must be between 1 and 65535.");
        }

        Properties properties = new Properties();
        properties.setProperty("user", registered.username());
        properties.setProperty("password", registered.password());
        properties.setProperty("oracle.net.CONNECT_TIMEOUT", "5000");
        properties.setProperty("oracle.jdbc.ReadTimeout", String.valueOf(timeoutSeconds * 1000));

        String url = "jdbc:oracle:thin:@//" + server.host() + ":" + port + "/" + server.serviceName();
        return DriverManager.getConnection(url, properties);
    }

    /**
     * Gets the first registered connection or throws an exception if none exists.
     *
     * @return The first registered connection
     * @throws IllegalArgumentException If no connection is registered
     */
    public RegisteredConnection requireConnection() {
        RegisteredConnection registered = connections.stream().findFirst().orElse(null);
        if (registered == null) {
            throw new IllegalArgumentException("Add an Oracle server before performing database operations.");
        }
        return registered;
    }

    /**
     * Checks if at least one connection is registered.
     *
     * @return true if a connection exists, false otherwise
     */
    public boolean hasConnection() {
        return !connections.isEmpty();
    }

    /**
     * Gets all registered connections.
     *
     * @return List of registered connections
     */
    public List<RegisteredConnection> getConnections() {
        return List.copyOf(connections);
    }

    /**
     * Removes all registered connections.
     */
    public void clearConnections() {
        connections.clear();
    }

    /**
     * Removes connection for a specific server.
     *
     * @param serverId Server ID to remove
     * @return true if connection was removed, false if not found
     */
    public boolean removeConnection(String serverId) {
        return connections.removeIf(connection -> connection.server().id().equals(serverId));
    }

    /**
     * Validates server connection details.
     *
     * @param server     Server to validate
     * @param registered Registered connection details
     * @throws IllegalArgumentException If validation fails
     */
    private void validateServer(Server server, RegisteredConnection registered) {
        if (server.serviceName() == null || server.serviceName().isBlank()) {
            throw new IllegalArgumentException("The selected Oracle server must have a service name.");
        }
        if (registered.username() == null || registered.username().isBlank()) {
            throw new IllegalArgumentException("The selected Oracle server must have a database username.");
        }
        if (registered.password() == null || registered.password().isBlank()) {
            throw new IllegalArgumentException(
                    "Re-add the Oracle server with its administrator password before performing operations."
            );
        }
    }

    /**
     * Represents a registered Oracle connection with credentials.
     *
     * @param server   The Oracle server
     * @param username Database username
     * @param password Database password
     */
    public record RegisteredConnection(Server server, String username, String password) {
    }
}
