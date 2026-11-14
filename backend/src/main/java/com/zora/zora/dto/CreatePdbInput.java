package com.zora.zora.dto;

public record CreatePdbInput(
        String name,
        String adminUser,
        String adminPassword,
        Long maxSizeBytes,
        Boolean openAfterCreate
) {
}
