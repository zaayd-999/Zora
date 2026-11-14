package com.zora.zora.dto;

public record PdbActionInput(
        String pdbName,
        String mode,
        Boolean immediate,
        String adminUser,
        String adminPassword,
        Long maxSizeBytes,
        Boolean openAfterCreate
) {
}
