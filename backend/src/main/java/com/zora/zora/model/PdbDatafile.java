package com.zora.zora.model;

public record PdbDatafile(
        String fileName,
        String tablespaceName,
        long sizeBytes,
        long freeBytes,
        String status
) {
}
