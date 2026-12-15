package com.zora.zora.service;

import com.zora.zora.dto.DataPumpExportInput;
import com.zora.zora.dto.DataPumpImportInput;
import com.zora.zora.dto.SchemaRemapInput;
import com.zora.zora.model.DataPumpDirectory;
import com.zora.zora.model.DataPumpJob;
import com.zora.zora.model.DataPumpJobStatus;
import com.zora.zora.model.SqlPreview;
import com.zora.zora.util.OracleValidationUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service for Oracle DataPump operations (export/import).
 * Uses OracleConnectionManager for connection management.
 */
@Service
public class DataPumpService {

    private static final int QUERY_TIMEOUT_SECONDS = 30;

    private final OracleConnectionManager connectionManager;
    private final ConcurrentHashMap<String, DataPumpJob> jobs = new ConcurrentHashMap<>();

    @Autowired
    public DataPumpService(OracleConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
    }

    // ==================== Directory Management ====================

    public DataPumpDirectory createDirectory(UUID owner, String name, String path) throws SQLException {
        String safeName = OracleValidationUtil.validateIdentifier(name, "Directory name");
        OracleValidationUtil.validateNotBlank(path, "Directory path");

        String sqlCommand = "CREATE DIRECTORY " + safeName + " AS '" + 
                OracleValidationUtil.escapeSingleQuotes(path) + "'";

        OracleConnectionManager.RegisteredConnection registered = connectionManager.requireConnection(owner, null);

        try (Connection connection = connectionManager.openConnection(registered, QUERY_TIMEOUT_SECONDS);
             Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            statement.execute(sqlCommand);
        }

        return new DataPumpDirectory(safeName, path, registered.username());
    }

    public List<DataPumpDirectory> listDirectories(UUID owner) throws SQLException {
        String sql = """
                SELECT DIRECTORY_NAME, DIRECTORY_PATH, OWNER
                FROM DBA_DIRECTORIES
                ORDER BY DIRECTORY_NAME
                """;

        List<DataPumpDirectory> directories = new ArrayList<>();

        try (Connection connection = connectionManager.openConnection(owner, QUERY_TIMEOUT_SECONDS);
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {

            while (result.next()) {
                directories.add(new DataPumpDirectory(
                        result.getString("DIRECTORY_NAME"),
                        result.getString("DIRECTORY_PATH"),
                        result.getString("OWNER")
                ));
            }
        }

        return List.copyOf(directories);
    }

    public void dropDirectory(UUID owner, String name) throws SQLException {
        String safeName = OracleValidationUtil.validateIdentifier(name, "Directory name");
        String sql = "DROP DIRECTORY " + safeName;

        try (Connection connection = connectionManager.openConnection(owner, QUERY_TIMEOUT_SECONDS);
             Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            statement.execute(sql);
        }
    }

    // ==================== Export Operations ====================

    public DataPumpJob startExport(UUID owner, DataPumpExportInput input) {
        if (input == null) {
            throw new IllegalArgumentException("Export DataPump operation details cannot be null.");
        }

        String jobName = OracleValidationUtil.validateIdentifier(input.jobName(), "Job name");
        String directory = OracleValidationUtil.validateIdentifier(input.directoryName(), "Directory name");
        String dumpFile = OracleValidationUtil.validateFileName(input.dumpFileName(), "Dump file name");
        String logFile = OracleValidationUtil.validateFileName(input.logFileName(), "Log file name");
        String mode = validateExportMode(input.mode());

        String jobId = UUID.randomUUID().toString();

        try {
            OracleConnectionManager.RegisteredConnection registered = connectionManager.requireConnection(owner, null);

            try (Connection connection = connectionManager.openConnection(registered, QUERY_TIMEOUT_SECONDS)) {
                // Open DataPump job
                int handle = openDataPumpJob(connection, "EXPORT", mode, jobName);

                // Add dump file
                addDumpFile(connection, handle, dumpFile, directory);

                // Add log file
                addLogFile(connection, handle, logFile, directory);

                // Add schema or table filters
                if (input.schemas() != null && !input.schemas().isEmpty()) {
                    for (String schema : input.schemas()) {
                        String safeSchema = OracleValidationUtil.validateIdentifier(schema, "Schema name");
                        addSchemaFilter(connection, handle, safeSchema);
                    }
                }

                if (input.tables() != null && !input.tables().isEmpty()) {
                    for (String table : input.tables()) {
                        String safeTable = OracleValidationUtil.validateIdentifier(table, "Table name");
                        addTableFilter(connection, handle, safeTable);
                    }
                }

                // Set parallelism if specified
                if (input.parallelism() != null && input.parallelism() > 0) {
                    setParallelism(connection, handle, input.parallelism());
                }

                // Start the job
                startDataPumpJob(connection, handle);

                // Detach from the job
                detachJob(connection, handle);

                DataPumpJob job = new DataPumpJob(
                        jobId,
                        jobName,
                        "EXPORT",
                        "EXECUTING",
                        mode,
                        registered.username(),
                        Instant.now().toString(),
                        null,
                        null
                );

                jobs.put(owner + "/" + jobId, job);
                return job;
            }
        } catch (SQLException | IllegalArgumentException exception) {
            String message = exception.getMessage() == null
                    ? exception.getClass().getSimpleName()
                    : exception.getMessage();

            DataPumpJob job = new DataPumpJob(
                    jobId,
                    jobName,
                    "EXPORT",
                    "FAILED",
                    mode,
                    null,
                    Instant.now().toString(),
                    Instant.now().toString(),
                    message
            );

            jobs.put(owner + "/" + jobId, job);
            return job;
        }
    }

    public SqlPreview getExportPreview(DataPumpExportInput input) {
        if (input == null) {
            throw new IllegalArgumentException("Export input is required.");
        }

        String jobName = OracleValidationUtil.validateIdentifier(input.jobName(), "Job name");
        String directory = OracleValidationUtil.validateIdentifier(input.directoryName(), "Directory name");
        String mode = validateExportMode(input.mode());

        StringBuilder preview = new StringBuilder();
        preview.append("-- DataPump Export Operation\n");
        preview.append("-- Job Name: ").append(jobName).append("\n");
        preview.append("-- Mode: ").append(mode).append("\n");
        preview.append("-- Directory: ").append(directory).append("\n");
        preview.append("-- Dump File: ").append(input.dumpFileName()).append("\n");
        preview.append("-- Log File: ").append(input.logFileName()).append("\n\n");

        preview.append("DECLARE\n");
        preview.append("  h1 NUMBER;\n");
        preview.append("BEGIN\n");
        preview.append("  h1 := DBMS_DATAPUMP.OPEN(\n");
        preview.append("    operation => 'EXPORT',\n");
        preview.append("    job_mode  => '").append(mode).append("',\n");
        preview.append("    job_name  => '").append(jobName).append("'\n");
        preview.append("  );\n\n");

        preview.append("  DBMS_DATAPUMP.ADD_FILE(\n");
        preview.append("    handle    => h1,\n");
        preview.append("    filename  => '").append(input.dumpFileName()).append("',\n");
        preview.append("    directory => '").append(directory).append("',\n");
        preview.append("    filetype  => DBMS_DATAPUMP.KU$_FILE_TYPE_DUMP_FILE\n");
        preview.append("  );\n\n");

        preview.append("  DBMS_DATAPUMP.ADD_FILE(\n");
        preview.append("    handle    => h1,\n");
        preview.append("    filename  => '").append(input.logFileName()).append("',\n");
        preview.append("    directory => '").append(directory).append("',\n");
        preview.append("    filetype  => DBMS_DATAPUMP.KU$_FILE_TYPE_LOG_FILE\n");
        preview.append("  );\n\n");

        if (input.schemas() != null && !input.schemas().isEmpty()) {
            preview.append("  DBMS_DATAPUMP.METADATA_FILTER(\n");
            preview.append("    handle => h1,\n");
            preview.append("    name   => 'SCHEMA_EXPR',\n");
            preview.append("    value  => 'IN (");
            preview.append(String.join(",", input.schemas().stream()
                    .map(s -> "''%s''".formatted(s))
                    .toList()));
            preview.append(")'\n");
            preview.append("  );\n\n");
        }

        preview.append("  DBMS_DATAPUMP.START_JOB(h1);\n");
        preview.append("END;\n");

        return new SqlPreview(preview.toString());
    }

    // ==================== Import Operations ====================

    public DataPumpJob startImport(UUID owner, DataPumpImportInput input) {
        if (input == null) {
            throw new IllegalArgumentException("Import DataPump operation details cannot be null.");
        }

        String jobName = OracleValidationUtil.validateIdentifier(input.jobName(), "Job name");
        String directory = OracleValidationUtil.validateIdentifier(input.directoryName(), "Directory name");
        String dumpFile = OracleValidationUtil.validateFileName(input.dumpFileName(), "Dump file name");
        String logFile = OracleValidationUtil.validateFileName(input.logFileName(), "Log file name");

        String jobId = UUID.randomUUID().toString();

        try {
            OracleConnectionManager.RegisteredConnection registered = connectionManager.requireConnection(owner, null);

            try (Connection connection = connectionManager.openConnection(registered, QUERY_TIMEOUT_SECONDS)) {
                // Open DataPump job
                int handle = openDataPumpJob(connection, "IMPORT", "SCHEMA", jobName);

                // Add dump file
                addDumpFile(connection, handle, dumpFile, directory);

                // Add log file
                addLogFile(connection, handle, logFile, directory);

                // Add schema filters
                if (input.schemas() != null && !input.schemas().isEmpty()) {
                    for (String schema : input.schemas()) {
                        String safeSchema = OracleValidationUtil.validateIdentifier(schema, "Schema name");
                        addSchemaFilter(connection, handle, safeSchema);
                    }
                }

                // Add remap schema if specified
                if (input.remapSchema() != null && !input.remapSchema().isEmpty()) {
                    for (SchemaRemapInput remap : input.remapSchema()) {
                        String fromSchema = OracleValidationUtil.validateIdentifier(remap.from(), "Source schema");
                        String toSchema = OracleValidationUtil.validateIdentifier(remap.to(), "Target schema");
                        remapSchema(connection, handle, fromSchema, toSchema);
                    }
                }

                // Set parallelism if specified
                if (input.parallelism() != null && input.parallelism() > 0) {
                    setParallelism(connection, handle, input.parallelism());
                }

                // Start the job
                startDataPumpJob(connection, handle);

                // Detach from the job
                detachJob(connection, handle);

                DataPumpJob job = new DataPumpJob(
                        jobId,
                        jobName,
                        "IMPORT",
                        "EXECUTING",
                        "SCHEMA",
                        registered.username(),
                        Instant.now().toString(),
                        null,
                        null
                );

                jobs.put(owner + "/" + jobId, job);
                return job;
            }
        } catch (SQLException | IllegalArgumentException exception) {
            String message = exception.getMessage() == null
                    ? exception.getClass().getSimpleName()
                    : exception.getMessage();

            DataPumpJob job = new DataPumpJob(
                    jobId,
                    jobName,
                    "IMPORT",
                    "FAILED",
                    "SCHEMA",
                    null,
                    Instant.now().toString(),
                    Instant.now().toString(),
                    message
            );

            jobs.put(owner + "/" + jobId, job);
            return job;
        }
    }

    public SqlPreview getImportPreview(DataPumpImportInput input) {
        if (input == null) {
            throw new IllegalArgumentException("Import input is required.");
        }

        String jobName = OracleValidationUtil.validateIdentifier(input.jobName(), "Job name");
        String directory = OracleValidationUtil.validateIdentifier(input.directoryName(), "Directory name");

        StringBuilder preview = new StringBuilder();
        preview.append("-- DataPump Import Operation\n");
        preview.append("-- Job Name: ").append(jobName).append("\n");
        preview.append("-- Directory: ").append(directory).append("\n");
        preview.append("-- Dump File: ").append(input.dumpFileName()).append("\n");
        preview.append("-- Log File: ").append(input.logFileName()).append("\n\n");

        preview.append("DECLARE\n");
        preview.append("  h1 NUMBER;\n");
        preview.append("BEGIN\n");
        preview.append("  h1 := DBMS_DATAPUMP.OPEN(\n");
        preview.append("    operation => 'IMPORT',\n");
        preview.append("    job_mode  => 'SCHEMA',\n");
        preview.append("    job_name  => '").append(jobName).append("'\n");
        preview.append("  );\n\n");

        preview.append("  DBMS_DATAPUMP.ADD_FILE(\n");
        preview.append("    handle    => h1,\n");
        preview.append("    filename  => '").append(input.dumpFileName()).append("',\n");
        preview.append("    directory => '").append(directory).append("',\n");
        preview.append("    filetype  => DBMS_DATAPUMP.KU$_FILE_TYPE_DUMP_FILE\n");
        preview.append("  );\n\n");

        preview.append("  DBMS_DATAPUMP.ADD_FILE(\n");
        preview.append("    handle    => h1,\n");
        preview.append("    filename  => '").append(input.logFileName()).append("',\n");
        preview.append("    directory => '").append(directory).append("',\n");
        preview.append("    filetype  => DBMS_DATAPUMP.KU$_FILE_TYPE_LOG_FILE\n");
        preview.append("  );\n\n");

        if (input.schemas() != null && !input.schemas().isEmpty()) {
            preview.append("  DBMS_DATAPUMP.METADATA_FILTER(\n");
            preview.append("    handle => h1,\n");
            preview.append("    name   => 'SCHEMA_EXPR',\n");
            preview.append("    value  => 'IN (");
            preview.append(String.join(",", input.schemas().stream()
                    .map(s -> "''%s''".formatted(s))
                    .toList()));
            preview.append(")'\n");
            preview.append("  );\n\n");
        }

        if (input.remapSchema() != null && !input.remapSchema().isEmpty()) {
            for (SchemaRemapInput remap : input.remapSchema()) {
                preview.append("  DBMS_DATAPUMP.METADATA_REMAP(\n");
                preview.append("    handle    => h1,\n");
                preview.append("    name      => 'REMAP_SCHEMA',\n");
                preview.append("    old_value => '").append(remap.from()).append("',\n");
                preview.append("    value     => '").append(remap.to()).append("'\n");
                preview.append("  );\n\n");
            }
        }

        preview.append("  DBMS_DATAPUMP.START_JOB(h1);\n");
        preview.append("END;\n");

        return new SqlPreview(preview.toString());
    }

    // ==================== Job Management ====================

    public List<DataPumpJob> listJobs(UUID owner) throws SQLException {
        String sql = """
                SELECT OWNER_NAME, JOB_NAME, OPERATION, JOB_MODE, STATE, DEGREE
                FROM DBA_DATAPUMP_JOBS
                ORDER BY JOB_NAME
                """;

        List<DataPumpJob> jobList = new ArrayList<>();

        try (Connection connection = connectionManager.openConnection(owner, QUERY_TIMEOUT_SECONDS);
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {

            while (result.next()) {
                jobList.add(new DataPumpJob(
                        UUID.randomUUID().toString(),
                        result.getString("JOB_NAME"),
                        result.getString("OPERATION"),
                        result.getString("STATE"),
                        result.getString("JOB_MODE"),
                        result.getString("OWNER_NAME"),
                        null,
                        null,
                        null
                ));
            }
        }

        return List.copyOf(jobList);
    }

    public DataPumpJobStatus getJobStatus(UUID owner, String jobName) throws SQLException {
        String safeName = OracleValidationUtil.validateIdentifier(jobName, "Job name");

        String sql = """
                SELECT STATE, DEGREE
                FROM DBA_DATAPUMP_JOBS
                WHERE JOB_NAME = ?
                """;

        try (Connection connection = connectionManager.openConnection(owner, QUERY_TIMEOUT_SECONDS);
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, safeName);

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return new DataPumpJobStatus(
                            safeName,
                            result.getString("STATE"),
                            null,
                            null,
                            List.of()
                    );
                } else {
                    throw new IllegalArgumentException("Job not found: " + jobName);
                }
            }
        }
    }

    public void stopJob(UUID owner, String jobName) throws SQLException {
        String safeName = OracleValidationUtil.validateIdentifier(jobName, "Job name");

        String plsql = """
                DECLARE
                  h1 NUMBER;
                BEGIN
                  h1 := DBMS_DATAPUMP.ATTACH(?, USER);
                  DBMS_DATAPUMP.STOP_JOB(h1);
                END;
                """;

        try (Connection connection = connectionManager.openConnection(owner, QUERY_TIMEOUT_SECONDS);
             CallableStatement statement = connection.prepareCall(plsql)) {

            statement.setString(1, safeName);
            statement.execute();
        }
    }

    public DataPumpJob getJob(UUID owner, String id) {
        DataPumpJob job = jobs.get(owner + "/" + id);
        if (job == null) {
            throw new IllegalArgumentException("DataPump job not found: " + id);
        }
        return job;
    }

    // ==================== PL/SQL Helper Methods ====================

    private int openDataPumpJob(Connection connection, String operation, String jobMode, String jobName)
            throws SQLException {
        String plsql = """
                DECLARE
                  h1 NUMBER;
                BEGIN
                  h1 := DBMS_DATAPUMP.OPEN(
                    operation => ?,
                    job_mode  => ?,
                    job_name  => ?
                  );
                  ? := h1;
                END;
                """;

        try (CallableStatement statement = connection.prepareCall(plsql)) {
            statement.setString(1, operation);
            statement.setString(2, jobMode);
            statement.setString(3, jobName);
            statement.registerOutParameter(4, Types.INTEGER);
            statement.execute();
            return statement.getInt(4);
        }
    }

    private void addDumpFile(Connection connection, int handle, String fileName, String directory)
            throws SQLException {
        String plsql = """
                BEGIN
                  DBMS_DATAPUMP.ADD_FILE(
                    handle    => ?,
                    filename  => ?,
                    directory => ?,
                    filetype  => DBMS_DATAPUMP.KU$_FILE_TYPE_DUMP_FILE
                  );
                END;
                """;

        try (CallableStatement statement = connection.prepareCall(plsql)) {
            statement.setInt(1, handle);
            statement.setString(2, fileName);
            statement.setString(3, directory);
            statement.execute();
        }
    }

    private void addLogFile(Connection connection, int handle, String fileName, String directory)
            throws SQLException {
        String plsql = """
                BEGIN
                  DBMS_DATAPUMP.ADD_FILE(
                    handle    => ?,
                    filename  => ?,
                    directory => ?,
                    filetype  => DBMS_DATAPUMP.KU$_FILE_TYPE_LOG_FILE
                  );
                END;
                """;

        try (CallableStatement statement = connection.prepareCall(plsql)) {
            statement.setInt(1, handle);
            statement.setString(2, fileName);
            statement.setString(3, directory);
            statement.execute();
        }
    }

    private void addSchemaFilter(Connection connection, int handle, String schema)
            throws SQLException {
        String plsql = """
                BEGIN
                  DBMS_DATAPUMP.METADATA_FILTER(
                    handle => ?,
                    name   => 'SCHEMA_EXPR',
                    value  => 'IN (''' || ? || ''')'
                  );
                END;
                """;

        try (CallableStatement statement = connection.prepareCall(plsql)) {
            statement.setInt(1, handle);
            statement.setString(2, schema);
            statement.execute();
        }
    }

    private void addTableFilter(Connection connection, int handle, String table)
            throws SQLException {
        String plsql = """
                BEGIN
                  DBMS_DATAPUMP.METADATA_FILTER(
                    handle => ?,
                    name   => 'NAME_EXPR',
                    value  => 'IN (''' || ? || ''')'
                  );
                END;
                """;

        try (CallableStatement statement = connection.prepareCall(plsql)) {
            statement.setInt(1, handle);
            statement.setString(2, table);
            statement.execute();
        }
    }

    private void setParallelism(Connection connection, int handle, int degree)
            throws SQLException {
        String plsql = """
                BEGIN
                  DBMS_DATAPUMP.SET_PARALLEL(
                    handle => ?,
                    degree => ?
                  );
                END;
                """;

        try (CallableStatement statement = connection.prepareCall(plsql)) {
            statement.setInt(1, handle);
            statement.setInt(2, degree);
            statement.execute();
        }
    }

    private void startDataPumpJob(Connection connection, int handle)
            throws SQLException {
        String plsql = """
                BEGIN
                  DBMS_DATAPUMP.START_JOB(?);
                END;
                """;

        try (CallableStatement statement = connection.prepareCall(plsql)) {
            statement.setInt(1, handle);
            statement.execute();
        }
    }

    private void detachJob(Connection connection, int handle)
            throws SQLException {
        String plsql = """
                BEGIN
                  DBMS_DATAPUMP.DETACH(?);
                END;
                """;

        try (CallableStatement statement = connection.prepareCall(plsql)) {
            statement.setInt(1, handle);
            statement.execute();
        }
    }

    private void remapSchema(Connection connection, int handle, String fromSchema, String toSchema)
            throws SQLException {
        String plsql = """
                BEGIN
                  DBMS_DATAPUMP.METADATA_REMAP(
                    handle    => ?,
                    name      => 'REMAP_SCHEMA',
                    old_value => ?,
                    value     => ?
                  );
                END;
                """;

        try (CallableStatement statement = connection.prepareCall(plsql)) {
            statement.setInt(1, handle);
            statement.setString(2, fromSchema);
            statement.setString(3, toSchema);
            statement.execute();
        }
    }

    // ==================== Validation Methods ====================

    private String validateExportMode(String mode) {
        if (mode == null) {
            return "SCHEMA";
        }

        String upperMode = mode.toUpperCase(Locale.ROOT);
        return switch (upperMode) {
            case "FULL", "SCHEMA", "TABLE", "TABLESPACE" -> upperMode;
            default -> throw new IllegalArgumentException(
                    "Export mode must be FULL, SCHEMA, TABLE, or TABLESPACE."
            );
        };
    }
}
