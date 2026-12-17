package com.zora.zora.service;

import com.zora.zora.model.Server;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.UUID;
import java.util.Properties;
import com.zora.zora.repository.ServerRegistrationRepository;

/**
 * Centralized Oracle connection management service.
 * Handles connection registration, creation, and validation for all Oracle services.
 */
@Service
public class OracleConnectionManager {
    private static final Pattern CONTAINER_NAME = Pattern.compile("[A-Z][A-Z0-9_$#]{0,127}");
    public record ContainerOption(String name, String openMode) {}
    public record ContainerCatalog(String current, List<ContainerOption> containers) {}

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

    public ContainerCatalog containers(UUID owner, String serverId) throws SQLException {
        if (serverId == null || serverId.isBlank()) throw new IllegalArgumentException("Select a registered server.");
        try (Connection c = openConnection(requireConnection(owner, serverId), 15)) {
            String current = currentContainer(c);
            List<ContainerOption> options = new ArrayList<>();
            if ("CDB$ROOT".equals(current)) {
                options.add(new ContainerOption(current, "ROOT"));
                try (var s = c.createStatement(); var r = s.executeQuery(
                        "SELECT NAME, OPEN_MODE FROM V$PDBS WHERE NAME <> 'PDB$SEED' ORDER BY NAME")) {
                    while (r.next()) options.add(new ContainerOption(r.getString(1), r.getString(2)));
                }
            } else {
                options.add(new ContainerOption(current, "CONNECTED"));
            }
            return new ContainerCatalog(current, List.copyOf(options));
        }
    }

    public Connection openConnection(RegisteredConnection registered, int timeoutSeconds, String container) throws SQLException {
        if (container == null) return openConnection(registered, timeoutSeconds);
        validateContainer(container);
        Connection c = openConnection(registered, timeoutSeconds);
        try {
            selectContainer(c, container);
            return c;
        } catch (SQLException | RuntimeException e) {
            try { c.close(); } catch (SQLException close) { e.addSuppressed(close); }
            throw e;
        }
    }

    public Connection openRoot(UUID owner, String serverId, int timeoutSeconds) throws SQLException {
        if (serverId == null || serverId.isBlank()) throw new IllegalArgumentException("Select a CDB root registration explicitly.");
        return openConnection(requireConnection(owner, serverId), timeoutSeconds, "CDB$ROOT");
    }

    static String currentContainer(Connection c) throws SQLException {
        try (var s = c.createStatement(); var r = s.executeQuery("SELECT SYS_CONTEXT('USERENV', 'CON_NAME') FROM DUAL")) {
            if (!r.next()) throw new SQLException("Oracle did not return the current container.");
            String name = r.getString(1);
            return name == null ? "NON-CDB" : name;
        }
    }

    static void validateContainer(String name) {
        if (name == null || (!"NON-CDB".equals(name) && !CONTAINER_NAME.matcher(name).matches()) || "PDB$SEED".equals(name))
            throw new IllegalArgumentException("Select a valid container other than PDB$SEED.");
    }

    static void selectContainer(Connection c, String target) throws SQLException {
        validateContainer(target);
        String current = currentContainer(c);
        if (target.equals(current)) return;
        if (!"CDB$ROOT".equals(current) || "NON-CDB".equals(target))
            throw new IllegalArgumentException("This registration is connected to " + current + ". Select a root registration to access another PDB.");
        try (var s = c.prepareStatement("SELECT OPEN_MODE FROM V$PDBS WHERE NAME = ?")) {
            s.setString(1, target);
            try (var r = s.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("PDB is not visible on the selected CDB: " + target);
                if (!List.of("READ WRITE", "READ ONLY").contains(r.getString(1)))
                    throw new IllegalArgumentException("Open PDB " + target + " before connecting.");
            }
        }
        // Validated identifier; JDBC parameters cannot substitute an Oracle identifier.
        try (var s = c.createStatement()) {
            s.execute("ALTER SESSION SET CONTAINER = \"" + target + "\"");
        }
        if (!target.equals(currentContainer(c))) throw new SQLException("Oracle did not switch to the requested container.");
    }

    static void requireWritableApplicationContainer(Connection c) throws SQLException {
        if (List.of("CDB$ROOT", "PDB$SEED").contains(currentContainer(c)))
            throw new IllegalArgumentException("Select a writable PDB for this application operation.");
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
