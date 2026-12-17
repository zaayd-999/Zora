package com.zora.zora.service;

import com.zora.zora.model.UserCreationResult;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import com.zora.zora.service.OracleConnectionManager.RegisteredConnection;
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

    private final OracleConnectionManager connectionManager;

    public OracleUserService(OracleConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public UserCreationResult createUser(UUID owner, String serverId, String username, String password,
                                         String adminPassword, List<String> privileges) throws SQLException {
        return createUser(owner, serverId, null, username, password, adminPassword, privileges);
    }

    public UserCreationResult createUser(
            UUID owner, String serverId, String selectedContainer,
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

        RegisteredConnection registered = connectionManager.requireConnection(owner, serverId);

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

        String quotedPassword =
                "\"" + password.replace("\"", "\"\"") + "\"";

        try (Connection connection =
                     connectionManager.openConnection(new RegisteredConnection(registered.server(), registered.username(), adminPassword), 10, selectedContainer);
             Statement statement = connection.createStatement()) {

            statement.setQueryTimeout(10);

            // Local application users must be created in a PDB (or a non-CDB),
            // not through Oracle's internal script mode which can mark them as system-maintained.
            try (var container = statement.executeQuery("SELECT SYS_CONTEXT('USERENV', 'CON_NAME') FROM DUAL")) {
                if (container.next() && ("CDB$ROOT".equalsIgnoreCase(container.getString(1))
                        || "PDB$SEED".equalsIgnoreCase(container.getString(1)))) {
                    throw new IllegalArgumentException("Select a writable PDB service to create a local Oracle user.");
                }
            }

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

}
