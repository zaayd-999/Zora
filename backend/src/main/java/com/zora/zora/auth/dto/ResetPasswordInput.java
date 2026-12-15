package com.zora.zora.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordInput(
        @NotBlank String usernameOrEmail,
        @NotBlank @Size(min = 8, max = 72) String password
) {
}
