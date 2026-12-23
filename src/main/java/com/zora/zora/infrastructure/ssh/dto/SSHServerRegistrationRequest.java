package com.zora.zora.infrastructure.ssh.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

import lombok.Builder;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;

@Builder
public record SSHServerRegistrationRequest(

        @NotBlank
        @Size(max = 100)
        String name,

        @NotBlank
        @Size(max = 255)
        String host,

        @NotNull
        @Min(1)
        @Max(65535)
        Integer port,

        @NotBlank
        @Size(max = 100)
        String sshUsername,

        @NotNull
        SSHKeyAlgorithm keyAlgorithm

) {}