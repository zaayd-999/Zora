
package com.zora.zora.infrastructure.ssh.verification;

import java.security.PublicKey;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import net.schmizz.sshj.transport.verification.HostKeyVerifier;

import com.zora.zora.infrastructure.ssh.enums.SSHHostKeyVerificationStatus;

public final class SSHHostKeyVerifier implements HostKeyVerifier {

    private final String expectedFingerprint;

    private volatile SSHHostKeyVerificationResult verificationResult;

    public SSHHostKeyVerifier(String expectedFingerprint) {

        if (Objects.nonNull(expectedFingerprint)
                && expectedFingerprint.isBlank()) {
            throw new IllegalArgumentException(
                "Expected fingerprint must not be blank"
            );
        }

        this.expectedFingerprint = expectedFingerprint;
    }

    @Override
    public boolean verify(
            String hostname,
            int port,
            PublicKey publicKey
    ) {

        verificationResult = null;

        if (Objects.isNull(publicKey)) {
            return false;
        }

        try {

            String actualFingerprint =
                    SSHHostKeyFingerprint.calculate(publicKey);

            SSHHostKeyVerificationStatus status =
                    determineStatus(actualFingerprint);

            verificationResult = new SSHHostKeyVerificationResult(
                status,
                expectedFingerprint,
                actualFingerprint
            );

            return verificationResult.isTrusted();

        } catch (NoSuchAlgorithmException | RuntimeException exception) {

            verificationResult = null;

            return false;
        }
    }

    @Override
    public List<String> findExistingAlgorithms(
            String hostname,
            int port
    ) {
        return Collections.emptyList();
    }

    private SSHHostKeyVerificationStatus determineStatus(
            String actualFingerprint
    ) {

        if (Objects.isNull(expectedFingerprint)) {
            return SSHHostKeyVerificationStatus.NOT_TRUSTED;
        }

        if (expectedFingerprint.equals(actualFingerprint)) {
            return SSHHostKeyVerificationStatus.MATCHED;
        }

        return SSHHostKeyVerificationStatus.MISMATCHED;
    }

    public SSHHostKeyVerificationResult getVerificationResult() {
        return verificationResult;
    }

    public String getExpectedFingerprint() {
        return expectedFingerprint;
    }
}
