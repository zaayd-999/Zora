package com.zora.zora.database.oracle.datapump.dto;

import com.zora.zora.database.oracle.datapump.enums.*;

import jakarta.validation.constraints.*;

public record DataPumpJobReference(

        @NotBlank
        @Size(max = 128)
        @Pattern(regexp = "^[A-Z][A-Z0-9_]*$")
        String jobName,

        @NotBlank
        @Size(max = 128)
        String ownerName,

        @NotNull
        PumpOperation operation,

        @NotNull
        PumpMode mode

) {}
