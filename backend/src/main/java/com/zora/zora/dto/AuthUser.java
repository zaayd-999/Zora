package com.zora.zora.dto;

public record AuthUser(
        String id,
        String username,
        String email,
        String createdAt,
        String role
) {
}
