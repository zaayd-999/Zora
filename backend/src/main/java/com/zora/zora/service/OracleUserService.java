package com.zora.zora.service;

import com.zora.zora.model.Server;
import com.zora.zora.model.UserCreationResult;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Service
public class OracleUserService {

    private static final Pattern ORACLE_IDENTIFIER =
            Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,29}$");
    private static final Set<String> ALLOWED_PRIVILEGES = Set.of(
            "CREATE TABLE",
            "CREATE VIEW",
            "CREATE SEQUENCE",
            "CREATE PROCEDURE",
            "CREATE TRIGGER"
    );

    private final ConcurrentHashMap<String, RegisteredConnection> connections =
            new ConcurrentHashMap<>();

    public void registerConnection(
            Server server,
            String username,
            String password
    ) {
        connections.put(
                server.id(),
                new RegisteredConnection(server, username, password)
        );
    }

    public void removeConnection(String serverId) {
        connections.remove(serverId);
    }

    public UserCreationResult createUser(
            String serverId,
            String username,
            String password,
            String adminPassword,
            List<String> privileges
    ) throws SQLException {

        List<String> safePrivileges = validatePrivileges(privileges);

        if (username == null ||
                !ORACLE_IDENTIFIER.matcher(username).matches()) {
            throw new IllegalArgumentException(
                    "Username must start with a letter and contain only letters, numbers, or underscores (up to 30 characters)."
            );
        }

        String safeUsername = username.toUpperCase(Locale.ROOT);

        if (password == null ||
                password.length() < 12 ||
                password.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(
                    "Password must be at least 12 characters and contain no control characters."
            );
        }

        RegisteredConnection registered = connections.get(serverId);

        if (registered == null) {
            throw new IllegalArgumentException(
                    "Oracle server connection was not found. Add the server again to reconnect."
            );
        }

        if (registered.username() == null ||
                registered.username().isBlank()) {
            throw new IllegalArgumentException(
                    "The registered Oracle server must include an administrator username."
            );
        }

        if (adminPassword == null || adminPassword.isBlank()) {
            throw new IllegalArgumentException(
                    "Re-enter the Oracle administrator password to authorize this operation."
            );
        }

        Server server = registered.server();

        if (server.serviceName() == null || server.serviceName().isBlank()) {
            throw new IllegalArgumentException(
                    "An Oracle service name is required to create a user."
            );
        }

        int port = server.port() == null ? 1521 : server.port();
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException(
                    "Oracle server port must be between 1 and 65535."
            );
        }

        String url = "jdbc:oracle:thin:@//"
                + server.host() + ":"
                + port + "/"
                + server.serviceName();

        Properties properties = new Properties();
        properties.setProperty("user", registered.username());
        properties.setProperty("password", adminPassword);
        properties.setProperty("oracle.net.CONNECT_TIMEOUT", "5000");
        properties.setProperty("oracle.jdbc.ReadTimeout", "5000");

        String quotedPassword =
                "\"" + password.replace("\"", "\"\"") + "\"";

        try (Connection connection =
                     DriverManager.getConnection(url, properties);
             Statement statement = connection.createStatement()) {

            statement.setQueryTimeout(10);

            statement.execute(
                    "ALTER SESSION SET \"_ORACLE_SCRIPT\"=TRUE"
            );
            
            statement.execute(
                    "CREATE USER " + safeUsername
                            + " IDENTIFIED BY " + quotedPassword
            );

            List<String> grantedPrivileges = new ArrayList<>();
            List<String> failedPrivileges = new ArrayList<>();
            List<String> grantErrors = new ArrayList<>();
            List<String> requestedPrivileges = new ArrayList<>();
            requestedPrivileges.add("CREATE SESSION");
            requestedPrivileges.addAll(safePrivileges);

            for (String privilege : requestedPrivileges) {
                try {
                    statement.execute("GRANT " + privilege + " TO " + safeUsername);
                    grantedPrivileges.add(privilege);
                } catch (SQLException exception) {
                    failedPrivileges.add(privilege);
                    String message = exception.getMessage();
                    grantErrors.add(
                            privilege + ": " + (message == null
                                    ? exception.getClass().getSimpleName()
                                    : message)
                    );
                }
            }

            boolean sessionAccessGranted = grantedPrivileges.contains("CREATE SESSION");
            String message = failedPrivileges.isEmpty()
                    ? "User created and all selected privileges were granted."
                    : "User created, but some privileges could not be granted: "
                            + String.join("; ", grantErrors);
            return new UserCreationResult(
                    safeUsername,
                    true,
                    sessionAccessGranted,
                    List.copyOf(grantedPrivileges),
                    List.copyOf(failedPrivileges),
                    message
            );
        }
    }

    private List<String> validatePrivileges(List<String> privileges) {
        if (privileges == null) {
            throw new IllegalArgumentException("The selected privileges are required.");
        }

        Set<String> normalizedPrivileges = new LinkedHashSet<>();
        for (String privilege : privileges) {
            String normalized = privilege == null ? "" : privilege.trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_PRIVILEGES.contains(normalized)) {
                throw new IllegalArgumentException("Unsupported Oracle privilege: " + privilege);
            }
            normalizedPrivileges.add(normalized);
        }
        return List.copyOf(normalizedPrivileges);
    }

    private record RegisteredConnection(
            Server server,
            String username,
            String password
    ) {}
}