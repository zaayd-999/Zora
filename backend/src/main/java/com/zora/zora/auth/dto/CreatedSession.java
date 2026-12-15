package com.zora.zora.auth.dto;

import java.util.UUID;

public record CreatedSession(
    UUID sessionId,
    UUID deviceId,
    String refreshToken
) {}
