package com.zora.zora.model;

public record Pdb(
        String name,
        int conId,
        String openMode,
        boolean restricted,
        Long sizeBytes,
        String createdAt,
        String status,
        String savedState,
        Integer activeSessions
) {
}
