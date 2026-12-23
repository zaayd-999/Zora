
package com.zora.zora.infrastructure.ssh.command;

import java.time.Duration;
import java.util.Objects;

public record SSHCommandResult(
        String stdout,
        String stderr,
        Integer exitCode,
        Duration duration,
        boolean timedOut,
        boolean stdoutTruncated,
        boolean stderrTruncated
) {

    public SSHCommandResult {

        Objects.requireNonNull(stdout, "stdout must not be null");
        Objects.requireNonNull(stderr, "stderr must not be null");
        Objects.requireNonNull(duration, "Duration must not be null");

        if (duration.isNegative()) {
            throw new IllegalArgumentException(
                "Duration must not be negative"
            );
        }
    }

    public boolean isSuccessful() {

        return !timedOut
                && exitCode != null
                && exitCode == 0;
    }

    public boolean hasOutput() {
        return !stdout.isEmpty();
    }

    public boolean hasErrorOutput() {
        return !stderr.isEmpty();
    }

    public boolean isOutputTruncated() {
        return stdoutTruncated || stderrTruncated;
    }

    public long durationMillis() {
        return duration.toMillis();
    }

    @Override
    public String toString() {

        return "SSHCommandResult[" +
                "exitCode=" + exitCode +
                ", duration=" + duration +
                ", timedOut=" + timedOut +
                ", successful=" + isSuccessful() +
                ", stdoutTruncated=" + stdoutTruncated +
                ", stderrTruncated=" + stderrTruncated +
                "]";
    }
}
