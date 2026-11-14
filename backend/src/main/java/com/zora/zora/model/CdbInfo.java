package com.zora.zora.model;

public record CdbInfo(
        String name,
        String version,
        String status,
        String openMode,
        String logMode,
        String role,
        String charset,
        int uptimeSeconds,
        String host,
        boolean isCdb
) {
}
