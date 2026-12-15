package com.zora.zora.database.oracle.datapump.dto;

import jakarta.validation.constraints.*;

public record TableRemap(

        @NotBlank
        @Size(max = 128)
        @Pattern(regexp = "^[A-Z][A-Z0-9_$#]*$")
        String schema,

        @NotBlank
        @Size(max = 128)
        @Pattern(regexp = "^[A-Z][A-Z0-9_$#]*$")
        String source,

        @NotBlank
        @Size(max = 128)
        @Pattern(regexp = "^[A-Z][A-Z0-9_$#]*$")
        String target

) {}
