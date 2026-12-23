package com.zora.zora.infrastructure.ssh.service;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.Commit;
import org.springframework.transaction.annotation.Transactional;

import com.zora.zora.common.api.ApiResponse;

import com.zora.zora.infrastructure.ssh.dto.SSHServerResponse;
import com.zora.zora.infrastructure.ssh.dto.SSHServerRegistrationRequest;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;
import com.zora.zora.infrastructure.ssh.enums.SSHServerStatus;

import com.zora.zora.infrastructure.ssh.model.SSHServer;
import com.zora.zora.infrastructure.ssh.repository.SSHServerRepository;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class SSHServerPersistenceTest {

    @Autowired
    private SSHServerService service;

    @Autowired
    private SSHServerRepository repository;

    private UUID userId;

    @BeforeEach
    void setUp() {

        String testUserId = System.getenv("ZORA_TEST_USER_ID");

        assertNotNull(
                testUserId,
                "ZORA_TEST_USER_ID environment variable is missing"
        );

        userId = UUID.fromString(testUserId);
    }

    @Test
    @Commit
    void shouldRegisterAndPersistSSHServer() throws Exception {

        // 1. Create the registration request

        SSHServerRegistrationRequest request =
                SSHServerRegistrationRequest.builder()
                        .name("Zora Persistence Test")
                        .host("ssh-" + UUID.randomUUID() + ".invalid")
                        .port(22)
                        .sshUsername("oracle")
                        .keyAlgorithm(SSHKeyAlgorithm.ED25519)
                        .build();

        // 2. Register the SSH server

        ApiResponse<SSHServerResponse> response =
                service.registerServer(userId, request);

        assertNotNull(response);
        assertNotNull(response.data());
        assertNotNull(response.data().id());

        UUID serverId = response.data().id();

        // 3. Retrieve the server from PostgreSQL

        SSHServer server = repository
                .findByIdAndUserId(serverId, userId)
                .orElseThrow(() -> new AssertionError(
                        "SSH server was not found in PostgreSQL"
                ));

        // 4. Validate persisted information

        assertEquals(serverId, server.id());
        assertEquals(userId, server.userId());
        assertEquals(request.name(), server.name());
        assertEquals(request.host(), server.host());
        assertEquals(request.port().intValue(), server.port());
        assertEquals(request.sshUsername(), server.sshUsername());

        assertEquals(
                SSHKeyAlgorithm.ED25519,
                server.keyAlgorithm()
        );

        assertEquals(
                SSHServerStatus.PENDING_SETUP,
                server.status()
        );

        // 5. Validate the stored keys

        assertNotNull(server.publicKey());

        assertTrue(
                server.publicKey().startsWith("ssh-ed25519 ")
        );

        assertNotNull(server.privateKeyEncrypted());

        assertFalse(
                server.privateKeyEncrypted().isBlank()
        );

        assertFalse(
                server.privateKeyEncrypted()
                        .contains("BEGIN PRIVATE KEY")
        );

        assertTrue(server.encryptionKeyVersion() >= 1);

        // 6. Validate timestamps and initial state

        assertNotNull(server.createdAt());
        assertNotNull(server.updatedAt());

        assertNull(server.hostKeyFingerprint());
        assertNull(server.verifiedAt());
        assertNull(server.lastConnectedAt());

        assertEquals(
                "SSH_SERVER_REGISTERED",
                response.extras().code()
        );

        // 7. Display the result without exposing private keys

        System.out.println();
        System.out.println("========================================");
        System.out.println("       SSH SERVER PERSISTENCE TEST");
        System.out.println("========================================");
        System.out.println("Server ID       : " + server.id());
        System.out.println("User ID         : " + server.userId());
        System.out.println("Name            : " + server.name());
        System.out.println("Host            : " + server.host());
        System.out.println("Port            : " + server.port());
        System.out.println("SSH Username    : " + server.sshUsername());
        System.out.println("Key Algorithm   : " + server.keyAlgorithm());
        System.out.println("Key Version     : " + server.encryptionKeyVersion());
        System.out.println("Status          : " + server.status());
        System.out.println("Created At      : " + server.createdAt());
        System.out.println("Encrypted Size  : " +
                server.privateKeyEncrypted().length());
        System.out.println("Public Key      : " + server.publicKey());
        System.out.println("----------------------------------------");
        System.out.println("All assertions passed.");
        System.out.println("Transaction will be committed.");
        System.out.println("========================================");
    }
}