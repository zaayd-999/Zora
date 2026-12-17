package com.zora.zora.service;

import com.zora.zora.common.error.ApiException;
import com.zora.zora.model.OraclePrincipal;
import com.zora.zora.model.OraclePrincipal.Action;
import com.zora.zora.model.OraclePrincipal.Kind;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class OraclePrincipalService {
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Z][A-Z0-9_$#]{0,127}");
    private static final Set<String> PRIVILEGES = Set.of("CREATE TABLE", "CREATE VIEW", "CREATE SEQUENCE",
            "CREATE PROCEDURE", "CREATE TRIGGER");
    private final OracleConnectionManager connections;

    public OraclePrincipalService(OracleConnectionManager connections) {
        this.connections = connections;
    }

    public List<OraclePrincipal> list(UUID owner, String serverId) throws SQLException { return list(owner, serverId, null); }
    public List<OraclePrincipal> list(UUID owner, String serverId, String container) throws SQLException {
        var registered = connections.requireConnection(owner, serverId);
        try (var connection = container == null ? connections.openConnection(registered, 10) : connections.openConnection(registered, 10, container)) {
            return readDirectory(connection, registered.username());
        }
    }

    private List<OraclePrincipal> readDirectory(Connection connection, String connectedUser) throws SQLException {
        Map<String, SortedSet<String>> privileges = new HashMap<>();
        Map<String, SortedSet<String>> localPrivileges = new HashMap<>();
        Map<String, SortedSet<String>> protectedPrivileges = new HashMap<>();
        Map<String, SortedSet<String>> roles = new HashMap<>();
        try (var statement = connection.createStatement()) {
            statement.setQueryTimeout(10);
            try (var rows = statement.executeQuery("SELECT GRANTEE, PRIVILEGE, COMMON, INHERITED, ADMIN_OPTION FROM DBA_SYS_PRIVS")) {
                while (rows.next()) {
                    String grantee = rows.getString(1), privilege = rows.getString(2);
                    add(privileges, grantee, privilege);
                    if ("NO".equals(rows.getString(3)) && "NO".equals(rows.getString(4))
                            && "NO".equals(rows.getString(5)) && PRIVILEGES.contains(privilege)) {
                        add(localPrivileges, grantee, privilege);
                    } else {
                        add(protectedPrivileges, grantee, privilege);
                    }
                }
            }
            try (var rows = statement.executeQuery("SELECT GRANTEE, GRANTED_ROLE FROM DBA_ROLE_PRIVS")) {
                while (rows.next()) add(roles, rows.getString(1), rows.getString(2));
            }
            List<OraclePrincipal> result = new ArrayList<>();
            for (Kind kind : Kind.values()) {
                String sql = kind == Kind.USER
                        ? "SELECT USERNAME, ACCOUNT_STATUS, ORACLE_MAINTAINED, COMMON, INHERITED FROM DBA_USERS ORDER BY USERNAME"
                        : "SELECT ROLE, NULL, ORACLE_MAINTAINED, COMMON, INHERITED FROM DBA_ROLES ORDER BY ROLE";
                try (var rows = statement.executeQuery(sql)) {
                    while (rows.next()) {
                        String name = rows.getString(1);
                        Set<String> revocable = new TreeSet<>(localPrivileges.getOrDefault(name, new TreeSet<>()));
                        revocable.removeAll(protectedPrivileges.getOrDefault(name, new TreeSet<>()));
                        result.add(new OraclePrincipal(name, kind, rows.getString(2),
                                editable(name, kind, rows.getString(3), rows.getString(4), rows.getString(5), connectedUser),
                                values(roles, name), values(privileges, name), List.copyOf(revocable)));
                    }
                }
            }
            return List.copyOf(result);
        }
    }

    public boolean edit(UUID owner, String serverId, Kind kind, String name, Action action,
                        String value, String adminPassword) throws SQLException { return edit(owner, serverId, null, kind, name, action, value, adminPassword); }

    public boolean edit(UUID owner, String serverId, String container, Kind kind, String name, Action action, String value, String adminPassword) throws SQLException {
        // Validate all dynamic SQL components before opening a connection.
        String sql = command(kind, name, action, value);
        if (adminPassword == null || adminPassword.isBlank()) {
            throw new IllegalArgumentException("Re-enter the Oracle administrator password.");
        }
        var registered = connections.requireConnection(owner, serverId);
        var authorized = new OracleConnectionManager.RegisteredConnection(registered.server(), registered.username(), adminPassword);
        try (var connection = container == null ? connections.openConnection(authorized, 10) : connections.openConnection(authorized, 10, container)) {
            OraclePrincipal current = readDirectory(connection, registered.username()).stream()
                    .filter(p -> p.kind() == kind && p.name().equals(name)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Oracle user or role not found."));
            if (!current.editable()) throw new IllegalArgumentException("This Oracle user or role is protected and cannot be edited.");
            if (action == Action.REVOKE_PRIVILEGE && !current.revocablePrivileges().contains(value)) {
                throw new IllegalArgumentException("Only direct local privileges without ADMIN OPTION can be revoked here.");
            }
            if (action == Action.GRANT_PRIVILEGE && current.privileges().contains(value)) return true;
            try (var statement = connection.createStatement()) {
                statement.setQueryTimeout(10);
                statement.execute(sql);
                return true;
            }
        } catch (SQLException failure) {
            // JDBC errors can include the original DDL, including passwords. Return only the numeric code.
            throw new ApiException("Oracle rejected the change (error " + failure.getErrorCode()
                    + "). Check the administrator credentials and Oracle permissions.",
                    "ORACLE_PRINCIPAL_EDIT_FAILED", ErrorType.BAD_REQUEST);
        }
    }

    static String command(Kind kind, String name, Action action, String value) {
        if (kind == null || action == null || name == null || !IDENTIFIER.matcher(name).matches()) {
            throw new IllegalArgumentException("Choose a valid Oracle user or role.");
        }
        String target = "\"" + name + "\"";
        return switch (action) {
            case LOCK, UNLOCK, RESET_PASSWORD -> {
                if (kind != Kind.USER) throw new IllegalArgumentException("Account actions apply only to users.");
                if (action == Action.RESET_PASSWORD) {
                    if (value == null || value.length() < 12 || value.length() > 128 || value.indexOf('"') >= 0
                            || value.chars().anyMatch(Character::isISOControl)) {
                        throw new IllegalArgumentException("Use a password of 12–128 characters without quotes or control characters.");
                    }
                    yield "ALTER USER " + target + " IDENTIFIED BY \"" + value + "\"";
                }
                yield "ALTER USER " + target + " ACCOUNT " + action.name();
            }
            case GRANT_PRIVILEGE, REVOKE_PRIVILEGE -> {
                if (value == null || !PRIVILEGES.contains(value)) throw new IllegalArgumentException("Unsupported Oracle privilege.");
                yield action == Action.GRANT_PRIVILEGE ? "GRANT " + value + " TO " + target
                        : "REVOKE " + value + " FROM " + target;
            }
        };
    }

    static boolean editable(String name, Kind kind, String maintained, String common, String inherited, String connectedUser) {
        return name != null && IDENTIFIER.matcher(name).matches() && "N".equals(maintained)
                && "NO".equals(common) && "NO".equals(inherited)
                && !Set.of("SYS", "SYSTEM", "PUBLIC", "DBA").contains(name)
                && (kind != Kind.USER || !name.equalsIgnoreCase(connectedUser));
    }

    private static void add(Map<String, SortedSet<String>> map, String name, String value) {
        if (name != null && value != null) map.computeIfAbsent(name, key -> new TreeSet<>()).add(value);
    }

    private static List<String> values(Map<String, SortedSet<String>> map, String name) {
        return List.copyOf(map.getOrDefault(name, new TreeSet<>()));
    }
}
