package com.zora.zora.database.oracle.datapump;

import com.zora.zora.database.oracle.connection.OracleDatabaseService;
import com.zora.zora.database.oracle.datapump.dto.DataPumpExportRequest;
import com.zora.zora.database.oracle.datapump.dto.DataPumpJobReference;
import com.zora.zora.database.oracle.datapump.dto.DataPumpJobStatus;
import com.zora.zora.database.oracle.datapump.enums.PumpMode;
import com.zora.zora.database.oracle.datapump.enums.PumpContent;
import com.zora.zora.database.oracle.datapump.enums.PumpCompression;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.ConstraintViolationException;

import java.util.List;

public class OracleDataPumpServiceDemo {

    public static void main(String[] args) throws Exception {

        OracleDatabaseService databaseService =
                new OracleDatabaseService(
                        "192.168.1.3",
                        1521,
                        "pdb_test",
                        "ZORA_TEST",
                        System.getenv("ORACLE_TEST_PASSWORD")
                );

        try (ValidatorFactory factory =
                     Validation.buildDefaultValidatorFactory()) {

            section("ORACLE CONNECTION");

            databaseService.connect();

            System.out.println("Connected successfully!");

            OracleDataPumpService pumpService =
                    new OracleDataPumpService(
                            databaseService,
                            factory.getValidator()
                    );

            section("EXPORT REQUEST");

            DataPumpExportRequest request =
                    new DataPumpExportRequest(
                        "ZORA_COMP_META_01",
                        PumpMode.SCHEMA,
                        "DATA_PUMP_DIR",
                        "zora_comp_meta_01.dmp",
                        "zora_comp_meta_01.log",
                        List.of("ZORA_TEST"),
                        List.of(),
                        List.of(),
                        1,
                        PumpContent.ALL,
                        PumpCompression.METADATA_ONLY,
                        false
                    );

            System.out.println("Job name    : " + request.jobName());
            System.out.println("Mode        : " + request.mode());
            System.out.println("Directory   : " + request.directory());
            System.out.println("Dump file   : " + request.dumpFile());
            System.out.println("Log file    : " + request.logFile());
            System.out.println("Schemas     : " + request.schemas());
            System.out.println("Parallel    : " + request.parallel());
            System.out.println("Content     : " + request.content());
            System.out.println("Compression : " + request.compression());
            System.out.println("Reuse files : " + request.reuseDumpFiles());

            section("REQUEST VALIDATION");

            var violations =
                    factory.getValidator().validate(request);

            if (!violations.isEmpty()) {
                throw new ConstraintViolationException(violations);
            }

            System.out.println("Request validation passed.");

            section("STARTING SCHEMA EXPORT");

            long startTime = System.nanoTime();

            DataPumpJobReference job =
                    pumpService.startExport(request);

            double elapsed =
                    (System.nanoTime() - startTime) / 1_000_000_000.0;

            section("EXPORT JOB SUBMITTED");

            System.out.println("Job name  : " + job.jobName());
            System.out.println("Owner     : " + job.ownerName());
            System.out.println("Operation : " + job.operation());
            System.out.println("Mode      : " + job.mode());

            System.out.printf(
                    "Submission time: %.3f seconds%n",
                    elapsed
            );

            section("MONITORING EXPORT JOB");

            monitorJob(pumpService, job);

        } catch (ConstraintViolationException e) {

            section("VALIDATION FAILED");

            e.getConstraintViolations().forEach(violation ->
                    System.err.println(
                            violation.getPropertyPath()
                                    + " -> "
                                    + violation.getMessage()
                    )
            );

            throw e;

        } catch (Exception e) {

            section("EXPORT FAILED");

            System.err.println(e.getMessage());

            throw e;

        } finally {

            databaseService.disconnect();

            System.out.println("\nOracle connection closed.");
        }
    }

    private static void monitorJob(
            OracleDataPumpService pumpService,
            DataPumpJobReference job) throws Exception {

        for (int attempt = 1; attempt <= 60; attempt++) {

            List<DataPumpJobStatus> jobs =
                    pumpService.listJobs();

            DataPumpJobStatus status = jobs.stream()
                    .filter(j ->
                            j.jobName().equals(job.jobName())
                                    && j.ownerName().equals(job.ownerName())
                    )
                    .findFirst()
                    .orElse(null);

            if (status == null) {

                System.out.println(
                        "Job is no longer visible in DBA_DATAPUMP_JOBS."
                );

                System.out.println(
                        "Check the export log to confirm the final result."
                );

                return;
            }

            System.out.printf(
                    "[%02d] State: %-15s | Degree: %s | Sessions: %s%n",
                    attempt,
                    status.state(),
                    status.degree(),
                    status.attachedSessions()
            );

            switch (status.state()) {

                case COMPLETED -> {
                    System.out.println("Export completed.");
                    return;
                }

                case STOPPED, NOT_RUNNING -> {
                    System.out.println(
                            "Job is not running. Check the export log."
                    );
                    return;
                }

                default -> Thread.sleep(1000);
            }
        }

        System.out.println(
                "Monitoring timeout. The job may still be running."
        );
    }

    private static void section(String title) {

        System.out.println();
        System.out.println("=".repeat(65));
        System.out.println(title);
        System.out.println("=".repeat(65));
    }
}