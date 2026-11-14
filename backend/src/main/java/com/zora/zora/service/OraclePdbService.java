package com.zora.zora.service;

import com.zora.zora.dto.CreatePdbInput;
import com.zora.zora.dto.PdbActionInput;
import com.zora.zora.model.CdbInfo;
import com.zora.zora.model.Pdb;
import com.zora.zora.model.PdbDatafile;
import com.zora.zora.model.PdbJob;
import com.zora.zora.model.PdbOperationLogEntry;
import com.zora.zora.model.PdbServiceInfo;
import com.zora.zora.model.PdbSession;
import com.zora.zora.model.Server;
import com.zora.zora.model.SqlPreview;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class OraclePdbService {

    private static final Pattern IDENTIFIER = Pattern.compile("^[A-Za-z][A-Za-z0-9_$#]{0,29}$");
    private static final Pattern ORACLE_ERROR_CODE = Pattern.compile("ORA-\\d{5}");
    private static final int QUERY_TIMEOUT_SECONDS = 10;

    private final List<RegisteredConnection> connections = new CopyOnWriteArrayList<>();
    private final ConcurrentHashMap<String, PdbJob> jobs = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<PdbOperationLogEntry> operationLog = new CopyOnWriteArrayList<>();

    public void registerConnection(Server server, String username, String password) {
        connections.removeIf(connection -> connection.server().id().equals(server.id()));
        connections.add(new RegisteredConnection(server, username, password));
    }

    public CdbInfo getCdbInfo() throws SQLException {
        String sql = """
                SELECT d.name,
                       d.cdb,
                       d.open_mode,
                       d.log_mode,
                       d.database_role,
                       i.version,
                       i.status AS instance_status,
                       i.startup_time,
                       i.host_name,
                       (SELECT value
                        FROM nls_database_parameters
                        WHERE parameter = 'NLS_CHARACTERSET') AS charset
                FROM v$database d
                CROSS JOIN v$instance i
                """;
        try (Connection connection = openConnection(requireConnection());
             Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            try (ResultSet result = statement.executeQuery(sql)) {
                if (!result.next()) {
                    throw new SQLException("Oracle returned no container database information.");
                }
                Timestamp startupTime = result.getTimestamp("startup_time");
                int uptimeSeconds = startupTime == null
                        ? 0
                        : (int) Math.max(0, Instant.now().getEpochSecond() - startupTime.toInstant().getEpochSecond());
                return new CdbInfo(
                        result.getString("name"),
                        result.getString("version"),
                        result.getString("instance_status"),
                        result.getString("open_mode"),
                        result.getString("log_mode"),
                        result.getString("database_role"),
                        result.getString("charset"),
                        uptimeSeconds,
                        result.getString("host_name"),
                        "YES".equalsIgnoreCase(result.getString("cdb"))
                );
            }
        }
    }

    public List<Pdb> getPdbs() throws SQLException {
        String sql = """
                SELECT p.name,
                       p.con_id,
                       p.open_mode,
                       p.restricted,
                       p.total_size AS size_bytes,
                       p.creation_time,
                       saved.state AS saved_state,
                       sessions.active_sessions
                FROM v$pdbs p
                LEFT JOIN dba_pdb_saved_states saved ON saved.con_name = p.name
                LEFT JOIN (
                    SELECT con_id, COUNT(*) AS active_sessions
                    FROM v$session
                    WHERE type = 'USER' AND status = 'ACTIVE'
                    GROUP BY con_id
                ) sessions ON sessions.con_id = p.con_id
                ORDER BY p.con_id
                """;
        List<Pdb> pdbs = new ArrayList<>();
        try (Connection connection = openConnection(requireConnection());
             Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            try (ResultSet result = statement.executeQuery(sql)) {
                while (result.next()) {
                    long size = result.getLong("size_bytes");
                    Long sizeBytes = result.wasNull() ? null : size;
                    int activeCount = result.getInt("active_sessions");
                    Integer activeSessions = result.wasNull() ? null : activeCount;
                    Timestamp createdAt = result.getTimestamp("creation_time");
                    String openMode = toGraphQlOpenMode(result.getString("open_mode"));
                    pdbs.add(new Pdb(
                            result.getString("name"),
                            result.getInt("con_id"),
                            openMode,
                            "YES".equalsIgnoreCase(result.getString("restricted")),
                            sizeBytes,
                            createdAt == null ? null : createdAt.toInstant().toString(),
                            openMode,
                            result.getString("saved_state"),
                            activeSessions
                    ));
                }
            }
        }
        return List.copyOf(pdbs);
    }

    public Pdb getPdb(String name) throws SQLException {
        String safeName = validateIdentifier(name, "PDB name");
        return getPdbs().stream()
                .filter(pdb -> pdb.name().equalsIgnoreCase(safeName))
                .findFirst()
                .orElse(null);
    }

    public List<PdbDatafile> getPdbDatafiles(String name) throws SQLException {
        String safeName = validateIdentifier(name, "PDB name");
        String sql = """
                SELECT files.file_name,
                       files.tablespace_name,
                       files.bytes,
                       files.status,
                       NVL(free_space.free_bytes, 0) AS free_bytes
                FROM cdb_data_files files
                LEFT JOIN (
                    SELECT con_id, file_id, SUM(bytes) AS free_bytes
                    FROM cdb_free_space
                    GROUP BY con_id, file_id
                ) free_space ON free_space.con_id = files.con_id
                            AND free_space.file_id = files.file_id
                WHERE files.con_id = (SELECT con_id FROM v$pdbs WHERE name = ?)
                ORDER BY files.tablespace_name, files.file_name
                """;
        List<PdbDatafile> files = new ArrayList<>();
        try (Connection connection = openConnection(requireConnection());
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            statement.setString(1, safeName);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    files.add(new PdbDatafile(
                            result.getString("file_name"),
                            result.getString("tablespace_name"),
                            result.getLong("bytes"),
                            result.getLong("free_bytes"),
                            result.getString("status")
                    ));
                }
            }
        }
        return List.copyOf(files);
    }

    public List<PdbServiceInfo> getPdbServices(String name) throws SQLException {
        String safeName = validateIdentifier(name, "PDB name");
        String sql = """
                SELECT name, network_name
                FROM v$active_services
                WHERE con_id = (SELECT con_id FROM v$pdbs WHERE name = ?)
                ORDER BY name
                """;
        List<PdbServiceInfo> services = new ArrayList<>();
        try (Connection connection = openConnection(requireConnection());
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            statement.setString(1, safeName);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    services.add(new PdbServiceInfo(
                            result.getString("name"),
                            result.getString("network_name"),
                            "ACTIVE"
                    ));
                }
            }
        }
        return List.copyOf(services);
    }

    public List<PdbSession> getPdbSessions(String name) throws SQLException {
        String safeName = validateIdentifier(name, "PDB name");
        String sql = """
                SELECT sid, serial#, username, status, program, logon_time
                FROM v$session
                WHERE con_id = (SELECT con_id FROM v$pdbs WHERE name = ?)
                  AND type = 'USER'
                ORDER BY logon_time DESC
                """;
        List<PdbSession> sessions = new ArrayList<>();
        try (Connection connection = openConnection(requireConnection());
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            statement.setString(1, safeName);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    Timestamp logonTime = result.getTimestamp("logon_time");
                    sessions.add(new PdbSession(
                            result.getInt("sid"),
                            result.getInt("serial#"),
                            result.getString("username"),
                            result.getString("status"),
                            result.getString("program"),
                            logonTime == null ? null : logonTime.toInstant().toString()
                    ));
                }
            }
        }
        return List.copyOf(sessions);
    }

    public SqlPreview getSqlPreview(String action, PdbActionInput input) {
        if (input == null) {
            throw new IllegalArgumentException("PDB action details are required.");
        }
        String normalizedAction = action == null ? "" : action.toUpperCase(Locale.ROOT);
        if ("CREATE".equals(normalizedAction)) {
            String name = validateIdentifier(input.pdbName(), "PDB name");
            String adminUser = validateIdentifier(input.adminUser(), "Admin user");
            validateMaxSize(input.maxSizeBytes());
            String storage = input.maxSizeBytes() == null
                    ? ""
                    : " STORAGE (MAXSIZE " + formatMaxSize(input.maxSizeBytes()) + ")";
            String open = Boolean.TRUE.equals(input.openAfterCreate())
                    ? ";\nALTER PLUGGABLE DATABASE " + name + " OPEN READ WRITE"
                    : "";
            return new SqlPreview(
                    "CREATE PLUGGABLE DATABASE " + name
                            + " ADMIN USER " + adminUser
                            + " IDENTIFIED BY \"<password>\"" + storage + open
            );
        }

        String name = validateIdentifier(input.pdbName(), "PDB name");
        return new SqlPreview(switch (normalizedAction) {
            case "OPEN_RW" -> "ALTER PLUGGABLE DATABASE " + name + " OPEN READ WRITE";
            case "OPEN_RO" -> "ALTER PLUGGABLE DATABASE " + name + " OPEN READ ONLY";
            case "CLOSE" -> "ALTER PLUGGABLE DATABASE " + name
                    + (Boolean.TRUE.equals(input.immediate()) ? " CLOSE IMMEDIATE" : " CLOSE");
            case "SAVE_STATE" -> "ALTER PLUGGABLE DATABASE " + name + " SAVE STATE";
            case "DROP" -> "DROP PLUGGABLE DATABASE " + name + " INCLUDING DATAFILES";
            default -> throw new IllegalArgumentException("Unsupported PDB action: " + action);
        });
    }

    public PdbJob openPdb(String name, String mode) {
        String safeName = validateIdentifier(name, "PDB name");
        String sql = switch (mode == null ? "" : mode.toUpperCase(Locale.ROOT)) {
            case "READ_WRITE" -> "ALTER PLUGGABLE DATABASE " + safeName + " OPEN READ WRITE";
            case "READ_ONLY" -> "ALTER PLUGGABLE DATABASE " + safeName + " OPEN READ ONLY";
            default -> throw new IllegalArgumentException("PDB open mode must be READ_WRITE or READ_ONLY.");
        };
        return runOperation("OPEN", safeName, sql);
    }

    public PdbJob closePdb(String name, boolean immediate) {
        String safeName = validateIdentifier(name, "PDB name");
        String sql = "ALTER PLUGGABLE DATABASE " + safeName
                + (immediate ? " CLOSE IMMEDIATE" : " CLOSE");
        return runOperation("CLOSE", safeName, sql);
    }

    public PdbJob savePdbState(String name) {
        String safeName = validateIdentifier(name, "PDB name");
        return runOperation(
                "SAVE_STATE",
                safeName,
                "ALTER PLUGGABLE DATABASE " + safeName + " SAVE STATE"
        );
    }

    public PdbJob createPdb(CreatePdbInput input) {
        if (input == null) {
            throw new IllegalArgumentException("PDB creation details are required.");
        }
        String name = validateIdentifier(input.name(), "PDB name");
        String adminUser = validateIdentifier(input.adminUser(), "Admin user");
        String password = validatePassword(input.adminPassword());
        validateMaxSize(input.maxSizeBytes());
        String storage = input.maxSizeBytes() == null
                ? ""
                : " STORAGE (MAXSIZE " + formatMaxSize(input.maxSizeBytes()) + ")";
        String createSql = "CREATE PLUGGABLE DATABASE " + name
                + " ADMIN USER " + adminUser
                + " IDENTIFIED BY \"" + password.replace("\"", "\"\"") + "\""
                + storage;
        return runOperation("CREATE", name, createSql, Boolean.TRUE.equals(input.openAfterCreate())
                ? "ALTER PLUGGABLE DATABASE " + name + " OPEN READ WRITE"
                : null);
    }

    public PdbJob dropPdb(String name, boolean includingDatafiles) {
        String safeName = validateIdentifier(name, "PDB name");
        String sql = "DROP PLUGGABLE DATABASE " + safeName
                + (includingDatafiles ? " INCLUDING DATAFILES" : "");
        return runOperation("DROP", safeName, sql);
    }

    public PdbJob getJob(String id) {
        PdbJob job = jobs.get(id);
        if (job == null) {
            throw new IllegalArgumentException("PDB operation job was not found. Refresh the page and retry.");
        }
        return job;
    }

    public List<PdbOperationLogEntry> getOperationLog(int limit) {
        if (limit < 1 || limit > 500) {
            throw new IllegalArgumentException("Operation log limit must be between 1 and 500.");
        }
        return operationLog.stream()
                .sorted(Comparator.comparing(PdbOperationLogEntry::timestamp).reversed())
                .limit(limit)
                .toList();
    }

    private PdbJob runOperation(String action, String target, String... statements) {
        String id = UUID.randomUUID().toString();
        try {
            RegisteredConnection registered = requireConnection();
            try (Connection connection = openConnection(registered);
                 Statement statement = connection.createStatement()) {
                statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
                for (String sql : statements) {
                    if (sql != null) {
                        statement.execute(sql);
                    }
                }
            }
            PdbJob job = new PdbJob(id, "DONE", action + " completed for " + target + ".", null, null);
            jobs.put(id, job);
            appendOperation(registered, action, target, "SUCCESS", null);
            return job;
        } catch (SQLException | IllegalArgumentException exception) {
            String message = exception.getMessage() == null
                    ? exception.getClass().getSimpleName()
                    : exception.getMessage();
            Matcher matcher = ORACLE_ERROR_CODE.matcher(message);
            String errorCode = matcher.find() ? matcher.group() : null;
            PdbJob job = new PdbJob(id, "FAILED", message, errorCode, message);
            jobs.put(id, job);
            appendOperation(connections.isEmpty() ? null : connections.getFirst(), action, target, "FAILED", errorCode);
            return job;
        }
    }

    private void appendOperation(
            RegisteredConnection registered,
            String action,
            String target,
            String status,
            String errorCode
    ) {
        String username = registered == null || registered.username() == null
                ? "unknown"
                : registered.username();
        operationLog.add(new PdbOperationLogEntry(
                UUID.randomUUID().toString(),
                Instant.now().toString(),
                username,
                action,
                target,
                status,
                errorCode
        ));
        while (operationLog.size() > 500) {
            operationLog.remove(0);
        }
    }

    private Connection openConnection(RegisteredConnection registered) throws SQLException {
        Server server = registered.server();
        if (server.serviceName() == null || server.serviceName().isBlank()) {
            throw new IllegalArgumentException("The selected Oracle server must have a service name.");
        }
        if (registered.username() == null || registered.username().isBlank()) {
            throw new IllegalArgumentException("The selected Oracle server must have a database username.");
        }
        if (registered.password() == null || registered.password().isBlank()) {
            throw new IllegalArgumentException(
                    "Re-add the Oracle server with its administrator password before managing PDBs."
            );
        }
        int port = server.port() == null ? 1521 : server.port();
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Oracle server port must be between 1 and 65535.");
        }

        Properties properties = new Properties();
        properties.setProperty("user", registered.username());
        properties.setProperty("password", registered.password());
        properties.setProperty("oracle.net.CONNECT_TIMEOUT", "5000");
        properties.setProperty("oracle.jdbc.ReadTimeout", "10000");
        String url = "jdbc:oracle:thin:@//" + server.host() + ":" + port + "/" + server.serviceName();
        return DriverManager.getConnection(url, properties);
    }

    private RegisteredConnection requireConnection() {
        RegisteredConnection registered = connections.stream().findFirst().orElse(null);
        if (registered == null) {
            throw new IllegalArgumentException("Add an Oracle server before loading or managing databases and PDBs.");
        }
        return registered;
    }

    private String validateIdentifier(String value, String label) {
        if (value == null || !IDENTIFIER.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    label + " must start with a letter and contain only letters, numbers, underscores, dollar signs, or number signs (up to 30 characters)."
            );
        }
        return value.toUpperCase(Locale.ROOT);
    }

    private String validatePassword(String value) {
        if (value == null || value.length() < 4 || value.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("PDB admin password must be at least 4 characters and contain no control characters.");
        }
        return value;
    }

    private void validateMaxSize(Long maxSizeBytes) {
        if (maxSizeBytes != null && maxSizeBytes <= 0) {
            throw new IllegalArgumentException("PDB maximum storage size must be greater than zero.");
        }
    }

    private String formatMaxSize(long bytes) {
        long megabytes = Math.max(1, (bytes + 1024L * 1024 - 1) / (1024L * 1024));
        return megabytes + "M";
    }

    private String toGraphQlOpenMode(String openMode) throws SQLException {
        if (openMode == null) {
            throw new SQLException("Oracle returned an empty PDB open mode.");
        }
        return switch (openMode.trim().toUpperCase(Locale.ROOT)) {
            case "READ WRITE" -> "READ_WRITE";
            case "READ ONLY" -> "READ_ONLY";
            case "MOUNTED" -> "MOUNTED";
            case "MIGRATE" -> "MIGRATE";
            default -> throw new SQLException("Unsupported Oracle PDB open mode: " + openMode);
        };
    }

    private record RegisteredConnection(Server server, String username, String password) {
    }
}
