
package com.zora.zora.database.oracle.validation;

import com.zora.zora.database.oracle.datapump.dto.*;
import com.zora.zora.database.oracle.datapump.enums.*;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.ConstraintViolation;

import org.junit.jupiter.api.*;

import java.util.List;
import java.util.Set;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class DataPumpImportRequestValidatorTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private DataPumpImportRequest createRequest(
            PumpMode mode,
            List<String> schemas,
            List<String> tables,
            List<String> tablespaces,
            List<String> dumpFiles,
            PumpContent content,
            TableExistsAction action,
            List<SchemaRemap> schemaRemaps,
            List<TablespaceRemap> tablespaceRemaps,
            List<TableRemap> tableRemaps) {

        return new DataPumpImportRequest(
                "ZORA_IMPORT_01",
                mode,
                "DATA_PUMP_DIR",
                dumpFiles,
                "import.log",
                schemas,
                tables,
                tablespaces,
                1,
                content,
                action,
                schemaRemaps,
                tablespaceRemaps,
                tableRemaps
        );
    }

    private DataPumpImportRequest createRequest(
            PumpMode mode,
            List<String> schemas,
            List<String> tables,
            List<String> tablespaces) {

        return createRequest(
                mode,
                schemas,
                tables,
                tablespaces,
                List.of("export_%U.dmp"),
                PumpContent.ALL,
                TableExistsAction.SKIP,
                List.of(),
                List.of(),
                List.of()
        );
    }

    private DataPumpImportRequest createContentRequest(
            PumpContent content,
            TableExistsAction action) {

        return createRequest(
                PumpMode.SCHEMA,
                List.of("HR"),
                List.of(),
                List.of(),
                List.of("export.dmp"),
                content,
                action,
                List.of(),
                List.of(),
                List.of()
        );
    }

    private DataPumpImportRequest createRemapRequest(
            List<SchemaRemap> schemaRemaps,
            List<TablespaceRemap> tablespaceRemaps,
            List<TableRemap> tableRemaps) {

        return createRequest(
                PumpMode.SCHEMA,
                List.of("HR", "SALES"),
                List.of(),
                List.of(),
                List.of("export.dmp"),
                PumpContent.ALL,
                TableExistsAction.SKIP,
                schemaRemaps,
                tablespaceRemaps,
                tableRemaps
        );
    }

    private boolean hasViolation(
            Set<ConstraintViolation<DataPumpImportRequest>> violations,
            String field) {

        return violations.stream().anyMatch(v -> {
            String path = v.getPropertyPath().toString();

            return path.equals(field)
                    || path.startsWith(field + "[")
                    || path.startsWith(field + ".");
        });
    }

    private void assertValid(DataPumpImportRequest request) {

        var violations = validator.validate(request);

        assertTrue(
                violations.isEmpty(),
                () -> "Unexpected violations: " + violations
        );
    }

    private void assertInvalid(
            DataPumpImportRequest request,
            String field) {

        var violations = validator.validate(request);

        assertTrue(
                hasViolation(violations, field),
                () -> "Expected violation for " + field
                        + ", but found: " + violations
        );
    }

    // ==========================================
    // VALID IMPORT MODES
    // ==========================================

    @Test
    void shouldAcceptFullImport() {

        assertValid(createRequest(
                PumpMode.FULL,
                List.of(),
                List.of(),
                List.of()
        ));
    }

    @Test
    void shouldAcceptSchemaImport() {

        assertValid(createRequest(
                PumpMode.SCHEMA,
                List.of("HR"),
                List.of(),
                List.of()
        ));
    }

    @Test
    void shouldAcceptTableImport() {

        assertValid(createRequest(
                PumpMode.TABLE,
                List.of(),
                List.of("HR.EMPLOYEES"),
                List.of()
        ));
    }

    @Test
    void shouldAcceptTablespaceImport() {

        assertValid(createRequest(
                PumpMode.TABLESPACE,
                List.of(),
                List.of(),
                List.of("USERS")
        ));
    }

    // ==========================================
    // INVALID IMPORT MODES
    // ==========================================

    @Test
    void shouldRejectFullImportWithSchemas() {

        assertInvalid(createRequest(
                PumpMode.FULL,
                List.of("HR"),
                List.of(),
                List.of()
        ), "mode");
    }

    @Test
    void shouldRejectSchemaImportWithoutSchemas() {

        assertInvalid(createRequest(
                PumpMode.SCHEMA,
                List.of(),
                List.of(),
                List.of()
        ), "mode");
    }

    @Test
    void shouldRejectTableImportWithoutTables() {

        assertInvalid(createRequest(
                PumpMode.TABLE,
                List.of(),
                List.of(),
                List.of()
        ), "mode");
    }

    @Test
    void shouldRejectTablespaceImportWithoutTablespaces() {

        assertInvalid(createRequest(
                PumpMode.TABLESPACE,
                List.of(),
                List.of(),
                List.of()
        ), "mode");
    }

    @Test
    void shouldRejectTransportableImport() {

        assertInvalid(createRequest(
                PumpMode.TRANSPORTABLE,
                List.of(),
                List.of(),
                List.of("USERS")
        ), "mode");
    }

    // ==========================================
    // DUPLICATE VALIDATION
    // ==========================================

    @Test
    void shouldRejectDuplicateDumpFiles() {

        var request = createRequest(
                PumpMode.SCHEMA,
                List.of("HR"),
                List.of(),
                List.of(),
                List.of("export.dmp", "export.dmp"),
                PumpContent.ALL,
                TableExistsAction.SKIP,
                List.of(),
                List.of(),
                List.of()
        );

        assertInvalid(request, "dumpFiles");
    }

    @Test
    void shouldRejectDuplicateSchemas() {

        assertInvalid(createRequest(
                PumpMode.SCHEMA,
                List.of("HR", "HR"),
                List.of(),
                List.of()
        ), "schemas");
    }

    @Test
    void shouldRejectDuplicateTables() {

        assertInvalid(createRequest(
                PumpMode.TABLE,
                List.of(),
                List.of("HR.EMPLOYEES", "HR.EMPLOYEES"),
                List.of()
        ), "tables");
    }

    @Test
    void shouldRejectDuplicateTablespaces() {

        assertInvalid(createRequest(
                PumpMode.TABLESPACE,
                List.of(),
                List.of(),
                List.of("USERS", "USERS")
        ), "tablespaces");
    }

    // ==========================================
    // CONTENT COMPATIBILITY
    // ==========================================

    @Test
    void shouldAcceptDataOnlyWithAppend() {

        assertValid(createContentRequest(
                PumpContent.DATA_ONLY,
                TableExistsAction.APPEND
        ));
    }

    @Test
    void shouldAcceptDataOnlyWithTruncate() {

        assertValid(createContentRequest(
                PumpContent.DATA_ONLY,
                TableExistsAction.TRUNCATE
        ));
    }

    @Test
    void shouldRejectDataOnlyWithSkip() {

        assertInvalid(createContentRequest(
                PumpContent.DATA_ONLY,
                TableExistsAction.SKIP
        ), "tableExistsAction");
    }

    @Test
    void shouldRejectDataOnlyWithReplace() {

        assertInvalid(createContentRequest(
                PumpContent.DATA_ONLY,
                TableExistsAction.REPLACE
        ), "tableExistsAction");
    }

    @Test
    void shouldAcceptMetadataOnlyWithSkip() {

        assertValid(createContentRequest(
                PumpContent.METADATA_ONLY,
                TableExistsAction.SKIP
        ));
    }

    @Test
    void shouldAcceptMetadataOnlyWithReplace() {

        assertValid(createContentRequest(
                PumpContent.METADATA_ONLY,
                TableExistsAction.REPLACE
        ));
    }

    @Test
    void shouldRejectMetadataOnlyWithAppend() {

        assertInvalid(createContentRequest(
                PumpContent.METADATA_ONLY,
                TableExistsAction.APPEND
        ), "tableExistsAction");
    }

    @Test
    void shouldRejectMetadataOnlyWithTruncate() {

        assertInvalid(createContentRequest(
                PumpContent.METADATA_ONLY,
                TableExistsAction.TRUNCATE
        ), "tableExistsAction");
    }

    // ==========================================
    // SCHEMA REMAPPING
    // ==========================================

    @Test
    void shouldAcceptValidSchemaRemap() {

        assertValid(createRemapRequest(
                List.of(new SchemaRemap("HR", "HR_TEST")),
                List.of(),
                List.of()
        ));
    }

    @Test
    void shouldRejectIdenticalSchemaNames() {

        assertInvalid(createRemapRequest(
                List.of(new SchemaRemap("HR", "HR")),
                List.of(),
                List.of()
        ), "schemaRemaps");
    }

    @Test
    void shouldRejectDuplicateSchemaSources() {

        assertInvalid(createRemapRequest(
                List.of(
                        new SchemaRemap("HR", "HR_TEST"),
                        new SchemaRemap("HR", "HR_BACKUP")
                ),
                List.of(),
                List.of()
        ), "schemaRemaps");
    }

    @Test
    void shouldAcceptMultipleSchemasWithSameTarget() {

        assertValid(createRemapRequest(
                List.of(
                        new SchemaRemap("HR", "TEST"),
                        new SchemaRemap("SALES", "TEST")
                ),
                List.of(),
                List.of()
        ));
    }

    // ==========================================
    // TABLESPACE REMAPPING
    // ==========================================

    @Test
    void shouldAcceptValidTablespaceRemap() {

        assertValid(createRemapRequest(
                List.of(),
                List.of(
                        new TablespaceRemap("USERS", "TEST_DATA")
                ),
                List.of()
        ));
    }

    @Test
    void shouldRejectIdenticalTablespaceNames() {

        assertInvalid(createRemapRequest(
                List.of(),
                List.of(
                        new TablespaceRemap("USERS", "USERS")
                ),
                List.of()
        ), "tablespaceRemaps");
    }

    @Test
    void shouldRejectDuplicateTablespaceSources() {

        assertInvalid(createRemapRequest(
                List.of(),
                List.of(
                        new TablespaceRemap("USERS", "TEST_DATA"),
                        new TablespaceRemap("USERS", "BACKUP_DATA")
                ),
                List.of()
        ), "tablespaceRemaps");
    }

    // ==========================================
    // TABLE REMAPPING
    // ==========================================

    @Test
    void shouldAcceptValidTableRemap() {

        assertValid(createRemapRequest(
                List.of(),
                List.of(),
                List.of(
                        new TableRemap(
                                "HR",
                                "EMPLOYEES",
                                "EMPLOYEES_BACKUP"
                        )
                )
        ));
    }

    @Test
    void shouldRejectIdenticalTableNames() {

        assertInvalid(createRemapRequest(
                List.of(),
                List.of(),
                List.of(
                        new TableRemap(
                                "HR",
                                "EMPLOYEES",
                                "EMPLOYEES"
                        )
                )
        ), "tableRemaps");
    }

    @Test
    void shouldRejectDuplicateTableSources() {

        assertInvalid(createRemapRequest(
                List.of(),
                List.of(),
                List.of(
                        new TableRemap("HR", "EMPLOYEES", "EMP_V1"),
                        new TableRemap("HR", "EMPLOYEES", "EMP_V2")
                )
        ), "tableRemaps");
    }

    @Test
    void shouldRejectDuplicateTableTargets() {

        assertInvalid(createRemapRequest(
                List.of(),
                List.of(),
                List.of(
                        new TableRemap("HR", "EMPLOYEES", "BACKUP"),
                        new TableRemap("HR", "CUSTOMERS", "BACKUP")
                )
        ), "tableRemaps");
    }

    @Test
    void shouldAcceptSameTableTargetInDifferentSchemas() {

        assertValid(createRemapRequest(
                List.of(),
                List.of(),
                List.of(
                        new TableRemap("HR", "EMPLOYEES", "BACKUP"),
                        new TableRemap("SALES", "CUSTOMERS", "BACKUP")
                )
        ));
    }

    // ==========================================
    // NESTED DTO VALIDATION
    // ==========================================

    @Test
    void shouldRejectInvalidNestedSchemaRemap() {

        assertInvalid(createRemapRequest(
                List.of(new SchemaRemap("HR", "")),
                List.of(),
                List.of()
        ), "schemaRemaps");
    }

    @Test
    void shouldRejectInvalidNestedTablespaceRemap() {

        assertInvalid(createRemapRequest(
                List.of(),
                List.of(new TablespaceRemap("USERS", "")),
                List.of()
        ), "tablespaceRemaps");
    }

    @Test
    void shouldRejectInvalidNestedTableRemap() {

        assertInvalid(createRemapRequest(
                List.of(),
                List.of(),
                List.of(new TableRemap("HR", "EMPLOYEES", ""))
        ), "tableRemaps");
    }

    @Test
    void shouldRejectNullRemappingEntry() {

        assertInvalid(createRemapRequest(
                Arrays.asList((SchemaRemap) null),
                List.of(),
                List.of()
        ), "schemaRemaps");
    }

    // ==========================================
    // FIELD VALIDATION
    // ==========================================

    @Test
    void shouldRejectEmptyDumpFiles() {

        var request = createRequest(
                PumpMode.SCHEMA,
                List.of("HR"),
                List.of(),
                List.of(),
                List.of(),
                PumpContent.ALL,
                TableExistsAction.SKIP,
                List.of(),
                List.of(),
                List.of()
        );

        assertInvalid(request, "dumpFiles");
    }

    @Test
    void shouldRejectInvalidFields() {

        var request = new DataPumpImportRequest(
                "",
                PumpMode.TABLE,
                "/home/oracle",
                List.of("../export.dmp"),
                "../import.log",
                List.of(),
                List.of("EMPLOYEES"),
                List.of(),
                0,
                null,
                null,
                List.of(),
                List.of(),
                List.of()
        );

        var violations = validator.validate(request);

        assertAll(
                () -> assertTrue(hasViolation(violations, "jobName")),
                () -> assertTrue(hasViolation(violations, "directory")),
                () -> assertTrue(hasViolation(violations, "dumpFiles")),
                () -> assertTrue(hasViolation(violations, "logFile")),
                () -> assertTrue(hasViolation(violations, "tables")),
                () -> assertTrue(hasViolation(violations, "parallel")),
                () -> assertTrue(hasViolation(violations, "content")),
                () -> assertTrue(hasViolation(violations, "tableExistsAction"))
        );
    }

    // ==========================================
    // MULTIPLE SIMULTANEOUS VIOLATIONS
    // ==========================================

    @Test
    void shouldCollectMultipleViolations() {

        var request = createRequest(
                PumpMode.FULL,
                List.of("HR", "HR"),
                List.of(),
                List.of(),
                List.of("export.dmp", "export.dmp"),
                PumpContent.DATA_ONLY,
                TableExistsAction.REPLACE,
                List.of(new SchemaRemap("HR", "HR")),
                List.of(),
                List.of()
        );

        var violations = validator.validate(request);

        assertAll(
                () -> assertTrue(hasViolation(violations, "mode")),
                () -> assertTrue(hasViolation(violations, "schemas")),
                () -> assertTrue(hasViolation(violations, "dumpFiles")),
                () -> assertTrue(hasViolation(violations, "tableExistsAction")),
                () -> assertTrue(hasViolation(violations, "schemaRemaps"))
        );
    }
}
