
package com.zora.zora.infrastructure.ssh.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.stereotype.Service;

import net.schmizz.sshj.connection.channel.direct.Session;

import com.zora.zora.infrastructure.ssh.command.SSHCommandResult;
import com.zora.zora.infrastructure.ssh.connection.SSHConnection;
import com.zora.zora.infrastructure.ssh.exception.SSHCommandException;

@Service
public class SSHCommandService {

    private static final Duration DEFAULT_TIMEOUT =
            Duration.ofSeconds(60);

    private static final Duration MAX_TIMEOUT =
            Duration.ofHours(24);

    private static final int MAX_OUTPUT_SIZE =
            4 * 1024 * 1024;

    private static final int BUFFER_SIZE = 8192;

    private final SSHConnectionService connectionService;

    public SSHCommandService(
            SSHConnectionService connectionService
    ) {
        this.connectionService = connectionService;
    }

    // ==========================================
    // Execute with default timeout
    // ==========================================

    public SSHCommandResult execute(
            UUID userId,
            UUID serverId,
            String command
    ) throws IOException, GeneralSecurityException {

        return execute(
            userId,
            serverId,
            command,
            DEFAULT_TIMEOUT
        );
    }

    // ==========================================
    // Execute with custom timeout
    // ==========================================

    public SSHCommandResult execute(
            UUID userId,
            UUID serverId,
            String command,
            Duration timeout
    ) throws IOException, GeneralSecurityException {

        validateRequest(
            userId,
            serverId,
            command,
            timeout
        );

        try (
            SSHConnection connection =
                connectionService.connect(userId, serverId)
        ) {

            return executeCommand(
                connection,
                command,
                timeout
            );
        }
    }

    // ==========================================
    // Execute remote command
    // ==========================================

    private SSHCommandResult executeCommand(
            SSHConnection connection,
            String command,
            Duration timeout
    ) throws IOException {

        long startedAt = System.nanoTime();

        long deadline =
                startedAt + timeout.toNanos();

        OutputCapture stdout = new OutputCapture();
        OutputCapture stderr = new OutputCapture();

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        try (
            Session session = connection.openSession();

            Session.Command remoteCommand =
                session.exec(command)
        ) {

            Future<Void> stdoutTask = executor.submit(() -> {

                readStream(
                    remoteCommand.getInputStream(),
                    stdout
                );

                return null;
            });

            Future<Void> stderrTask = executor.submit(() -> {

                readStream(
                    remoteCommand.getErrorStream(),
                    stderr
                );

                return null;
            });

            try {

                // This service executes non-interactive commands.
                remoteCommand.getOutputStream().close();

                waitForReader(stdoutTask, deadline);
                waitForReader(stderrTask, deadline);

                long remaining = remainingNanos(deadline);

                remoteCommand.join(
                    remaining,
                    TimeUnit.NANOSECONDS
                );

                if (remoteCommand.isOpen()) {

                    return createResult(
                        stdout,
                        stderr,
                        null,
                        startedAt,
                        true
                    );
                }

                return createResult(
                    stdout,
                    stderr,
                    remoteCommand.getExitStatus(),
                    startedAt,
                    false
                );

            } catch (TimeoutException exception) {

                return createResult(
                    stdout,
                    stderr,
                    null,
                    startedAt,
                    true
                );

            } catch (InterruptedException exception) {

                Thread.currentThread().interrupt();

                throw new SSHCommandException(
                    "SSH command execution interrupted",
                    exception
                );

            } catch (ExecutionException exception) {

                throw new SSHCommandException(
                    "Failed to read SSH command output",
                    exception.getCause()
                );

            } finally {

                stdoutTask.cancel(true);
                stderrTask.cancel(true);
            }

        } finally {

            executor.shutdownNow();
        }
    }

    // ==========================================
    // Read command output
    // ==========================================

    private void readStream(
            InputStream stream,
            OutputCapture capture
    ) throws IOException {

        byte[] buffer = new byte[BUFFER_SIZE];

        int bytesRead;

        while ((bytesRead = stream.read(buffer)) != -1) {

            capture.append(buffer, bytesRead);
        }
    }

    // ==========================================
    // Wait for output reader
    // ==========================================

    private void waitForReader(
            Future<Void> task,
            long deadline
    ) throws InterruptedException,
             ExecutionException,
             TimeoutException {

        task.get(
            remainingNanos(deadline),
            TimeUnit.NANOSECONDS
        );
    }

    private long remainingNanos(
            long deadline
    ) throws TimeoutException {

        long remaining = deadline - System.nanoTime();

        if (remaining <= 0) {

            throw new TimeoutException(
                "SSH command execution timed out"
            );
        }

        return remaining;
    }

    // ==========================================
    // Create execution result
    // ==========================================

    private SSHCommandResult createResult(
            OutputCapture stdout,
            OutputCapture stderr,
            Integer exitCode,
            long startedAt,
            boolean timedOut
    ) {

        Duration duration = Duration.ofNanos(
            System.nanoTime() - startedAt
        );

        return new SSHCommandResult(
            stdout.getContent(),
            stderr.getContent(),
            exitCode,
            duration,
            timedOut,
            stdout.isTruncated(),
            stderr.isTruncated()
        );
    }

    // ==========================================
    // Validate request
    // ==========================================

    private void validateRequest(
            UUID userId,
            UUID serverId,
            String command,
            Duration timeout
    ) {

        Objects.requireNonNull(
            userId,
            "User ID must not be null"
        );

        Objects.requireNonNull(
            serverId,
            "Server ID must not be null"
        );

        Objects.requireNonNull(
            timeout,
            "Timeout must not be null"
        );

        if (command == null || command.isBlank()) {

            throw new IllegalArgumentException(
                "Command must not be null or blank"
            );
        }

        if (command.indexOf('\0') >= 0) {

            throw new IllegalArgumentException(
                "Command contains an invalid null character"
            );
        }

        if (timeout.isNegative() || timeout.isZero()) {

            throw new IllegalArgumentException(
                "Timeout must be positive"
            );
        }

        if (timeout.compareTo(MAX_TIMEOUT) > 0) {

            throw new IllegalArgumentException(
                "Timeout must not exceed 24 hours"
            );
        }
    }

    // ==========================================
    // Bounded thread-safe output capture
    // ==========================================

    private static final class OutputCapture {

        private final ByteArrayOutputStream output =
                new ByteArrayOutputStream();

        private boolean truncated;

        public synchronized void append(
                byte[] buffer,
                int length
        ) {

            int remaining =
                    MAX_OUTPUT_SIZE - output.size();

            int accepted = Math.min(
                remaining,
                length
            );

            if (accepted > 0) {

                output.write(
                    buffer,
                    0,
                    accepted
                );
            }

            if (accepted < length) {

                truncated = true;
            }
        }

        public synchronized String getContent() {

            return output.toString(
                StandardCharsets.UTF_8
            );
        }

        public synchronized boolean isTruncated() {
            return truncated;
        }
    }
}
