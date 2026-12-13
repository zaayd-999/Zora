package com.zora.zora.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
public record VerifyResetCodeInput(
        @NotBlank String usernameOrEmail,
        @NotBlank @Pattern(regexp = "[0-9]{12}") String code
) {
}
