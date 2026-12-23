package com.zora.zora.database.oracle.validation;

import com.zora.zora.database.oracle.datapump.dto.DataPumpJobStatus;
import com.zora.zora.database.oracle.datapump.enums.*;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.*;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class DataPumpJobStatusTest {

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

    private DataPumpJobStatus createStatus(
            PumpJobState state,
            Integer percentDone,
            Integer degree,
            Integer attachedSessions,
            Integer errorCount) {

        return new DataPumpJobStatus(
                "ZORA_EXPORT_01",
                "HR",
                PumpOperation.EXPORT,
                PumpMode.SCHEMA,
                state,
                percentDone,
                degree,
                attachedSessions,
                errorCount,
                Instant.now()
        );
    }

    private void assertValid(DataPumpJobStatus status) {

        var violations = validator.validate(status);

        assertTrue(
                violations.isEmpty(),
                () -> "Unexpected violations: " + violations
        );
    }

    private void assertInvalid(
            DataPumpJobStatus status,
            String field) {

        var violations = validator.validate(status);

        assertTrue(
                violations.stream().anyMatch(
                        v -> v.getPropertyPath()
                                .toString().equals(field)
                ),
                () -> "Expected violation for " + field
                        + ", but found: " + violations
        );
    }

    // ==========================================
    // VALID STATUS
    // ==========================================

    @Test
    void shouldAcceptExecutingJob() {
        assertValid(createStatus(
                PumpJobState.EXECUTING, 50, 4, 1, 0
        ));
    }

    @Test
    void shouldAcceptCompletedJob() {
        assertValid(createStatus(
                PumpJobState.COMPLETED, 100, 4, 0, 0
        ));
    }

    @Test
    void shouldAcceptUnavailableMetrics() {
        assertValid(createStatus(
                PumpJobState.EXECUTING,
                null, null, null, null
        ));
    }

    @Test
    void shouldAcceptZeroMetrics() {
        assertValid(createStatus(
                PumpJobState.NOT_RUNNING, 0, 0, 0, 0
        ));
    }

    @Test
    void shouldAcceptCompletedJobWithoutProgress() {
        assertValid(createStatus(
                PumpJobState.COMPLETED, null, 0, 0, 0
        ));
    }

    // ==========================================
    // INVALID METRICS
    // ==========================================

    @Test
    void shouldRejectNegativeProgress() {
        assertInvalid(createStatus(
                PumpJobState.EXECUTING, -1, 4, 1, 0
        ), "percentDone");
    }

    @Test
    void shouldRejectProgressAbove100() {
        assertInvalid(createStatus(
                PumpJobState.EXECUTING, 101, 4, 1, 0
        ), "percentDone");
    }

    @Test
    void shouldRejectNegativeDegree() {
        assertInvalid(createStatus(
                PumpJobState.EXECUTING, 50, -1, 1, 0
        ), "degree");
    }

    @Test
    void shouldRejectNegativeAttachedSessions() {
        assertInvalid(createStatus(
                PumpJobState.EXECUTING, 50, 4, -1, 0
        ), "attachedSessions");
    }

    @Test
    void shouldRejectNegativeErrorCount() {
        assertInvalid(createStatus(
                PumpJobState.EXECUTING, 50, 4, 1, -1
        ), "errorCount");
    }

    // ==========================================
    // REQUIRED FIELDS
    // ==========================================

    @Test
    void shouldRejectMissingRequiredFields() {

        var status = new DataPumpJobStatus(
                "",
                "",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        assertAll(
                () -> assertInvalid(status, "jobName"),
                () -> assertInvalid(status, "ownerName"),
                () -> assertInvalid(status, "operation"),
                () -> assertInvalid(status, "mode"),
                () -> assertInvalid(status, "state"),
                () -> assertInvalid(status, "observedAt")
        );
    }

    @Test
    void shouldRejectLongIdentifiers() {

        var status = new DataPumpJobStatus(
                "A".repeat(129),
                "B".repeat(129),
                PumpOperation.EXPORT,
                PumpMode.SCHEMA,
                PumpJobState.EXECUTING,
                50,
                4,
                1,
                0,
                Instant.now()
        );

        assertAll(
                () -> assertInvalid(status, "jobName"),
                () -> assertInvalid(status, "ownerName")
        );
    }

    @Test
    void shouldRejectFutureObservation() {

        var status = new DataPumpJobStatus(
                "ZORA_EXPORT_01",
                "HR",
                PumpOperation.EXPORT,
                PumpMode.SCHEMA,
                PumpJobState.EXECUTING,
                50,
                4,
                1,
                0,
                Instant.now().plusSeconds(3600)
        );

        assertInvalid(status, "observedAt");
    }
}