package com.zora.zora.auth.dto;

import jakarta.validation.constraints.NotBlank;
public record LoginInput(
        @NotBlank String usernameOrEmail,
        @NotBlank String password
) {
}
