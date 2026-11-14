package com.zora.zora.model;

public record PdbSession(
        int sid,
        int serial,
        String username,
        String status,
        String program,
        String logonTime
) {
}
