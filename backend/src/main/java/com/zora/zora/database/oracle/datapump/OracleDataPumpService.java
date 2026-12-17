package com.zora.zora.database.oracle.datapump;

import com.zora.zora.database.oracle.connection.OracleDatabaseService;
import com.zora.zora.database.oracle.datapump.dto.*;
import com.zora.zora.database.oracle.datapump.enums.*;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;

import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

public class OracleDataPumpService {

    private final OracleDatabaseService databaseService;
    private final Validator validator;

    public OracleDataPumpService(
            OracleDatabaseService databaseService,
            Validator validator
    ) {
        this.databaseService =
                Objects.requireNonNull(databaseService);

        this.validator =
                Objects.requireNonNull(validator);
    }

    public DataPumpJobReference startExport(
            DataPumpExportRequest request
    ) throws SQLException {
        return startExport(request, false);
    }

    public DataPumpJobReference startExport(DataPumpExportRequest request, boolean fullTransportable) throws SQLException {

        validateRequest(request);

        validateTableSelection(
                request.mode(),
                request.tables()
        );

        return databaseService.withConnection(connection -> {

            validateExportDatabase(connection, request);
            if (fullTransportable && request.mode() != PumpMode.FULL) throw new IllegalArgumentException("Full transport requires FULL mode.");
            boolean physical = fullTransportable || request.mode() == PumpMode.TRANSPORTABLE;
            if (physical) {
                if (request.parallel() != 1 || request.content() != PumpContent.ALL || request.reuseDumpFiles())
                    throw new IllegalArgumentException("Transportable exports require ALL content, parallelism 1 and new dump files.");
                validateReadOnlyTablespaces(connection, fullTransportable ? null : request.tablespaces());
            }

            return executeNewJob(
                    connection,
                    PumpOperation.EXPORT,
                    request.mode(),
                    request.jobName(),

                    (conn, handle) -> {

                        addDumpFile(
                                conn,
                                handle,
                                request.directory(),
                                request.dumpFile(),
                                request.reuseDumpFiles()
                        );

                        addLogFile(
                                conn,
                                handle,
                                request.directory(),
                                request.logFile()
                        );

                        configureObjectSelection(
                                conn,
                                handle,
                                request.mode(),
                                request.schemas(),
                                request.tables(),
                                request.tablespaces()
                        );

                        configureContent(
                                conn,
                                handle,
                                request.content()
                        );

                        if (fullTransportable) setParameter(conn, handle, "TRANSPORTABLE", "ALWAYS");
                        if (request.mode() == PumpMode.TRANSPORTABLE) setParameter(conn, handle, "TTS_FULL_CHECK", 1);
                        if (request.mode() != PumpMode.TRANSPORTABLE) setParameter(
                                conn,
                                handle,
                                "COMPRESSION",
                                request.compression().name()
                        );

                        setParallel(
                                conn,
                                handle,
                                request.parallel()
                        );
                    }
            );
        });
    }

    public DataPumpJobReference startImport(
            DataPumpImportRequest request
    ) throws SQLException {

        return startImport(request, false);
    }

    public DataPumpJobReference startImport(
        DataPumpImportRequest request,
        boolean destructiveActionConfirmed
    ) throws SQLException {
        return startImport(request, destructiveActionConfirmed, false, List.of());
    }

    public DataPumpJobReference startImport(DataPumpImportRequest request, boolean destructiveActionConfirmed,
            boolean fullTransportable, List<String> datafiles) throws SQLException {

        validateRequest(request);

        validateTableSelection(
                request.mode(),
                request.tables()
        );

        validateImportSafety(
                request,
                destructiveActionConfirmed
        );
        boolean physical = fullTransportable || request.mode() == PumpMode.TRANSPORTABLE;
        if (fullTransportable && request.mode() != PumpMode.FULL) throw new IllegalArgumentException("Full transport requires FULL mode.");
        if (physical && (!destructiveActionConfirmed || datafiles == null || datafiles.isEmpty()
                || request.parallel() != 1 || request.content() != PumpContent.ALL || request.tableExistsAction() != TableExistsAction.SKIP))
            throw new IllegalArgumentException("Confirm copied datafiles, ALL content, parallelism 1 and SKIP for transportable import.");
        if (!physical && datafiles != null && !datafiles.isEmpty()) throw new IllegalArgumentException("Datafiles are only valid for transportable imports.");
        if (physical && (new HashSet<>(datafiles).size() != datafiles.size() || datafiles.stream().anyMatch(p -> p == null || p.isBlank() || p.length() > 1024 || p.chars().anyMatch(Character::isISOControl))))
            throw new IllegalArgumentException("Supply distinct absolute destination datafile paths.");

        return databaseService.withConnection(connection -> {

                validateImportDatabase(connection, request);

                return executeNewJob(
                        connection,
                        PumpOperation.IMPORT,
                        request.mode(),
                        request.jobName(),

                        (conn, handle) -> {

                        for (String dumpFile :
                                request.dumpFiles()) {

                                addDumpFile(
                                        conn,
                                        handle,
                                        request.directory(),
                                        dumpFile,
                                        false
                                );
                        }

                        addLogFile(
                                conn,
                                handle,
                                request.directory(),
                                request.logFile()
                        );

                        if (request.mode() != PumpMode.TRANSPORTABLE) configureObjectSelection(
                                conn,
                                handle,
                                request.mode(),
                                request.schemas(),
                                request.tables(),
                                request.tablespaces()
                        );

                        configureContent(
                                conn,
                                handle,
                                request.content()
                        );

                        // FULL import into prepared tablespaces
                        if (request.mode() == PumpMode.FULL && !fullTransportable) {

                                metadataFilter(
                                        conn,
                                        handle,
                                        "EXCLUDE_PATH_EXPR",
                                        "= 'TABLESPACE'",
                                        null
                                );
                        }

                        if (fullTransportable) setParameter(conn, handle, "TRANSPORTABLE", "ALWAYS");
                        if (physical) for (String path : datafiles) setParameter(conn, handle, "TABLESPACE_DATAFILE", path);
                        configureRemaps(
                                conn,
                                handle,
                                request
                        );

                        if (!physical) setParameter(
                                conn,
                                handle,
                                "TABLE_EXISTS_ACTION",
                                request.tableExistsAction().name()
                        );

                        setParallel(
                                conn,
                                handle,
                                request.parallel()
                        );
                        }
                );
        });
        }

    public List<DataPumpJobStatus> listJobs()
            throws SQLException {

        return databaseService.withConnection(connection -> {

            String sql = """
                    SELECT OWNER_NAME,
                           JOB_NAME,
                           OPERATION,
                           JOB_MODE,
                           STATE,
                           DEGREE,
                           ATTACHED_SESSIONS
                    FROM DBA_DATAPUMP_JOBS
                    WHERE OPERATION IN ('EXPORT', 'IMPORT')
                    ORDER BY OWNER_NAME, JOB_NAME
                    """;

            List<DataPumpJobStatus> jobs =
                    new ArrayList<>();

            try (PreparedStatement statement =
                         connection.prepareStatement(sql);

                 ResultSet result =
                         statement.executeQuery()) {

                while (result.next()) {

                    jobs.add(mapJobStatus(result));
                }
            }

            return List.copyOf(jobs);
        });
    }

    public DataPumpJobStatus getJobStatus(
            String ownerName,
            String jobName
    ) throws SQLException {

        validateJobIdentity(ownerName, jobName);

        return databaseService.withConnection(connection -> {

            String sql = """
                    SELECT OWNER_NAME,
                           JOB_NAME,
                           OPERATION,
                           JOB_MODE,
                           STATE,
                           DEGREE,
                           ATTACHED_SESSIONS
                    FROM DBA_DATAPUMP_JOBS
                    WHERE OWNER_NAME = ?
                      AND JOB_NAME = ?
                      AND OPERATION IN ('EXPORT', 'IMPORT')
                    """;

            try (PreparedStatement statement =
                         connection.prepareStatement(sql)) {

                statement.setString(1, ownerName);
                statement.setString(2, jobName);

                try (ResultSet result =
                             statement.executeQuery()) {

                    if (!result.next()) {

                        throw new NoSuchElementException(
                                "Data Pump job not found: "
                                        + ownerName
                                        + "."
                                        + jobName
                        );
                    }

                    return mapJobStatus(result);
                }
            }
        });
    }

    public void stopJob(
            String ownerName,
            String jobName,
            boolean immediate
    ) throws SQLException {

        validateJobIdentity(ownerName, jobName);

        databaseService.withConnection(connection -> {

            int handle = attachJob(
                    connection,
                    ownerName,
                    jobName
            );

            try {

                stopJobInternal(
                        connection,
                        handle,
                        immediate,
                        true
                );

            } catch (SQLException | RuntimeException e) {

                detachAfterFailure(
                        connection,
                        handle,
                        e
                );

                throw e;
            }

            return null;
        });
    }

    public void restartJob(
            String ownerName,
            String jobName
    ) throws SQLException {

        validateJobIdentity(ownerName, jobName);

        databaseService.withConnection(connection -> {

            int handle = attachJob(
                    connection,
                    ownerName,
                    jobName
            );

            try {

                startJob(connection, handle);

            } catch (SQLException | RuntimeException e) {

                detachAfterFailure(
                        connection,
                        handle,
                        e
                );

                throw e;
            }

            detachJob(connection, handle);

            return null;
        });
    }

    public void killJob(
            String ownerName,
            String jobName
    ) throws SQLException {

        validateJobIdentity(ownerName, jobName);

        databaseService.withConnection(connection -> {

            int handle = attachJob(
                    connection,
                    ownerName,
                    jobName
            );

            try {

                stopJobInternal(
                        connection,
                        handle,
                        true,
                        false
                );

            } catch (SQLException | RuntimeException e) {

                detachAfterFailure(
                        connection,
                        handle,
                        e
                );

                throw e;
            }

            return null;
        });
    }

    @FunctionalInterface
    private interface JobConfigurer {

        void configure(
                Connection connection,
                int handle
        ) throws SQLException;
    }

    private DataPumpJobReference executeNewJob(
            Connection connection,
            PumpOperation operation,
            PumpMode mode,
            String jobName,
            JobConfigurer configurer
    ) throws SQLException {

        String ownerName = getCurrentUser(connection);

        DataPumpJobReference reference =
                new DataPumpJobReference(
                        jobName,
                        ownerName,
                        operation,
                        mode
                );

        int handle = openJob(
                connection,
                operation,
                mode,
                jobName
        );

        try {

            configurer.configure(connection, handle);

        } catch (SQLException | RuntimeException e) {

            cleanupUnstartedJob(
                    connection,
                    handle,
                    e
            );

            throw e;
        }

        try {

            startJob(connection, handle);

        } catch (SQLException | RuntimeException e) {

            detachAfterFailure(
                    connection,
                    handle,
                    e
            );

            throw e;
        }

        try {

            detachJob(connection, handle);

        } catch (SQLException e) {

            throw new SQLException(
                    "Job was started but detachment failed: "
                            + ownerName + "." + jobName,
                    e.getSQLState(),
                    e.getErrorCode(),
                    e
            );
        }

        return reference;
    }

    private int openJob(
            Connection connection,
            PumpOperation operation,
            PumpMode mode,
            String jobName
    ) throws SQLException {

        String sql = """
                BEGIN
                    ? := DBMS_DATAPUMP.OPEN(
                        operation => ?,
                        job_mode  => ?,
                        job_name  => ?,
                        version   => 'COMPATIBLE'
                    );
                END;
                """;

        try (CallableStatement statement =
                     connection.prepareCall(sql)) {

            statement.registerOutParameter(
                    1,
                    Types.NUMERIC
            );

            statement.setString(2, operation.name());
            statement.setString(3, mode.name());
            statement.setString(4, jobName);

            statement.execute();

            return readHandle(statement);
        }
    }

    private int attachJob(
            Connection connection,
            String ownerName,
            String jobName
    ) throws SQLException {

        String sql = """
                BEGIN
                    ? := DBMS_DATAPUMP.ATTACH(
                        job_name  => ?,
                        job_owner => ?
                    );
                END;
                """;

        try (CallableStatement statement =
                     connection.prepareCall(sql)) {

            statement.registerOutParameter(
                    1,
                    Types.NUMERIC
            );

            statement.setString(2, jobName);
            statement.setString(3, ownerName);

            statement.execute();

            return readHandle(statement);
        }
    }

    private int readHandle(
            CallableStatement statement
    ) throws SQLException {

        int handle = statement.getInt(1);

        if (statement.wasNull()) {

            throw new SQLException(
                    "Oracle returned a null Data Pump handle"
            );
        }

        return handle;
    }

    private void addDumpFile(
            Connection connection,
            int handle,
            String directory,
            String filename,
            boolean reuseFile
    ) throws SQLException {

        String sql = """
                BEGIN
                    DBMS_DATAPUMP.ADD_FILE(
                        handle    => ?,
                        filename  => ?,
                        directory => ?,
                        filetype  =>
                            DBMS_DATAPUMP.KU$_FILE_TYPE_DUMP_FILE,
                        reusefile => ?
                    );
                END;
                """;

        try (CallableStatement statement =
                     connection.prepareCall(sql)) {

            statement.setInt(1, handle);
            statement.setString(2, filename);
            statement.setString(3, directory);
            statement.setInt(4, reuseFile ? 1 : 0);

            statement.execute();
        }
    }

    private void addLogFile(
            Connection connection,
            int handle,
            String directory,
            String filename
    ) throws SQLException {

        String sql = """
                BEGIN
                    DBMS_DATAPUMP.ADD_FILE(
                        handle    => ?,
                        filename  => ?,
                        directory => ?,
                        filetype  =>
                            DBMS_DATAPUMP.KU$_FILE_TYPE_LOG_FILE
                    );
                END;
                """;

        try (CallableStatement statement =
                     connection.prepareCall(sql)) {

            statement.setInt(1, handle);
            statement.setString(2, filename);
            statement.setString(3, directory);

            statement.execute();
        }
    }

    private void setParallel(
            Connection connection,
            int handle,
            int degree
    ) throws SQLException {

        String sql = """
                BEGIN
                    DBMS_DATAPUMP.SET_PARALLEL(
                        handle => ?,
                        degree => ?
                    );
                END;
                """;

        try (CallableStatement statement =
                     connection.prepareCall(sql)) {

            statement.setInt(1, handle);
            statement.setInt(2, degree);

            statement.execute();
        }
    }

    private void setParameter(
            Connection connection,
            int handle,
            String name,
            String value
    ) throws SQLException {

        String sql = """
                BEGIN
                    DBMS_DATAPUMP.SET_PARAMETER(
                        handle => ?,
                        name   => ?,
                        value  => ?
                    );
                END;
                """;

        try (CallableStatement statement =
                     connection.prepareCall(sql)) {

            statement.setInt(1, handle);
            statement.setString(2, name);
            statement.setString(3, value);

            statement.execute();
        }
    }

    private void setParameter(
            Connection connection,
            int handle,
            String name,
            int value
    ) throws SQLException {

        String sql = """
                BEGIN
                    DBMS_DATAPUMP.SET_PARAMETER(
                        handle => ?,
                        name   => ?,
                        value  => ?
                    );
                END;
                """;

        try (CallableStatement statement =
                     connection.prepareCall(sql)) {

            statement.setInt(1, handle);
            statement.setString(2, name);
            statement.setInt(3, value);

            statement.execute();
        }
    }

    private void metadataFilter(
            Connection connection,
            int handle,
            String name,
            String value,
            String objectPath
    ) throws SQLException {

        String sql = """
                BEGIN
                    DBMS_DATAPUMP.METADATA_FILTER(
                        handle      => ?,
                        name        => ?,
                        value       => ?,
                        object_path => ?
                    );
                END;
                """;

        try (CallableStatement statement =
                     connection.prepareCall(sql)) {

            statement.setInt(1, handle);
            statement.setString(2, name);
            statement.setString(3, value);

            setNullableString(
                    statement,
                    4,
                    objectPath
            );

            statement.execute();
        }
    }

    private void metadataRemap(
            Connection connection,
            int handle,
            String name,
            String source,
            String target,
            String objectType
    ) throws SQLException {

        String sql = """
                BEGIN
                    DBMS_DATAPUMP.METADATA_REMAP(
                        handle      => ?,
                        name        => ?,
                        old_value   => ?,
                        value       => ?,
                        object_type => ?
                    );
                END;
                """;

        try (CallableStatement statement =
                     connection.prepareCall(sql)) {

            statement.setInt(1, handle);
            statement.setString(2, name);
            statement.setString(3, source);
            statement.setString(4, target);

            setNullableString(
                    statement,
                    5,
                    objectType
            );

            statement.execute();
        }
    }

    private void startJob(
            Connection connection,
            int handle
    ) throws SQLException {

        String sql = """
                BEGIN
                    DBMS_DATAPUMP.START_JOB(
                        handle => ?
                    );
                END;
                """;

        try (CallableStatement statement =
                     connection.prepareCall(sql)) {

            statement.setInt(1, handle);

            statement.execute();
        }
    }

    private void detachJob(
            Connection connection,
            int handle
    ) throws SQLException {

        String sql = """
                BEGIN
                    DBMS_DATAPUMP.DETACH(
                        handle => ?
                    );
                END;
                """;

        try (CallableStatement statement =
                     connection.prepareCall(sql)) {

            statement.setInt(1, handle);

            statement.execute();
        }
    }

    private void stopJobInternal(
            Connection connection,
            int handle,
            boolean immediate,
            boolean keepMaster
    ) throws SQLException {

        String sql = """
                BEGIN
                    DBMS_DATAPUMP.STOP_JOB(
                        handle      => ?,
                        immediate   => ?,
                        keep_master => ?
                    );
                END;
                """;

        try (CallableStatement statement =
                     connection.prepareCall(sql)) {

            statement.setInt(1, handle);
            statement.setInt(2, immediate ? 1 : 0);
            statement.setInt(3, keepMaster ? 1 : 0);

            statement.execute();
        }
    }

    private void configureObjectSelection(
            Connection connection,
            int handle,
            PumpMode mode,
            List<String> schemas,
            List<String> tables,
            List<String> tablespaces
    ) throws SQLException {

        switch (mode) {

            case FULL -> {
            }

            case SCHEMA -> metadataFilter(
                    connection,
                    handle,
                    "SCHEMA_EXPR",
                    toInExpression(schemas),
                    null
            );

            case TABLE -> {

                validateTableSelection(mode, tables);

                String owner =
                        tables.get(0).split("\\.", 2)[0];

                List<String> tableNames = tables.stream()
                        .map(table ->
                                table.split("\\.", 2)[1])
                        .toList();

                metadataFilter(
                        connection,
                        handle,
                        "SCHEMA_EXPR",
                        toInExpression(List.of(owner)),
                        null
                );

                metadataFilter(
                        connection,
                        handle,
                        "NAME_EXPR",
                        toInExpression(tableNames),
                        "TABLE"
                );
            }

            case TABLESPACE -> metadataFilter(
                    connection,
                    handle,
                    "TABLESPACE_EXPR",
                    toInExpression(tablespaces),
                    null
            );

            case TRANSPORTABLE -> metadataFilter(connection, handle, "TABLESPACE_EXPR", toInExpression(tablespaces), null);
        }
    }

    private void configureContent(
            Connection connection,
            int handle,
            PumpContent content
    ) throws SQLException {

        switch (content) {

            case ALL -> {
            }

            case DATA_ONLY -> setParameter(
                    connection,
                    handle,
                    "INCLUDE_METADATA",
                    0
            );

            case METADATA_ONLY -> metadataFilter(
                    connection,
                    handle,
                    "EXCLUDE_PATH_EXPR",
                    "= 'TABLE_DATA'",
                    null
            );
        }
    }

    private void configureRemaps(
            Connection connection,
            int handle,
            DataPumpImportRequest request
    ) throws SQLException {

        if (request.schemaRemaps() != null) {

            for (SchemaRemap remap :
                    request.schemaRemaps()) {

                metadataRemap(
                        connection,
                        handle,
                        "REMAP_SCHEMA",
                        remap.source(),
                        remap.target(),
                        null
                );
            }
        }

        if (request.tablespaceRemaps() != null) {

            for (TablespaceRemap remap :
                    request.tablespaceRemaps()) {

                metadataRemap(
                        connection,
                        handle,
                        "REMAP_TABLESPACE",
                        remap.source(),
                        remap.target(),
                        null
                );
            }
        }

        if (request.tableRemaps() != null) {

            for (TableRemap remap :
                    request.tableRemaps()) {

                metadataRemap(
                        connection,
                        handle,
                        "REMAP_TABLE",
                        remap.source(),
                        remap.target(),
                        "TABLE"
                );
            }
        }
    }

    private void detachAfterFailure(
            Connection connection,
            int handle,
            Throwable originalException
    ) {

        try {

            detachJob(connection, handle);

        } catch (SQLException | RuntimeException e) {

            originalException.addSuppressed(e);
        }
    }

    private void cleanupUnstartedJob(
            Connection connection,
            int handle,
            Throwable originalException
    ) {

        try {

            stopJobInternal(
                    connection,
                    handle,
                    true,
                    false
            );

        } catch (SQLException | RuntimeException e) {

            originalException.addSuppressed(e);

            detachAfterFailure(
                    connection,
                    handle,
                    originalException
            );
        }
    }

    private <T> void validateRequest(T request) {

        Objects.requireNonNull(
                request,
                "Request cannot be null"
        );

        var violations = validator.validate(request);

        if (!violations.isEmpty()) {

            throw new ConstraintViolationException(
                    violations
            );
        }
    }

    private void validateTableSelection(
            PumpMode mode,
            List<String> tables
    ) {

        if (mode != PumpMode.TABLE) {
            return;
        }

        if (tables == null || tables.isEmpty()) {

            throw new IllegalArgumentException(
                    "TABLE mode requires tables"
            );
        }

        long ownerCount = tables.stream()
                .map(table -> table.split("\\.", 2)[0])
                .distinct()
                .count();

        if (ownerCount != 1) {

            throw new IllegalArgumentException(
                    "TABLE mode supports one source "
                            + "schema per job"
            );
        }
    }

    private void validateImportSafety(
            DataPumpImportRequest request,
            boolean destructiveActionConfirmed
    ) {

        TableExistsAction action =
                request.tableExistsAction();

        boolean destructive =
                action == TableExistsAction.TRUNCATE
                        || action == TableExistsAction.REPLACE;

        if (destructive && !destructiveActionConfirmed) {

            throw new IllegalArgumentException(
                    "Explicit confirmation required for "
                            + action
            );
        }

        validateTableRemapScope(request);
    }

    private void validateTableRemapScope(
            DataPumpImportRequest request
    ) {

        if (request.tableRemaps() == null
                || request.tableRemaps().isEmpty()) {

            return;
        }

        if (request.mode() != PumpMode.TABLE) {

            throw new IllegalArgumentException(
                    "Table remapping currently requires "
                            + "TABLE mode"
            );
        }

        String owner =
                request.tables().get(0)
                        .split("\\.", 2)[0];

        Set<String> selectedTables =
                new HashSet<>(request.tables());

        for (TableRemap remap : request.tableRemaps()) {

            if (!owner.equals(remap.schema())) {

                throw new IllegalArgumentException(
                        "Table remap schema must match "
                                + "the selected source schema"
                );
            }

            String qualifiedName =
                    remap.schema() + "." + remap.source();

            if (!selectedTables.contains(qualifiedName)) {

                throw new IllegalArgumentException(
                        "Cannot remap an unselected table: "
                                + qualifiedName
                );
            }
        }

        Map<String, String> remaps = new HashMap<>();

        for (TableRemap remap : request.tableRemaps()) {

            remaps.put(
                    remap.source(),
                    remap.target()
            );
        }

        Set<String> effectiveNames = new HashSet<>();

        for (String table : request.tables()) {

            String source = table.split("\\.", 2)[1];

            String target =
                    remaps.getOrDefault(source, source);

            if (!effectiveNames.add(target)) {

                throw new IllegalArgumentException(
                        "Table remapping creates a "
                                + "duplicate target: "
                                + target
                );
            }
        }
    }

    private void validateJobIdentity(
            String ownerName,
            String jobName
    ) {

        if (ownerName == null || ownerName.isBlank()) {

            throw new IllegalArgumentException(
                    "Owner name is required"
            );
        }

        if (jobName == null || jobName.isBlank()) {

            throw new IllegalArgumentException(
                    "Job name is required"
            );
        }

        if (ownerName.length() > 128
                || jobName.length() > 128) {

            throw new IllegalArgumentException(
                    "Invalid job identity length"
            );
        }
    }

    private void validateExportDatabase(
            Connection connection,
            DataPumpExportRequest request
    ) throws SQLException {

        validateDirectory(
                connection,
                request.directory()
        );

        validateJobName(
                connection,
                request.jobName()
        );

        switch (request.mode()) {

            case FULL -> {

            }

            case SCHEMA -> validateSchemas(
                    connection,
                    request.schemas()
            );

            case TABLE -> validateTables(
                    connection,
                    request.tables()
            );

            case TABLESPACE -> validateTablespaces(
                    connection,
                    request.tablespaces()
            );

            case TRANSPORTABLE -> validateTablespaces(connection, request.tablespaces());
        }
    }

    private void validateImportDatabase(
            Connection connection,
            DataPumpImportRequest request
    ) throws SQLException {

        validateDirectory(
                connection,
                request.directory()
        );

        validateJobName(
                connection,
                request.jobName()
        );

        if (request.tablespaceRemaps() != null) {

            List<String> targets =
                    request.tablespaceRemaps()
                            .stream()
                            .map(TablespaceRemap::target)
                            .distinct()
                            .toList();

            validateTablespaces(
                    connection,
                    targets
            );
        }
    }

    private void validateReadOnlyTablespaces(Connection connection, List<String> selected) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT TABLESPACE_NAME, STATUS, CONTENTS FROM DBA_TABLESPACES");
             var rows = statement.executeQuery()) {
            Set<String> found = new HashSet<>();
            while (rows.next()) {
                String name = rows.getString(1);
                boolean userSpace = "PERMANENT".equals(rows.getString(3)) && !Set.of("SYSTEM", "SYSAUX").contains(name);
                if (selected == null ? userSpace : selected.contains(name)) {
                    if (!userSpace || !"READ ONLY".equals(rows.getString(2))) throw new IllegalArgumentException("Tablespace " + name + " must be a user tablespace in READ ONLY mode.");
                    found.add(name);
                }
            }
            if (found.isEmpty() || (selected != null && !found.containsAll(selected))) throw new IllegalArgumentException("No eligible transportable tablespaces found.");
        }
    }

    private void validateDirectory(
            Connection connection,
            String directory
    ) throws SQLException {

        String sql = """
                SELECT 1
                FROM ALL_DIRECTORIES
                WHERE DIRECTORY_NAME = ?
                """;

        if (!exists(connection, sql, directory)) {

            throw new IllegalArgumentException(
                    "Directory does not exist "
                            + "or is not visible: "
                            + directory
            );
        }
    }

    private void validateJobName(
            Connection connection,
            String jobName
    ) throws SQLException {

        String sql = """
                SELECT 1
                FROM USER_OBJECTS
                WHERE OBJECT_NAME = ?
                """;

        if (exists(connection, sql, jobName)) {

            throw new IllegalArgumentException(
                    "Job name conflicts with an "
                            + "existing Oracle object: "
                            + jobName
            );
        }
    }

    private void validateSchemas(
            Connection connection,
            List<String> schemas
    ) throws SQLException {

        if (schemas == null) {
            return;
        }

        String sql = """
                SELECT 1
                FROM ALL_USERS
                WHERE USERNAME = ?
                """;

        for (String schema : schemas) {

            if (!exists(connection, sql, schema)) {

                throw new IllegalArgumentException(
                        "Schema does not exist "
                                + "or is not visible: "
                                + schema
                );
            }
        }
    }

    private void validateTables(
            Connection connection,
            List<String> tables
    ) throws SQLException {

        if (tables == null) {
            return;
        }

        String sql = """
                SELECT 1
                FROM ALL_TABLES
                WHERE OWNER = ?
                  AND TABLE_NAME = ?
                """;

        for (String table : tables) {

            String[] parts = table.split("\\.", 2);

            if (!exists(
                    connection,
                    sql,
                    parts[0],
                    parts[1]
            )) {

                throw new IllegalArgumentException(
                        "Table does not exist "
                                + "or is not accessible: "
                                + table
                );
            }
        }
    }

    private void validateTablespaces(
            Connection connection,
            List<String> tablespaces
    ) throws SQLException {

        if (tablespaces == null) {
            return;
        }

        String sql = """
                SELECT 1
                FROM DBA_TABLESPACES
                WHERE TABLESPACE_NAME = ?
                """;

        for (String tablespace : tablespaces) {

            if (!exists(connection, sql, tablespace)) {

                throw new IllegalArgumentException(
                        "Tablespace does not exist: "
                                + tablespace
                );
            }
        }
    }

    private DataPumpJobStatus mapJobStatus(
            ResultSet result
    ) throws SQLException {

        return new DataPumpJobStatus(

                result.getString("JOB_NAME"),

                result.getString("OWNER_NAME"),

                PumpOperation.valueOf(
                        result.getString("OPERATION")
                                .trim()
                                .toUpperCase(Locale.ROOT)
                ),

                PumpMode.valueOf(
                        result.getString("JOB_MODE")
                                .trim()
                                .toUpperCase(Locale.ROOT)
                ),

                PumpJobState.fromOracle(
                        result.getString("STATE")
                ),

                null,

                getNullableInteger(
                        result,
                        "DEGREE"
                ),

                getNullableInteger(
                        result,
                        "ATTACHED_SESSIONS"
                ),

                null,

                Instant.now()
        );
    }

    private String getCurrentUser(
            Connection connection
    ) throws SQLException {

        String sql = """
                SELECT SYS_CONTEXT(
                    'USERENV',
                    'SESSION_USER'
                )
                FROM DUAL
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql);

             ResultSet result =
                     statement.executeQuery()) {

            if (!result.next()) {

                throw new SQLException(
                        "Unable to determine "
                                + "Oracle session user"
                );
            }

            return result.getString(1);
        }
    }

    private boolean exists(
            Connection connection,
            String sql,
            String... parameters
    ) throws SQLException {

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            for (int i = 0; i < parameters.length; i++) {

                statement.setString(
                        i + 1,
                        parameters[i]
                );
            }

            try (ResultSet result =
                         statement.executeQuery()) {

                return result.next();
            }
        }
    }

    private void setNullableString(
            PreparedStatement statement,
            int index,
            String value
    ) throws SQLException {

        if (value == null) {

            statement.setNull(
                    index,
                    Types.VARCHAR
            );

        } else {

            statement.setString(index, value);
        }
    }

    private Integer getNullableInteger(
            ResultSet result,
            String column
    ) throws SQLException {

        int value = result.getInt(column);

        return result.wasNull() ? null : value;
    }

    private String toInExpression(
            List<String> values
    ) {

        if (values == null || values.isEmpty()) {

            throw new IllegalArgumentException(
                    "Filter values cannot be empty"
            );
        }

        return values.stream()
                .map(value ->
                        "'" + value.replace("'", "''") + "'")
                .collect(
                        Collectors.joining(
                                ", ",
                                "IN (",
                                ")"
                        )
                );
    }
}
