package com.zora.zora.auth.dto;

public record AuthPayload(
    String accessToken,
    UserResponse user
) {}
