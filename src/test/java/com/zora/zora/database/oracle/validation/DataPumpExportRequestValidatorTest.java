package com.zora.zora.database.oracle.validation;

import com.zora.zora.database.oracle.datapump.dto.DataPumpExportRequest;
import com.zora.zora.database.oracle.datapump.enums.*;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.ConstraintViolation;

import org.junit.jupiter.api.*;


import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DataPumpExportRequestValidatorTest {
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

    private DataPumpExportRequest createRequest(
        PumpMode mode,
        List<String> schemas,
        List<String> tables,
        List<String> tablespaces) 
    {

        return new DataPumpExportRequest(
                "ZORA_EXPORT_01",
                mode,
                "DATA_PUMP_DIR",
                "export_%U.dmp",
                "export.log",
                schemas,
                tables,
                tablespaces,
                1,
                PumpContent.ALL,
                PumpCompression.METADATA_ONLY,
                false
        );
    }

    private boolean hasViolation(
        Set<ConstraintViolation<DataPumpExportRequest>> violations,
        String field
    ) {
        return violations.stream()
            .anyMatch(violation -> 
                violation.getPropertyPath()
                .toString()
                .equals(field)
            );
    }

    @Test
    void shouldAcceptFullExport() {
        var request = createRequest(PumpMode.FULL, List.of(), List.of(), List.of());

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldAcceptSchemaExport() {
        var request = createRequest(PumpMode.SCHEMA, List.of("HR","SALES"), List.of(), List.of());

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldAcceptTableExport() {
        var request = createRequest(PumpMode.TABLE, List.of(), List.of("HR.EMPLOYEES"), List.of());

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldAcceptTablespaceExport() {
        var request = createRequest(PumpMode.TABLESPACE, List.of(), List.of(), List.of("USERS"));

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectSchemaModeWithoutSchemas() {
        var request = createRequest(PumpMode.SCHEMA, List.of(), List.of(), List.of());

        var violations = validator.validate(request);
        
        assertTrue(hasViolation(violations, "mode"));
    }

    @Test
    void shouldRejectFullModeWithSchemas() {
        var request = createRequest(PumpMode.FULL, List.of("HR"), List.of(), List.of());

        var violations = validator.validate(request);
        
        assertTrue(hasViolation(violations, "mode"));
    }

    @Test
    void shouldRejectTransportableMode() {
        var request = createRequest(PumpMode.TRANSPORTABLE, List.of(), List.of(), List.of("USERS"));

        var violations = validator.validate(request);
        
        assertTrue(hasViolation(violations, "mode"));
    }

    @Test
    void shouldRejectDuplicateSchemas() {

        var request = createRequest(
                PumpMode.SCHEMA,
                List.of("HR", "HR"),
                List.of(),
                List.of()
        );

        assertEquals(List.of("HR", "HR"), request.schemas());

        var violations = validator.validate(request);

        violations.forEach(v ->
                System.out.println(
                        v.getPropertyPath() + " -> " + v.getMessage()
                )
        );

        assertTrue(hasViolation(violations, "schemas"));
    }

    @Test
    void shouldRejectDuplicateTables() {

        var request = createRequest(
                PumpMode.TABLE,
                List.of(),
                List.of("HR.EMPLOYEES", "HR.EMPLOYEES"),
                List.of()
        );

        assertTrue(hasViolation(
                validator.validate(request), "tables"));
    }

    @Test
    void shouldRejectDuplicateTablespaces() {

        var request = createRequest(
                PumpMode.TABLESPACE,
                List.of(),
                List.of(),
                List.of("USERS", "USERS")
        );

        assertTrue(hasViolation(
                validator.validate(request), "tablespaces"));
    }

    @Test
    void shouldRejectInvalidFields() {

        var request = new DataPumpExportRequest(
                "",
                PumpMode.TABLE,
                "/home/oracle",
                "../export.dmp",
                "../export.log",
                List.of(),
                List.of("EMPLOYEES"),
                List.of(),
                0,
                PumpContent.ALL,
                PumpCompression.METADATA_ONLY,
                false
        );

        var violations = validator.validate(request);

        assertAll(
            () -> assertTrue(hasViolation(violations, "jobName")),
            () -> assertTrue(hasViolation(violations, "directory")),
            () -> assertTrue(hasViolation(violations, "dumpFile")),
            () -> assertTrue(hasViolation(violations, "logFile")),
            () -> assertTrue(hasViolation(violations, "parallel")),
            () -> assertTrue(violations.stream().anyMatch(
                    v -> v.getPropertyPath().toString()
                            .startsWith("tables[")
            ))
        );
    }
}