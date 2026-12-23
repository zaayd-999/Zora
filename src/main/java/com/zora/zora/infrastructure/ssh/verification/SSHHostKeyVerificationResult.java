package com.zora.zora.infrastructure.ssh.verification;

import java.util.Objects;

import com.zora.zora.infrastructure.ssh.enums.SSHHostKeyVerificationStatus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SSHHostKeyVerificationResult(
    @NotNull SSHHostKeyVerificationStatus status,
    String expectedFingerprint,
    @NotBlank String actualFingerprint
) {

    public SSHHostKeyVerificationResult {

        if (Objects.isNull(status)) {
            throw new IllegalArgumentException(
                "Verification status must not be null"
            );
        }

        if (Objects.isNull(actualFingerprint)
                || actualFingerprint.isBlank()) {
            throw new IllegalArgumentException(
                "Actual fingerprint must not be null or blank"
            );
        }

        if (Objects.nonNull(expectedFingerprint)
                && expectedFingerprint.isBlank()) {
            throw new IllegalArgumentException(
                "Expected fingerprint must not be blank"
            );
        }

        switch (status) {

            case MATCHED -> {
                if (!actualFingerprint.equals(expectedFingerprint)) {
                    throw new IllegalArgumentException(
                        "MATCHED requires identical fingerprints"
                    );
                }
            }

            case MISMATCHED -> {
                if (Objects.isNull(expectedFingerprint)
                        || actualFingerprint.equals(expectedFingerprint)) {
                    throw new IllegalArgumentException(
                        "MISMATCHED requires two different fingerprints"
                    );
                }
            }

            case NOT_TRUSTED -> {
                if (Objects.nonNull(expectedFingerprint)) {
                    throw new IllegalArgumentException(
                        "NOT_TRUSTED requires a null expected fingerprint"
                    );
                }
            }

            default -> throw new IllegalArgumentException(
                "Unsupported verification status"
            );
        }
    }

    public boolean isTrusted() {
        return status == SSHHostKeyVerificationStatus.MATCHED;
    }
}