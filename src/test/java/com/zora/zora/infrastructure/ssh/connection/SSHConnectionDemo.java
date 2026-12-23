
package com.zora.zora.infrastructure.ssh.connection;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.zora.zora.infrastructure.ssh.dto.SSHServerRegistrationRequest;
import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;
import com.zora.zora.infrastructure.ssh.enums.SSHServerStatus;
import com.zora.zora.infrastructure.ssh.model.SSHServer;
import com.zora.zora.infrastructure.ssh.repository.SSHServerRepository;
import com.zora.zora.infrastructure.ssh.service.SSHServerService;
import com.zora.zora.infrastructure.ssh.service.SSHHostKeyService;
import com.zora.zora.infrastructure.ssh.service.SSHConnectionService;
import com.zora.zora.infrastructure.ssh.verification.SSHHostKeyVerificationResult;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class SSHConnectionDemo {

    private static final String HOST = "192.168.11.144";
    private static final int PORT = 22;
    private static final String USERNAME = "oracle";

    private static final String TRUSTED_FINGERPRINT =
            "SHA256:QGIU4vSi3qzS9cY87/evFNecmgJIfZ09MBkcj3AYy1c";

    @Autowired
    private SSHServerService serverService;

    @Autowired
    private SSHHostKeyService hostKeyService;

    @Autowired
    private SSHConnectionService connectionService;

    @Autowired
    private SSHServerRepository repository;

    private UUID getUserId() {

        String value = System.getenv("ZORA_TEST_USER_ID");

        assertNotNull(value, "ZORA_TEST_USER_ID is missing");

        return UUID.fromString(value);
    }

    // ==========================================
    // STEP 1: Register real SSH server
    // ==========================================

    @Test
    void registerServer() throws Exception {

        UUID userId = getUserId();

        SSHServerRegistrationRequest request =
                SSHServerRegistrationRequest.builder()
                        .name("Oracle Linux RMAN Server")
                        .host(HOST)
                        .port(PORT)
                        .sshUsername(USERNAME)
                        .keyAlgorithm(SSHKeyAlgorithm.ED25519)
                        .build();

        var response = serverService.registerServer(
                userId,
                request
        );

        var server = response.data();

        assertNotNull(server.id());
        assertNotNull(server.publicKey());

        assertEquals(
                SSHServerStatus.PENDING_SETUP,
                server.status()
        );

        System.out.println("\n=================================");
        System.out.println("SSH SERVER REGISTERED");
        System.out.println("=================================");

        System.out.println("Server ID: " + server.id());
        System.out.println("Host: " + server.host());
        System.out.println("Port: " + server.port());
        System.out.println("Username: " + server.sshUsername());
        System.out.println("Status: " + server.status());

        System.out.println("\nPUBLIC KEY:");
        System.out.println(server.publicKey());

        System.out.println("=================================");
    }

    // ==========================================
    // STEP 2: Approve trusted host fingerprint
    // ==========================================

    @Test
    void approveHostKey() throws Exception {

        UUID userId = getUserId();
        UUID serverId = getServerId();

        SSHHostKeyVerificationResult result =
                hostKeyService.approveHostKey(
                        userId,
                        serverId,
                        TRUSTED_FINGERPRINT
                );

        assertTrue(result.isTrusted());

        SSHServer server = repository
                .findByIdAndUserId(serverId, userId)
                .orElseThrow();

        assertEquals(
                TRUSTED_FINGERPRINT,
                server.hostKeyFingerprint()
        );

        assertEquals(
                SSHServerStatus.PENDING_SETUP,
                server.status()
        );

        System.out.println("\n=================================");
        System.out.println("HOST KEY APPROVED");
        System.out.println("=================================");

        System.out.println("Expected: " + result.expectedFingerprint());
        System.out.println("Actual: " + result.actualFingerprint());
        System.out.println("Status: " + result.status());
        System.out.println("Trusted: " + result.isTrusted());

        System.out.println("=================================");
    }

    // ==========================================
    // STEP 3: Authenticate to remote server
    // ==========================================

    @Test
    void authenticate() throws Exception {

        UUID userId = getUserId();
        UUID serverId = getServerId();

        System.out.println("\n=================================");
        System.out.println("ZORA SSH AUTHENTICATION");
        System.out.println("=================================");

        try (
                SSHConnection connection =
                        connectionService.connect(userId, serverId)
        ) {

            assertTrue(connection.isConnected());
            assertFalse(connection.isClosed());

            assertEquals(
                    serverId,
                    connection.getServerId()
            );

            System.out.println("Authentication: SUCCESS");
            System.out.println("Connected: " + connection.isConnected());
            System.out.println("Connected at: " + connection.getConnectedAt());

            try (var session = connection.openSession()) {

                assertNotNull(session);

                System.out.println("SSH session: OPENED");
            }
        }

        SSHServer server = repository
                .findByIdAndUserId(serverId, userId)
                .orElseThrow();

        assertEquals(
                SSHServerStatus.VERIFIED,
                server.status()
        );

        assertNotNull(server.verifiedAt());
        assertNotNull(server.lastConnectedAt());

        System.out.println("Database status: " + server.status());
        System.out.println("Verified at: " + server.verifiedAt());
        System.out.println("Last connected: " + server.lastConnectedAt());
        System.out.println("SSH connection: CLOSED");

        System.out.println("=================================");
    }

    private UUID getServerId() {

        String value = System.getenv("ZORA_TEST_SERVER_ID");

        assertNotNull(value, "ZORA_TEST_SERVER_ID is missing");

        return UUID.fromString(value);
    }
}
