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
import com.zora.zora.model.SqlPreview;
import com.zora.zora.util.OracleValidationUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.sql.Connection;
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
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service for managing Oracle Pluggable Databases (PDBs).
 * Uses OracleConnectionManager for connection management.
 */
@Service
public class OraclePdbService {

    private static final Pattern ORACLE_ERROR_CODE = Pattern.compile("ORA-\\d{5}");
    private static final int QUERY_TIMEOUT_SECONDS = 10;

    private final OracleConnectionManager connectionManager;
    private final ConcurrentHashMap<String, PdbJob> jobs = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CopyOnWriteArrayList<PdbOperationLogEntry>> logs = new ConcurrentHashMap<>();

    @Autowired
    public OraclePdbService(OracleConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    public CdbInfo getCdbInfo(UUID owner, String serverId) throws SQLException {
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
        try (Connection connection = connectionManager.openRoot(owner, serverId, QUERY_TIMEOUT_SECONDS);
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

    public List<Pdb> getPdbs(UUID owner, String serverId) throws SQLException {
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
        try (Connection connection = connectionManager.openRoot(owner, serverId, QUERY_TIMEOUT_SECONDS);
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

    public Pdb getPdb(UUID owner, String serverId, String name) throws SQLException {
        String safeName = OracleValidationUtil.validateIdentifier(name, "PDB name");
        return getPdbs(owner, serverId).stream()
                .filter(pdb -> pdb.name().equalsIgnoreCase(safeName))
                .findFirst()
                .orElse(null);
    }

    public List<PdbDatafile> getPdbDatafiles(UUID owner, String serverId, String name) throws SQLException {
        String safeName = OracleValidationUtil.validateIdentifier(name, "PDB name");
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
        try (Connection connection = connectionManager.openRoot(owner, serverId, QUERY_TIMEOUT_SECONDS);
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

    public List<PdbServiceInfo> getPdbServices(UUID owner, String serverId, String name) throws SQLException {
        String safeName = OracleValidationUtil.validateIdentifier(name, "PDB name");
        String sql = """
                SELECT name, network_name
                FROM v$active_services
                WHERE con_id = (SELECT con_id FROM v$pdbs WHERE name = ?)
                ORDER BY name
                """;
        List<PdbServiceInfo> services = new ArrayList<>();
        try (Connection connection = connectionManager.openRoot(owner, serverId, QUERY_TIMEOUT_SECONDS);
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

    public List<PdbSession> getPdbSessions(UUID owner, String serverId, String name) throws SQLException {
        String safeName = OracleValidationUtil.validateIdentifier(name, "PDB name");
        String sql = """
                SELECT sid, serial#, username, status, program, logon_time
                FROM v$session
                WHERE con_id = (SELECT con_id FROM v$pdbs WHERE name = ?)
                  AND type = 'USER'
                ORDER BY logon_time DESC
                """;
        List<PdbSession> sessions = new ArrayList<>();
        try (Connection connection = connectionManager.openRoot(owner, serverId, QUERY_TIMEOUT_SECONDS);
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
            String name = OracleValidationUtil.validateIdentifier(input.pdbName(), "PDB name");
            String adminUser = OracleValidationUtil.validateIdentifier(input.adminUser(), "Admin user");
            OracleValidationUtil.validateMaxSize(input.maxSizeBytes());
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

        String name = OracleValidationUtil.validateIdentifier(input.pdbName(), "PDB name");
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

    public PdbJob openPdb(UUID owner, String serverId, String name, String mode) {
        String safeName = OracleValidationUtil.validateIdentifier(name, "PDB name");
        String sql = switch (mode == null ? "" : mode.toUpperCase(Locale.ROOT)) {
            case "READ_WRITE" -> "ALTER PLUGGABLE DATABASE " + safeName + " OPEN READ WRITE";
            case "READ_ONLY" -> "ALTER PLUGGABLE DATABASE " + safeName + " OPEN READ ONLY";
            default -> throw new IllegalArgumentException("PDB open mode must be READ_WRITE or READ_ONLY.");
        };
        return runOperation(owner, serverId, "OPEN", safeName, sql);
    }

    public PdbJob closePdb(UUID owner, String serverId, String name, boolean immediate) {
        String safeName = OracleValidationUtil.validateIdentifier(name, "PDB name");
        String sql = "ALTER PLUGGABLE DATABASE " + safeName
                + (immediate ? " CLOSE IMMEDIATE" : " CLOSE");
        return runOperation(owner, serverId, "CLOSE", safeName, sql);
    }

    public PdbJob savePdbState(UUID owner, String serverId, String name) {
        String safeName = OracleValidationUtil.validateIdentifier(name, "PDB name");
        return runOperation(owner, serverId,
                "SAVE_STATE",
                safeName,
                "ALTER PLUGGABLE DATABASE " + safeName + " SAVE STATE"
        );
    }

    public PdbJob createPdb(UUID owner, String serverId, CreatePdbInput input) {
        if (input == null) {
            throw new IllegalArgumentException("PDB creation details are required.");
        }
        String name = OracleValidationUtil.validateIdentifier(input.name(), "PDB name");
        String adminUser = OracleValidationUtil.validateIdentifier(input.adminUser(), "Admin user");
        String password = OracleValidationUtil.validatePassword(input.adminPassword());
        OracleValidationUtil.validateMaxSize(input.maxSizeBytes());
        String storage = input.maxSizeBytes() == null
                ? ""
                : " STORAGE (MAXSIZE " + formatMaxSize(input.maxSizeBytes()) + ")";
        String createSql = "CREATE PLUGGABLE DATABASE " + name
                + " ADMIN USER " + adminUser
                + " IDENTIFIED BY \"" + password.replace("\"", "\"\"") + "\""
                + storage;
        return runOperation(owner, serverId, "CREATE", name, createSql, Boolean.TRUE.equals(input.openAfterCreate())
                ? "ALTER PLUGGABLE DATABASE " + name + " OPEN READ WRITE"
                : null);
    }

    public PdbJob dropPdb(UUID owner, String serverId, String name, boolean includingDatafiles) {
        String safeName = OracleValidationUtil.validateIdentifier(name, "PDB name");
        String sql = "DROP PLUGGABLE DATABASE " + safeName
                + (includingDatafiles ? " INCLUDING DATAFILES" : "");
        return runOperation(owner, serverId, "DROP", safeName, sql);
    }

    public PdbJob getJob(UUID owner, String id) {
        PdbJob job = jobs.get(owner + "/" + id);
        if (job == null) {
            throw new IllegalArgumentException("PDB operation job was not found. Refresh the page and retry.");
        }
        return job;
    }

    public List<PdbOperationLogEntry> getOperationLog(UUID owner, String serverId, int limit) {
        if (limit < 1 || limit > 500) {
            throw new IllegalArgumentException("Operation log limit must be between 1 and 500.");
        }
        return logs.getOrDefault(owner + "/" + serverId, new CopyOnWriteArrayList<>()).stream()
                .sorted(Comparator.comparing(PdbOperationLogEntry::timestamp).reversed())
                .limit(limit)
                .toList();
    }

    private PdbJob runOperation(UUID owner, String serverId, String action, String target, String... statements) {
        if (serverId == null || serverId.isBlank()) throw new IllegalArgumentException("Select a CDB root registration explicitly.");
        String id = UUID.randomUUID().toString();
        OracleConnectionManager.RegisteredConnection registered = null;
        try {
            registered = connectionManager.requireConnection(owner, serverId);
            try (Connection connection = connectionManager.openConnection(registered, QUERY_TIMEOUT_SECONDS, "CDB$ROOT");
                 Statement statement = connection.createStatement()) {
                statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
                for (String sql : statements) {
                    if (sql != null) {
                        statement.execute(sql);
                    }
                }
            }
            PdbJob job = new PdbJob(id, "DONE", action + " completed for " + target + ".", null, null);
            jobs.put(owner + "/" + id, job);
            appendOperation(owner, serverId, registered, action, target, "SUCCESS", null);
            return job;
        } catch (SQLException | IllegalArgumentException exception) {
            String message = exception.getMessage() == null
                    ? exception.getClass().getSimpleName()
                    : exception.getMessage();
            Matcher matcher = ORACLE_ERROR_CODE.matcher(message);
            String errorCode = matcher.find() ? matcher.group() : null;
            PdbJob job = new PdbJob(id, "FAILED", message, errorCode, message);
            jobs.put(owner + "/" + id, job);
            appendOperation(owner, serverId, registered, action, target, "FAILED", errorCode);
            return job;
        }
    }

    private void appendOperation(
            UUID owner, String serverId,
            OracleConnectionManager.RegisteredConnection registered,
            String action,
            String target,
            String status,
            String errorCode
    ) {
        String username = registered == null || registered.username() == null
                ? "unknown"
                : registered.username();
        var operationLog = logs.computeIfAbsent(owner + "/" + serverId, ignored -> new CopyOnWriteArrayList<>());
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
}
