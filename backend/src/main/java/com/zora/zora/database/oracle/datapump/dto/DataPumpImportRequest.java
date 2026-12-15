package com.zora.zora.database.oracle.datapump.dto;

import com.zora.zora.database.oracle.datapump.enums.*;
import com.zora.zora.database.oracle.datapump.validation.ValidDataPumpImportRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

@ValidDataPumpImportRequest
public record DataPumpImportRequest(

        @NotBlank
        @Size(max = 30)
        @Pattern(regexp = "^[A-Z][A-Z0-9_]*$")
        String jobName,

        @NotNull
        PumpMode mode,

        @NotBlank
        @Size(max = 128)
        @Pattern(regexp = "^[A-Z][A-Z0-9_]*$")
        String directory,

        @NotEmpty
        List<
                @NotBlank
                @Size(max = 255)
                @Pattern(regexp = "^[a-zA-Z0-9_-]+(?:%U)?\\.dmp$")
                String
        > dumpFiles,

        @NotBlank
        @Size(max = 255)
        @Pattern(regexp = "^[a-zA-Z0-9_-]+\\.log$")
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
                    regexp = "^[A-Z][A-Z0-9_$#]{0,127}\\.[A-Z][A-Z0-9_$#]{0,127}$"
                )
                String
        > tables,

        List<
                @NotBlank
                @Size(max = 128)
                @Pattern(regexp = "^[A-Z][A-Z0-9_$#]*$")
                String
        > tablespaces,

        @Min(value = 1)
        int parallel,

        @NotNull
        PumpContent content,

        @NotNull
        TableExistsAction tableExistsAction,

        List<@NotNull @Valid SchemaRemap> schemaRemaps,

        List<@NotNull @Valid TablespaceRemap> tablespaceRemaps,

        List<@NotNull @Valid TableRemap> tableRemaps

) {}
