
package com.zora.zora.infrastructure.ssh.command;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.zora.zora.infrastructure.ssh.service.SSHCommandService;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class SSHCommandDemo {

    @Autowired
    private SSHCommandService commandService;

    private UUID getUserId() {

        String value = System.getenv("ZORA_TEST_USER_ID");

        assertNotNull(value);

        return UUID.fromString(value);
    }

    private UUID getServerId() {

        String value = System.getenv("ZORA_TEST_SERVER_ID");

        assertNotNull(value);

        return UUID.fromString(value);
    }

    private SSHCommandResult execute(
            String command,
            Duration timeout
    ) throws Exception {

        SSHCommandResult result = commandService.execute(
                getUserId(),
                getServerId(),
                command,
                timeout
        );

        System.out.println("\n=================================");
        System.out.println("COMMAND: " + command);
        System.out.println("=================================");

        System.out.println("STDOUT:");
        System.out.println(result.stdout());

        System.out.println("STDERR:");
        System.out.println(result.stderr());

        System.out.println("Exit code: " + result.exitCode());
        System.out.println("Duration: " + result.durationMillis() + " ms");
        System.out.println("Timed out: " + result.timedOut());
        System.out.println("Successful: " + result.isSuccessful());
        System.out.println("Truncated: " + result.isOutputTruncated());

        System.out.println("=================================");

        return result;
    }

    @Test
    void testWhoami() throws Exception {

        SSHCommandResult result = execute(
                "whoami",
                Duration.ofSeconds(10)
        );

        assertTrue(result.isSuccessful());

        assertEquals(
                "oracle",
                result.stdout().trim()
        );
    }

    @Test
    void testHostname() throws Exception {

        SSHCommandResult result = execute(
                "hostname",
                Duration.ofSeconds(10)
        );

        assertTrue(result.isSuccessful());
        assertFalse(result.stdout().isBlank());
    }

    @Test
    void testStandardError() throws Exception {

        SSHCommandResult result = execute(
                "echo 'stdout test'; echo 'stderr test' >&2",
                Duration.ofSeconds(10)
        );

        assertTrue(result.isSuccessful());

        assertEquals(
                "stdout test",
                result.stdout().trim()
        );

        assertEquals(
                "stderr test",
                result.stderr().trim()
        );
    }

    @Test
    void testExitCode() throws Exception {

        SSHCommandResult result = execute(
                "exit 42",
                Duration.ofSeconds(10)
        );

        assertEquals(
                Integer.valueOf(42),
                result.exitCode()
        );

        assertFalse(result.isSuccessful());
        assertFalse(result.timedOut());
    }

    @Test
    void testTimeout() throws Exception {

        SSHCommandResult result = execute(
                "sleep 10",
                Duration.ofSeconds(2)
        );

        assertTrue(result.timedOut());
        assertFalse(result.isSuccessful());
    }

    @Test
    void testLargeOutput() throws Exception {

        SSHCommandResult result = execute(
                "head -c 5000000 /dev/zero | tr '\\000' 'A'",
                Duration.ofSeconds(30)
        );

        assertTrue(result.isSuccessful());
        assertTrue(result.stdoutTruncated());

        assertEquals(
                4 * 1024 * 1024,
                result.stdout().length()
        );
    }

    @Test
    void testOracleEnvironment() throws Exception {

        SSHCommandResult result = execute(
                """
                whoami
                hostname
                echo "ORACLE_HOME=$ORACLE_HOME"
                echo "ORACLE_SID=$ORACLE_SID"
                command -v rman
                """,
                Duration.ofSeconds(15)
        );

        assertFalse(result.timedOut());

        // RMAN availability is diagnostic at this stage.
    }


    @Test
    void testRMAN() throws Exception {

        SSHCommandResult result = execute(
                """
                bash -lc 'rman target / <<EOF
                LIST BACKUP SUMMARY;
                EXIT;
                EOF'
                """,
                Duration.ofMinutes(2)
        );

        assertFalse(
                result.timedOut(),
                "RMAN execution timed out"
        );

        assertTrue(
                result.isSuccessful(),
                "RMAN execution failed:\n"
                        + result.stdout()
                        + "\n"
                        + result.stderr()
        );

        assertEquals(
                Integer.valueOf(0),
                result.exitCode()
        );

        assertFalse(
                result.isOutputTruncated(),
                "RMAN output was truncated"
        );

        assertTrue(
                result.stdout().contains("Recovery Manager"),
                "RMAN did not start"
        );

        assertTrue(
                result.stdout().contains("connected to target database"),
                "RMAN did not connect to Oracle Database"
        );

        assertFalse(
                result.stdout().contains("RMAN-00569")
                        || result.stderr().contains("RMAN-00569"),
                "RMAN reported an error"
        );

        assertTrue(
                result.stdout().contains("Recovery Manager complete"),
                "RMAN did not complete normally"
        );

        System.out.println("\n=================================");
        System.out.println("RMAN INTEGRATION TEST: SUCCESS");
        System.out.println("=================================");
    }



}
