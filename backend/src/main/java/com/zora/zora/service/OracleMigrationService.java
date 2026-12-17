package com.zora.zora.service;

import com.zora.zora.database.oracle.connection.OracleDatabaseService;
import com.zora.zora.database.oracle.datapump.OracleDataPumpService;
import com.zora.zora.database.oracle.datapump.dto.*;
import com.zora.zora.database.oracle.datapump.enums.*;
import com.zora.zora.model.DataPumpDirectory;
import com.zora.zora.util.OracleValidationUtil;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;

import java.sql.*;
import java.util.*;

@Service
public class OracleMigrationService {
    private final OracleConnectionManager connections;
    private final Validator validator;
    public OracleMigrationService(OracleConnectionManager connections, Validator validator) {
        this.connections = connections; this.validator = validator;
    }

    public record Input(String serverId, PumpOperation operation, PumpMode mode, String jobName, String directory,
                        List<String> dumpFiles, String logFile, List<String> schemas, List<String> tables,
                        List<String> tablespaces, Integer parallel, PumpContent content, PumpCompression compression,
                        TableExistsAction tableExistsAction, List<SchemaRemap> schemaRemaps,
                        List<TablespaceRemap> tablespaceRemaps, List<TableRemap> tableRemaps,
                        Boolean fullTransportable, List<String> datafiles, String container) {}
    public record Job(String jobName, String ownerName, String operation, String mode, String state, Integer degree) {}
    public record Datafile(String tablespace, String path, String status, String bytes) {}
    public record Inventory(String container, List<DataPumpDirectory> directories, List<Datafile> datafiles, List<Job> jobs) {}
    public record SchemaReport(String schema, int tables, int views, int procedures, List<String> invalidObjects, List<String> privileges) {}
    public record CloneInput(String serverId, String source, String target, String sourcePath, String targetPath, Boolean openAfterCreate) {}

    private Connection open(UUID owner, String id, String container) throws SQLException {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Select an Oracle server explicitly.");
        return connections.openConnection(connections.requireConnection(owner, id), 60, container);
    }
    private OracleDataPumpService pump(Connection connection) { return new OracleDataPumpService(new OracleDatabaseService(connection), validator); }
    private static <T> List<T> list(List<T> values) { return values == null ? List.of() : values; }
    private static boolean physical(Input i) { return i.mode() == PumpMode.TRANSPORTABLE || Boolean.TRUE.equals(i.fullTransportable()); }
    private DataPumpExportRequest export(Input i) {
        if (list(i.dumpFiles()).size() != 1) throw new IllegalArgumentException("Export requires one dump filename (use %U for parallel dump files).");
        return new DataPumpExportRequest(i.jobName(), i.mode(), i.directory(), i.dumpFiles().getFirst(), i.logFile(),
                list(i.schemas()), list(i.tables()), list(i.tablespaces()), i.parallel() == null ? 1 : i.parallel(),
                i.content() == null ? PumpContent.ALL : i.content(), i.compression() == null ? PumpCompression.NONE : i.compression(), false);
    }
    private DataPumpImportRequest imports(Input i) {
        return new DataPumpImportRequest(i.jobName(), i.mode(), i.directory(), list(i.dumpFiles()), i.logFile(),
                list(i.schemas()), list(i.tables()), list(i.tablespaces()), i.parallel() == null ? 1 : i.parallel(),
                i.content() == null ? PumpContent.ALL : i.content(), i.tableExistsAction() == null ? TableExistsAction.SKIP : i.tableExistsAction(),
                list(i.schemaRemaps()), list(i.tablespaceRemaps()), list(i.tableRemaps()));
    }
    private void validate(Input i) {
        if (i == null || i.operation() == null || i.mode() == null || i.serverId() == null || i.serverId().isBlank()) throw new IllegalArgumentException("Choose a server, operation and mode.");
        if (Boolean.TRUE.equals(i.fullTransportable()) && i.mode() != PumpMode.FULL) throw new IllegalArgumentException("Full transport requires FULL mode.");
        if (i.parallel() != null && (i.parallel() < 1 || i.parallel() > 16)) throw new IllegalArgumentException("Parallelism must be between 1 and 16.");
        if (physical(i)) {
            if ((i.parallel() != null && i.parallel() != 1) || (i.content() != null && i.content() != PumpContent.ALL)
                    || (i.compression() != null && i.compression() != PumpCompression.NONE)
                    || (i.tableExistsAction() != null && i.tableExistsAction() != TableExistsAction.SKIP)
                    || !list(i.schemaRemaps()).isEmpty() || !list(i.tablespaceRemaps()).isEmpty() || !list(i.tableRemaps()).isEmpty())
                throw new IllegalArgumentException("Physical migration requires parallelism 1, ALL content, SKIP and no compression or remapping.");
            if (i.operation() == PumpOperation.IMPORT && (list(i.datafiles()).isEmpty() || list(i.datafiles()).stream().anyMatch(p -> !absolutePath(p))
                    || new HashSet<>(i.datafiles()).size() != i.datafiles().size())) throw new IllegalArgumentException("Enter distinct absolute destination datafile paths.");
        } else if (!list(i.datafiles()).isEmpty()) throw new IllegalArgumentException("Datafiles are only valid for physical migration.");
        if (i.operation() == PumpOperation.EXPORT && !list(i.datafiles()).isEmpty()) throw new IllegalArgumentException("Export uses source manifest, not destination paths.");
        Object request = i.operation() == PumpOperation.EXPORT ? export(i) : imports(i);
        var errors = validator.validate(request);
        if (!errors.isEmpty()) throw new IllegalArgumentException(errors.stream().map(e -> e.getPropertyPath() + ": " + e.getMessage()).sorted().reduce((a,b) -> a + "; " + b).orElse("Invalid migration options"));
        if (i.mode() == PumpMode.TABLE && list(i.tables()).stream().map(t -> t.split("\\.", 2)[0]).distinct().count() > 1)
            throw new IllegalArgumentException("Table mode supports one source schema per job.");
    }
    static boolean absolutePath(String p) {
        return p != null && p.length() <= 1024 && !p.contains("..") && !p.chars().anyMatch(Character::isISOControl)
                && (p.startsWith("/") || p.matches("^[A-Za-z]:[\\\\/].+"));
    }

    public String preview(UUID owner, Input i) {
        validate(i);
        var server = connections.requireConnection(owner, i.serverId()).server();
        if (i.container() != null) {
            OracleConnectionManager.validateContainer(i.container());
            if ("CDB$ROOT".equals(i.container())) throw new IllegalArgumentException("Choose an application PDB for Data Pump.");
        }
        var plan = new StringBuilder("Oracle Data Pump execution plan (not a shell command)\n")
                .append(i.operation()).append(" on ").append(server.name()).append(" / ").append(server.host()).append(':').append(server.port())
                .append('/').append(server.serviceName()).append("\nContainer: ").append(i.container() == null ? "Registered service" : i.container()).append("\nMode: ").append(i.mode()).append(Boolean.TRUE.equals(i.fullTransportable()) ? " + TRANSPORTABLE=ALWAYS" : "")
                .append("\nJob: ").append(i.jobName()).append("\nDirectory: ").append(i.directory()).append("\nDump: ").append(i.dumpFiles())
                .append("\nLog: ").append(i.logFile()).append("\nSchemas: ").append(list(i.schemas())).append("\nTables: ").append(list(i.tables()))
                .append("\nTablespaces: ").append(list(i.tablespaces())).append("\nContent: ").append(i.content() == null ? "ALL" : i.content())
                .append("\nParallel: ").append(i.parallel() == null ? 1 : i.parallel());
        if (i.operation() == PumpOperation.EXPORT) plan.append("\nCompression: ").append(i.compression() == null ? "NONE" : i.compression()).append("\nExisting dump files will not be overwritten.");
        else plan.append("\nExisting table action: ").append(i.tableExistsAction() == null ? "SKIP" : i.tableExistsAction())
                .append("\nSchema remaps: ").append(list(i.schemaRemaps())).append("\nTablespace remaps: ").append(list(i.tablespaceRemaps()))
                .append("\nTable remaps: ").append(list(i.tableRemaps())).append(i.mode() == PumpMode.FULL && !physical(i) ? "\nTablespaces must already exist on destination (tablespace DDL excluded)." : "");
        if (physical(i)) plan.append("\nPhysical migration: source tablespaces must be read-only; copy dump and datafiles separately, verify platform compatibility and checksums.\nDestination datafiles: ").append(list(i.datafiles()));
        return plan.toString();
    }

    public Job start(UUID owner, Input i, boolean confirmed) throws SQLException {
        validate(i);
        if (!confirmed) throw new IllegalArgumentException("Review and confirm the migration plan first.");
        try (Connection connection = open(owner, i.serverId(), i.container())) {
            requirePdb(connection);
            if (physical(i) && i.operation() == PumpOperation.IMPORT) {
                try (var check = connection.prepareStatement("SELECT 1 FROM DBA_DATA_FILES WHERE FILE_NAME = ?")) {
                    for (String path : i.datafiles()) { check.setString(1, path); try (var rows = check.executeQuery()) {
                        if (rows.next()) throw new IllegalArgumentException("Destination datafile is already registered: " + path);
                    } }
                }
            }
            var service = pump(connection);
            DataPumpJobReference ref = i.operation() == PumpOperation.EXPORT
                    ? service.startExport(export(i), Boolean.TRUE.equals(i.fullTransportable()))
                    : service.startImport(imports(i), confirmed, Boolean.TRUE.equals(i.fullTransportable()), list(i.datafiles()));
            return new Job(ref.jobName(), ref.ownerName(), ref.operation().name(), ref.mode().name(), "STARTED", null);
        }
    }

    public Inventory inventory(UUID owner, String id, String selectedContainer) throws SQLException {
        try (Connection c = open(owner, id, selectedContainer)) {
            String container = container(c);
            List<DataPumpDirectory> directories = new ArrayList<>();
            List<Datafile> files = new ArrayList<>();
            try (var s = c.createStatement(); var r = s.executeQuery("SELECT DIRECTORY_NAME, DIRECTORY_PATH, OWNER FROM ALL_DIRECTORIES WHERE DIRECTORY_PATH IS NOT NULL ORDER BY DIRECTORY_NAME")) {
                while (r.next()) directories.add(new DataPumpDirectory(r.getString(1), r.getString(2), r.getString(3)));
            }
            try (var s = c.createStatement(); var r = s.executeQuery("SELECT F.TABLESPACE_NAME,F.FILE_NAME,T.STATUS,F.BYTES FROM DBA_DATA_FILES F JOIN DBA_TABLESPACES T ON T.TABLESPACE_NAME=F.TABLESPACE_NAME WHERE T.CONTENTS='PERMANENT' AND T.TABLESPACE_NAME NOT IN ('SYSTEM','SYSAUX') ORDER BY F.TABLESPACE_NAME,F.FILE_NAME")) {
                while (r.next()) files.add(new Datafile(r.getString(1), r.getString(2), r.getString(3), r.getString(4)));
            }
            var jobs = pump(c).listJobs().stream().map(j -> new Job(j.jobName(), j.ownerName(), j.operation().name(), j.mode().name(), j.state().name(), j.degree())).toList();
            return new Inventory(container, directories, files, jobs);
        }
    }
    public boolean jobAction(UUID owner, String id, String selectedContainer, String jobOwner, String name, boolean restart) throws SQLException {
        try (Connection c = open(owner, id, selectedContainer)) {
            requirePdb(c);
            if (restart) pump(c).restartJob(jobOwner, name); else pump(c).stopJob(jobOwner, name, false);
            return true;
        }
    }
    public boolean directory(UUID owner, String id, String selectedContainer, String name, String path, boolean drop) throws SQLException {
        String safe = OracleValidationUtil.validateIdentifier(name, "Directory");
        if (!drop && !absolutePath(path)) throw new IllegalArgumentException("Enter an absolute Oracle host directory path.");
        try (Connection c = open(owner, id, selectedContainer); Statement s = c.createStatement()) {
            requirePdb(c);
            s.setQueryTimeout(30);
            s.execute(drop ? "DROP DIRECTORY " + safe : "CREATE DIRECTORY " + safe + " AS '" + OracleValidationUtil.escapeSingleQuotes(path) + "'");
            return true;
        }
    }
    public boolean tablespaceState(UUID owner, String id, String selectedContainer, String name, boolean readOnly, boolean confirmed) throws SQLException {
        if (!confirmed) throw new IllegalArgumentException("Confirm the tablespace state change.");
        String safe = OracleValidationUtil.validateIdentifier(name, "Tablespace");
        try (Connection c = open(owner, id, selectedContainer)) {
            requirePdb(c);
            try (var check = c.prepareStatement("SELECT 1 FROM DBA_TABLESPACES WHERE TABLESPACE_NAME=? AND CONTENTS='PERMANENT' AND TABLESPACE_NAME NOT IN ('SYSTEM','SYSAUX')")) {
                check.setString(1, safe); try(var r = check.executeQuery()) { if(!r.next()) throw new IllegalArgumentException("Only permanent user tablespaces may be changed."); }
            }
            try(var statement = c.createStatement()) { statement.setQueryTimeout(60); statement.execute("ALTER TABLESPACE " + safe + (readOnly ? " READ ONLY" : " READ WRITE")); }
            return true;
        }
    }
    private String container(Connection c) throws SQLException {
        return OracleConnectionManager.currentContainer(c);
    }
    private void requirePdb(Connection c) throws SQLException {
        if (Set.of("CDB$ROOT", "PDB$SEED").contains(container(c))) throw new IllegalArgumentException("Select a writable PDB service, not the CDB root or seed, for Data Pump and verification.");
    }
    public String clonePreview(UUID owner, CloneInput i) {
        if (i == null || i.serverId() == null || i.serverId().isBlank()) throw new IllegalArgumentException("Select the CDB root server explicitly.");
        connections.requireConnection(owner, i.serverId());
        String source = OracleValidationUtil.validateIdentifier(i.source(), "Source PDB"), target = OracleValidationUtil.validateIdentifier(i.target(), "Target PDB");
        if (source.equals(target) || Set.of("CDB$ROOT", "PDB$SEED").contains(target) || "CDB$ROOT".equals(source)) throw new IllegalArgumentException("Choose distinct valid PDB names.");
        boolean paths = i.sourcePath() != null && !i.sourcePath().isBlank() || i.targetPath() != null && !i.targetPath().isBlank();
        if (paths && (!absolutePath(i.sourcePath()) || !absolutePath(i.targetPath()) || i.sourcePath().equals(i.targetPath()) || i.targetPath().startsWith(i.sourcePath()) || i.sourcePath().startsWith(i.targetPath()))) throw new IllegalArgumentException("Use distinct, non-overlapping absolute source and target file paths.");
        String sql = "CREATE PLUGGABLE DATABASE " + target + " FROM " + source;
        if (paths) sql += " FILE_NAME_CONVERT = ('" + OracleValidationUtil.escapeSingleQuotes(i.sourcePath()) + "', '" + OracleValidationUtil.escapeSingleQuotes(i.targetPath()) + "')";
        return sql + (Boolean.TRUE.equals(i.openAfterCreate()) ? ";\nALTER PLUGGABLE DATABASE " + target + " OPEN READ WRITE" : "");
    }
    public String clonePdb(UUID owner, CloneInput i, boolean confirmed) throws SQLException {
        if (!confirmed) throw new IllegalArgumentException("Confirm the clone plan.");
        String sql = clonePreview(owner, i);
        try (Connection c = open(owner, i.serverId(), "CDB$ROOT"); Statement s = c.createStatement()) {
            if (!"CDB$ROOT".equals(container(c))) throw new IllegalArgumentException("Cloning requires the CDB root service.");
            s.setQueryTimeout(120);
            String[] commands = sql.split(";\\n", 2);
            s.execute(commands[0]);
            if (commands.length > 1) try { s.execute(commands[1]); } catch (SQLException e) { return "PDB created, but opening failed: ORA-" + e.getErrorCode() + ". Inspect the PDB before retrying."; }
            return "PDB cloned successfully.";
        }
    }
    public SchemaReport verify(UUID owner, String id, String selectedContainer, String schema) throws SQLException {
        String safe = OracleValidationUtil.validateIdentifier(schema, "Schema");
        try (Connection c = open(owner, id, selectedContainer)) {
            requirePdb(c);
            try (var s = c.prepareStatement("SELECT 1 FROM DBA_USERS WHERE USERNAME = ?")) { s.setString(1, safe); try (var r = s.executeQuery()) { if (!r.next()) throw new IllegalArgumentException("Schema not found: " + safe); } }
            int tables = 0, views = 0, procedures = 0;
            List<String> invalid = new ArrayList<>(), grants = new ArrayList<>();
            try (var s = c.prepareStatement("SELECT OBJECT_TYPE, OBJECT_NAME, STATUS FROM DBA_OBJECTS WHERE OWNER=? ORDER BY OBJECT_TYPE,OBJECT_NAME")) {
                s.setString(1, safe); try (var r = s.executeQuery()) { while(r.next()) { String type = r.getString(1); if ("TABLE".equals(type)) tables++; if ("VIEW".equals(type)) views++; if ("PROCEDURE".equals(type)) procedures++; if ("INVALID".equals(r.getString(3))) invalid.add(type + " " + r.getString(2)); } }
            }
            for (String q : List.of("SELECT 'SYSTEM: '||PRIVILEGE FROM DBA_SYS_PRIVS WHERE GRANTEE=?", "SELECT 'ROLE: '||GRANTED_ROLE FROM DBA_ROLE_PRIVS WHERE GRANTEE=?", "SELECT 'OBJECT: '||OWNER||'.'||TABLE_NAME||' '||PRIVILEGE FROM DBA_TAB_PRIVS WHERE GRANTEE=?")) {
                try (var s = c.prepareStatement(q)) { s.setString(1, safe); try(var r = s.executeQuery()) { while(r.next()) grants.add(r.getString(1)); } }
            }
            return new SchemaReport(safe, tables, views, procedures, List.copyOf(invalid), grants.stream().distinct().sorted().toList());
        }
    }
    public SchemaReport recompile(UUID owner, String id, String selectedContainer, String schema, boolean confirmed) throws SQLException {
        if (!confirmed) throw new IllegalArgumentException("Confirm recompilation.");
        String safe = OracleValidationUtil.validateIdentifier(schema, "Schema");
        try (Connection c = open(owner, id, selectedContainer)) {
            requirePdb(c);
            try(var s = c.prepareStatement("SELECT 1 FROM DBA_USERS WHERE USERNAME=? AND ORACLE_MAINTAINED='N' AND COMMON='NO'")) {
                s.setString(1, safe); try(var r = s.executeQuery()) { if (!r.next()) throw new IllegalArgumentException("Only local, non-Oracle-maintained schemas may be recompiled."); }
            }
            try(var s = c.prepareCall("BEGIN DBMS_UTILITY.COMPILE_SCHEMA(schema => ?, compile_all => FALSE); END;")) { s.setString(1, safe); s.setQueryTimeout(120); s.execute(); }
        }
        return verify(owner, id, selectedContainer, safe);
    }
}
