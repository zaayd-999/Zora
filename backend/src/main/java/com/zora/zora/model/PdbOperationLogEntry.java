package com.zora.zora.model;

public record PdbOperationLogEntry(
        String id,
        String timestamp,
        String user,
        String action,
        String target,
        String status,
        String errorCode
) {
}
