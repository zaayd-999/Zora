package com.zora.zora.database.oracle.datapump.dto;

import com.zora.zora.database.oracle.datapump.enums.PumpMode;
import com.zora.zora.database.oracle.datapump.enums.PumpOperation;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import com.zora.zora.database.oracle.datapump.enums.PumpJobState;

import java.time.Instant;

public record DataPumpJobStatus(

    @NotBlank
    @Size(max = 30)
    @Pattern(regexp = "^[A-Z][A-Z0-9_]*$")
    String jobName,

    @NotBlank
    @Size(max = 128)
    String ownerName,

    @NotNull
    PumpOperation operation,

    @NotNull
    PumpMode mode,

    @NotNull
    PumpJobState state,

    @Min(0)
    @Max(100)
    Integer percentDone,

    @PositiveOrZero
    Integer degree,

    @PositiveOrZero
    Integer attachedSessions,

    @PositiveOrZero
    Integer errorCount,

    @NotNull
    @PastOrPresent
    Instant observedAt

) {}
