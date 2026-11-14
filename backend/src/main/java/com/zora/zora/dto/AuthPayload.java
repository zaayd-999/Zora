package com.zora.zora.dto;

public record AuthPayload(
    String accessToken,
    String refreshToken,
    AuthUser user
) {

}
