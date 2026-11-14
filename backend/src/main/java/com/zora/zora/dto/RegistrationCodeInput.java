package com.zora.zora.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record RegistrationCodeInput(
        @NotBlank @Email String email
) {
}
