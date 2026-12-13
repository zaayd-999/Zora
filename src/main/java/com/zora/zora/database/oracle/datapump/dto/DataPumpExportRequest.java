package com.zora.zora.database.oracle.datapump.dto;

import java.util.List;

import com.zora.zora.database.oracle.datapump.enums.*;
import com.zora.zora.database.oracle.datapump.validation.ValidDataPumpExportRequest;

import jakarta.validation.constraints.*;

@ValidDataPumpExportRequest
public record DataPumpExportRequest (
    @NotBlank
    @Size(max= 30)
    @Pattern(
        regexp =  "^[A-Z][A-Z0-9_]*$",
        message = "Invalid Data Pump job name"
    )
    String jobName,

    @NotNull
    PumpMode mode,

    @NotBlank
    @Size(max = 128)
    @Pattern(
        regexp = "^[A-Z][A-Z0-9_]*$",
        message = "Invalid Oracle directory name"
    )
    String directory,

    @NotBlank
    @Size(max = 255)
    @Pattern(
        regexp = "^[a-zA-Z0-9_-]+(?:%U)?\\.dmp$",
        message = "Invalid dump filename"
    )
    String dumpFile,

    @NotBlank
    @Size(max = 255)
    @Pattern(
        regexp = "^[a-zA-Z0-9_-]+\\.log$",
        message = "Invalid log filename"
    )
    String logFile,

    List<
        @NotBlank 
        @Size(max = 128)
        @Pattern(regexp = "^[A-Z][A-Z0-9_$#]*$")
        String
    > schemas,

    List<
        @NotBlank
        @Pattern(
            regexp = "^[A-Z][A-Z0-9_$#]{0,127}\\.[A-Z][A-Z0-9_$#]{0,127}$",
            message = "Expected SCHEMA.TABLE format"
        )
        String
    > tables,

    List<
        @NotBlank
        @Size(max = 128)
        @Pattern(regexp = "^[A-Z][A-Z0-9_$#]*$")
        String
    > tablespaces,

    @Min(value = 1, message = "Parallelism must be at least 1")
    int parallel,

    @NotNull
    PumpContent content,

    @NotNull
    PumpCompression compression,

    boolean reuseDumpFiles
) {}
