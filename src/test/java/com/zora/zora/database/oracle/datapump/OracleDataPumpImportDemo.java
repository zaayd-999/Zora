package com.zora.zora.database.oracle.datapump;

import com.zora.zora.database.oracle.connection.OracleDatabaseService;
import com.zora.zora.database.oracle.datapump.dto.*;
import com.zora.zora.database.oracle.datapump.enums.*;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import java.util.List;

public class OracleDataPumpImportDemo {

    public static void main(String[] args) throws Exception {

        String password = System.getenv("ORACLE_TEST_PASSWORD");

        if (password == null || password.isBlank()) {
        throw new IllegalStateException(
                "ORACLE_TEST_PASSWORD is not configured"
        );
        }

        OracleDatabaseService databaseService =
                new OracleDatabaseService(
                        "192.168.1.3",
                        1521,
                        "pdb_test",
                        "ZORA_TEST",
                        password
                );

        try (ValidatorFactory factory =
                     Validation.buildDefaultValidatorFactory()) {

            databaseService.connect();

            System.out.println("Connected to Oracle successfully.");

            OracleDataPumpService dataPumpService =
                    new OracleDataPumpService(
                            databaseService,
                            factory.getValidator()
                    );

            DataPumpImportRequest request =
        new DataPumpImportRequest(
                "ZORA_RENAME_RETRY_01",
                PumpMode.TABLE,
                "DATA_PUMP_DIR",
                List.of("zora_comp_meta_01.dmp"),
                "zora_rename_retry_01.log",
                List.of(),
                List.of("ZORA_TEST.CUSTOMERS"),
                List.of(),
                1,
                PumpContent.ALL,
                TableExistsAction.SKIP,
                List.of(
                        new SchemaRemap(
                                "ZORA_TEST",
                                "ZORA_BATCH_RENAME"
                        )
                ),
                List.of(),
                List.of(
                        new TableRemap(
                                "ZORA_TEST",
                                "CUSTOMERS",
                                "CUSTOMERS_COPY"
                        )
                )
        );

            System.out.println("\n================================");
            System.out.println("STARTING " + request.mode() + " IMPORT");
            System.out.println("================================");

            System.out.println("Job name     : " + request.jobName());
            System.out.println("Mode         : " + request.mode());
            System.out.println("Directory    : " + request.directory());
            System.out.println("Dump files   : " + request.dumpFiles());
            System.out.println("Log file     : " + request.logFile());
            System.out.println("Schemas      : " + request.schemas());
            System.out.println("Parallel     : " + request.parallel());
            System.out.println("Content      : " + request.content());
            System.out.println("Table action : " + request.tableExistsAction());
            System.out.println("Schema remap : " + request.schemaRemaps());

            long startTime = System.currentTimeMillis();

            DataPumpJobReference reference =
                    dataPumpService.startImport(request);

            System.out.println("\n================================");
            System.out.println("IMPORT JOB STARTED");
            System.out.println("================================");

            System.out.println("Job name  : " + reference.jobName());
            System.out.println("Owner     : " + reference.ownerName());
            System.out.println("Operation : " + reference.operation());
            System.out.println("Mode      : " + reference.mode());

            System.out.println(
                    "Submission time: "
                            + (System.currentTimeMillis() - startTime)
                            + " ms"
            );

            monitorJob(dataPumpService, reference);

        } catch (ConstraintViolationException e) {

            System.err.println("\nREQUEST VALIDATION FAILED");

            e.getConstraintViolations().forEach(violation ->
                    System.err.println(
                            violation.getPropertyPath()
                                    + ": "
                                    + violation.getMessage()
                    )
            );

            throw e;

        } catch (Exception e) {

            System.err.println("\nIMPORT FAILED");
            System.err.println(e.getMessage());

            throw e;

        } finally {

            databaseService.disconnect();

            System.out.println("\nDisconnected from Oracle.");
        }
    }

    private static void monitorJob(
            OracleDataPumpService service,
            DataPumpJobReference reference
    ) throws Exception {

        System.out.println("\n================================");
        System.out.println("MONITORING IMPORT JOB");
        System.out.println("================================");

        for (int attempt = 1; attempt <= 600; attempt++) {

            DataPumpJobStatus status = service.listJobs()
                    .stream()
                    .filter(job ->
                            job.jobName().equals(reference.jobName())
                                    && job.ownerName().equals(
                                    reference.ownerName()
                            )
                    )
                    .findFirst()
                    .orElse(null);

            if (status == null) {

                System.out.println(
                        "Job is no longer listed. "
                                + "Check the import log for the final result."
                );

                return;
            }

            System.out.printf(
                    "[%03d] State: %-15s | Degree: %s | Sessions: %s%n",
                    attempt,
                    status.state(),
                    status.degree(),
                    status.attachedSessions()
            );

            if (status.state() == PumpJobState.COMPLETED) {

                System.out.println("Job completed. Verify the import log.");

                return;
            }

            if (status.state() == PumpJobState.STOPPED
                    || status.state() == PumpJobState.NOT_RUNNING) {

                System.out.println(
                        "Job is inactive. Check the import log."
                );

                return;
            }

            Thread.sleep(1000);
        }

        System.out.println(
                "Monitoring timeout. The job may still be running."
        );
    }
}