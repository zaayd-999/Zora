package com.zora.zora.infrastructure.ssh.service;

import java.util.Base64;
import java.util.UUID;
import java.util.Objects;
import java.util.Arrays;

import javax.crypto.AEADBadTagException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import jakarta.validation.ConstraintViolationException;

import com.zora.zora.common.api.ApiResponse;

import com.zora.zora.infrastructure.ssh.dto.SSHServerResponse;
import com.zora.zora.infrastructure.ssh.dto.SSHServerRegistrationRequest;

import com.zora.zora.infrastructure.ssh.model.SSHServer;
import com.zora.zora.infrastructure.ssh.repository.SSHServerRepository;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;
import com.zora.zora.infrastructure.ssh.enums.SSHServerStatus;

import com.zora.zora.infrastructure.ssh.encryption.EncryptedSSHKey;
import com.zora.zora.infrastructure.ssh.encryption.SSHKeyEncryption;
import com.zora.zora.infrastructure.ssh.encryption.context.SSHKeyEncryptionContext;
import com.zora.zora.infrastructure.ssh.encryption.enums.EncryptionAlgorithm;
import com.zora.zora.infrastructure.ssh.encryption.exception.SSHKeyEncryptionException;
import com.zora.zora.infrastructure.ssh.encryption.strategy.SSHKeyEncryptionProvider;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class SSHServerServiceTest {

    @Autowired
    private SSHServerService service;

    @Autowired
    private SSHServerRepository repository;

    private SSHKeyEncryption encryption;

    private UUID userId;

    @BeforeEach
    void setUp() {

        String configuredUserId = System.getenv("ZORA_TEST_USER_ID");

        assertNotNull(
                configuredUserId,
                "ZORA_TEST_USER_ID must be configured"
        );

        userId = UUID.fromString(configuredUserId);

        encryption = SSHKeyEncryptionProvider
                .getInstance()
                .getStrategy(EncryptionAlgorithm.AES_256_GCM);
    }

    // ==========================================
    // REGISTRATION TESTS
    // ==========================================

    @Test
    void shouldRegisterEd25519Server() throws Exception {

        var request = createRequest(SSHKeyAlgorithm.ED25519);

        var response = service.registerServer(userId, request);

        assertNotNull(response);
        assertNotNull(response.data());
        assertNotNull(response.data().id());

        assertEquals(
                SSHKeyAlgorithm.ED25519,
                response.data().keyAlgorithm()
        );

        assertTrue(
                response.data().publicKey()
                        .startsWith("ssh-ed25519 ")
        );

        assertEquals(
                "SSH_SERVER_REGISTERED",
                response.extras().code()
        );
    }

    @Test
    void shouldRegisterRSAServer() throws Exception {

        var request = createRequest(SSHKeyAlgorithm.RSA);

        var response = service.registerServer(userId, request);

        assertNotNull(response.data());

        assertEquals(
                SSHKeyAlgorithm.RSA,
                response.data().keyAlgorithm()
        );

        assertTrue(
                response.data().publicKey()
                        .startsWith("ssh-rsa ")
        );
    }

    // ==========================================
    // PERSISTENCE TESTS
    // ==========================================

    @Test
    void shouldPersistServerCorrectly() throws Exception {

        var request = createRequest(SSHKeyAlgorithm.ED25519);

        var response = service.registerServer(userId, request);

        SSHServer server = findServer(response);

        assertAll(
                () -> assertEquals(userId, server.userId()),
                () -> assertEquals(request.name(), server.name()),
                () -> assertEquals(request.host(), server.host()),
                () -> assertEquals(
                        request.port().intValue(), server.port()
                ),
                () -> assertEquals(
                        request.sshUsername(), server.sshUsername()
                ),
                () -> assertEquals(
                        request.keyAlgorithm(), server.keyAlgorithm()
                ),
                () -> assertEquals(
                        response.data().publicKey(), server.publicKey()
                )
        );
    }

    @Test
    void shouldPreserveGeneratedUUID() throws Exception {

        var response = service.registerServer(
                userId,
                createRequest(SSHKeyAlgorithm.ED25519)
        );

        SSHServer server = findServer(response);

        assertEquals(response.data().id(), server.id());
    }

    @Test
    void shouldInitializeServerStatus() throws Exception {

        SSHServer server = registerAndRetrieve(
                SSHKeyAlgorithm.ED25519
        );

        assertAll(
                () -> assertEquals(
                        SSHServerStatus.PENDING_SETUP,
                        server.status()
                ),
                () -> assertNull(server.hostKeyFingerprint()),
                () -> assertNull(server.verifiedAt()),
                () -> assertNull(server.lastConnectedAt()),
                () -> assertNotNull(server.createdAt()),
                () -> assertNotNull(server.updatedAt()),
                () -> assertEquals(
                        server.createdAt(), server.updatedAt()
                )
        );
    }

    // ==========================================
    // ENCRYPTION TESTS
    // ==========================================

    @Test
    void shouldStoreEncryptedPrivateKey() throws Exception {

        SSHServer server = registerAndRetrieve(
                SSHKeyAlgorithm.ED25519
        );

        String payload = server.privateKeyEncrypted();

        assertNotNull(payload);
        assertFalse(payload.isBlank());
        assertFalse(payload.contains("BEGIN PRIVATE KEY"));

        byte[] decoded = assertDoesNotThrow(
                () -> Base64.getDecoder().decode(payload)
        );

        assertTrue(decoded.length > 28);
        assertTrue(decoded.length <= 16412);

        assertTrue(server.encryptionKeyVersion() >= 1);

        String plaintext = decryptServerKey(server);

        assertNotEquals(plaintext, payload);
    }

    @Test
    void shouldDecryptStoredEd25519PrivateKey() throws Exception {

        SSHServer server = registerAndRetrieve(
                SSHKeyAlgorithm.ED25519
        );

        String privateKey = decryptServerKey(server);

        assertNotNull(privateKey);
        assertTrue(privateKey.startsWith(
                "-----BEGIN PRIVATE KEY-----"
        ));
        assertTrue(privateKey.trim().endsWith(
                "-----END PRIVATE KEY-----"
        ));
    }

    @Test
    void shouldDecryptStoredRSAPrivateKey() throws Exception {

        SSHServer server = registerAndRetrieve(
                SSHKeyAlgorithm.RSA
        );

        String privateKey = decryptServerKey(server);

        assertNotNull(privateKey);
        assertTrue(privateKey.startsWith(
                "-----BEGIN PRIVATE KEY-----"
        ));
        assertTrue(privateKey.trim().endsWith(
                "-----END PRIVATE KEY-----"
        ));
    }

    @Test
    void shouldRejectIncorrectUserContext() throws Exception {

        SSHServer server = registerAndRetrieve(
                SSHKeyAlgorithm.ED25519
        );

        var encryptedKey = toEncryptedKey(server);

        var wrongContext = new SSHKeyEncryptionContext(
                differentUUID(userId),
                server.id()
        );

        var exception = assertThrows(
                SSHKeyEncryptionException.class,
                () -> encryption.decrypt(
                        encryptedKey, wrongContext
                )
        );

        assertInstanceOf(
                AEADBadTagException.class,
                exception.getCause()
        );
    }

    @Test
    void shouldRejectIncorrectServerContext() throws Exception {

        SSHServer server = registerAndRetrieve(
                SSHKeyAlgorithm.ED25519
        );

        var encryptedKey = toEncryptedKey(server);

        var wrongContext = new SSHKeyEncryptionContext(
                userId,
                differentUUID(server.id())
        );

        var exception = assertThrows(
                SSHKeyEncryptionException.class,
                () -> encryption.decrypt(
                        encryptedKey, wrongContext
                )
        );

        assertInstanceOf(
                AEADBadTagException.class,
                exception.getCause()
        );
    }

    // ==========================================
    // DUPLICATE REGISTRATION TEST
    // ==========================================

    @Test
    void shouldRejectDuplicateServer() throws Exception {

        var request = createRequest(SSHKeyAlgorithm.ED25519);

        service.registerServer(userId, request);

        assertThrows(
                IllegalStateException.class,
                () -> service.registerServer(userId, request)
        );
    }

    // ==========================================
    // INPUT VALIDATION TESTS
    // ==========================================

    @Test
    void shouldRejectInvalidPort() {

        var request = SSHServerRegistrationRequest.builder()
                .name("Test Server")
                .host("ssh-test.invalid")
                .port(65536)
                .sshUsername("test")
                .keyAlgorithm(SSHKeyAlgorithm.ED25519)
                .build();

        assertThrows(
                ConstraintViolationException.class,
                () -> service.registerServer(userId, request)
        );
    }

    @Test
    void shouldRejectBlankName() {

        var request = SSHServerRegistrationRequest.builder()
                .name("   ")
                .host("ssh-test.invalid")
                .port(22)
                .sshUsername("test")
                .keyAlgorithm(SSHKeyAlgorithm.ED25519)
                .build();

        assertThrows(
                ConstraintViolationException.class,
                () -> service.registerServer(userId, request)
        );
    }

    @Test
    void shouldRejectMissingAlgorithm() {

        var request = SSHServerRegistrationRequest.builder()
                .name("Test Server")
                .host("ssh-test.invalid")
                .port(22)
                .sshUsername("test")
                .build();

        assertThrows(
                ConstraintViolationException.class,
                () -> service.registerServer(userId, request)
        );
    }

    @Test
    void shouldRejectMissingPort() {

        var request = SSHServerRegistrationRequest.builder()
                .name("Test Server")
                .host("ssh-test.invalid")
                .sshUsername("test")
                .keyAlgorithm(SSHKeyAlgorithm.ED25519)
                .build();

        assertThrows(
                ConstraintViolationException.class,
                () -> service.registerServer(userId, request)
        );
    }

    @Test
    void shouldRejectNullRequest() {

        assertThrows(
                NullPointerException.class,
                () -> service.registerServer(userId, null)
        );
    }

    @Test
    void shouldRejectNullUserId() {

        var request = createRequest(SSHKeyAlgorithm.ED25519);

        assertThrows(
                NullPointerException.class,
                () -> service.registerServer(null, request)
        );
    }

    // ==========================================
    // OWNERSHIP TESTS
    // ==========================================

    @Test
    void shouldFindServerByCorrectOwner() throws Exception {

        SSHServer server = registerAndRetrieve(
                SSHKeyAlgorithm.ED25519
        );

        assertTrue(
                repository.findByIdAndUserId(
                        server.id(), userId
                ).isPresent()
        );
    }

    @Test
    void shouldNotFindServerByIncorrectOwner() throws Exception {

        SSHServer server = registerAndRetrieve(
                SSHKeyAlgorithm.ED25519
        );

        assertTrue(
                repository.findByIdAndUserId(
                        server.id(), differentUUID(userId)
                ).isEmpty()
        );
    }

    // ==========================================
    // RESPONSE SECURITY TESTS
    // ==========================================

    @Test
    void shouldExcludeSensitiveFieldsFromResponse()
            throws Exception {

        var response = service.registerServer(
                userId,
                createRequest(SSHKeyAlgorithm.ED25519)
        );

        var fields = Arrays.stream(
                        SSHServerResponse.class.getRecordComponents()
                )
                .map(component -> component.getName())
                .toList();

        assertAll(
                () -> assertFalse(fields.contains("privateKey")),
                () -> assertFalse(fields.contains("privateKeyEncrypted")),
                () -> assertFalse(fields.contains("encryptionKeyVersion")),
                () -> assertFalse(fields.contains("userId")),
                () -> assertTrue(fields.contains("publicKey")),
                () -> assertNotNull(response.data().publicKey())
        );
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private SSHServerRegistrationRequest createRequest(
            SSHKeyAlgorithm algorithm
    ) {

        return SSHServerRegistrationRequest.builder()
                .name("Zora Integration Test")
                .host("ssh-test-" + UUID.randomUUID() + ".invalid")
                .port(22)
                .sshUsername("test")
                .keyAlgorithm(algorithm)
                .build();
    }

    private SSHServer findServer(
            ApiResponse<SSHServerResponse> response
    ) {

        Objects.requireNonNull(response.data());

        return repository.findByIdAndUserId(
                response.data().id(),
                userId
        ).orElseThrow();
    }

    private SSHServer registerAndRetrieve(
            SSHKeyAlgorithm algorithm
    ) throws Exception {

        var response = service.registerServer(
                userId,
                createRequest(algorithm)
        );

        return findServer(response);
    }

    private EncryptedSSHKey toEncryptedKey(SSHServer server) {

        return new EncryptedSSHKey(
                server.privateKeyEncrypted(),
                server.encryptionKeyVersion()
        );
    }

    private String decryptServerKey(SSHServer server)
            throws Exception {

        var context = new SSHKeyEncryptionContext(
                server.userId(),
                server.id()
        );

        return encryption.decrypt(
                toEncryptedKey(server),
                context
        );
    }

    private UUID differentUUID(UUID original) {

        return new UUID(
                original.getMostSignificantBits() ^ 1L,
                original.getLeastSignificantBits()
        );
    }
}