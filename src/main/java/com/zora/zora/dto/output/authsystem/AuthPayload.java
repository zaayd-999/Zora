package com.zora.zora.dto.input;

import com.zora.zora.model.authsystem.User;

public record AuthPayload(
    String accessToken,
    String refreshToken,
    User user
) {

}
