package com.zora.zora.model;

public record PdbJob(
        String id,
        String status,
        String message,
        String errorCode,
        String errorMessage
) {
}
