package com.zora.zora.auth.dto;

import jakarta.validation.constraints.NotBlank;
public record PasswordRecoveryInput(
        @NotBlank String usernameOrEmail
) {
}
