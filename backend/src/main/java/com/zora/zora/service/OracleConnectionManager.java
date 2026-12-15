package com.zora.zora.service;

import com.zora.zora.model.Server;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import java.util.Properties;
import com.zora.zora.repository.ServerRegistrationRepository;

/**
 * Centralized Oracle connection management service.
 * Handles connection registration, creation, and validation for all Oracle services.
 */
@Service
public class OracleConnectionManager {

    private final ServerRegistrationRepository registrations;

    public OracleConnectionManager(ServerRegistrationRepository registrations) {
        this.registrations = registrations;
    }

    public RegisteredConnection requireConnection(UUID owner, String serverId) {
        return registrations.resolve(owner, serverId == null ? null : UUID.fromString(serverId));
    }

    public Connection openConnection(UUID owner, int timeoutSeconds) throws SQLException {
        return openConnection(requireConnection(owner, null), timeoutSeconds);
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
