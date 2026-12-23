
package com.zora.zora.infrastructure.ssh.service;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.EdECPublicKeySpec;
import java.security.spec.EdECPoint;
import java.security.spec.NamedParameterSpec;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.zora.zora.infrastructure.ssh.credentials.SSHCredentials;
import com.zora.zora.infrastructure.ssh.dto.SSHServerRegistrationRequest;
import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;
import com.zora.zora.infrastructure.ssh.enums.SSHServerStatus;
import com.zora.zora.infrastructure.ssh.model.SSHServer;
import com.zora.zora.infrastructure.ssh.repository.SSHServerRepository;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class SSHCredentialServiceTest {

    @Autowired
    private SSHCredentialService credentialService;

    @Autowired
    private SSHServerService serverService;

    @Autowired
    private SSHServerRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID userId;

    private static final String TEST_FINGERPRINT =
            "SHA256:TestFingerprint";

    @BeforeEach
    void setUp() {
        String testUserId = System.getenv("ZORA_TEST_USER_ID");

        assertNotNull(
                testUserId,
                "ZORA_TEST_USER_ID environment variable is missing"
        );

        userId = UUID.fromString(testUserId);
    }

    // ==========================================
    // Helper methods
    // ==========================================

    private SSHServer registerServer(SSHKeyAlgorithm algorithm)
            throws Exception {

        var request = SSHServerRegistrationRequest.builder()
                .name("Zora Credential Test")
                .host("ssh-test-" + UUID.randomUUID() + ".invalid")
                .port(22)
                .sshUsername("oracle")
                .keyAlgorithm(algorithm)
                .build();

        var response = serverService.registerServer(userId, request);

        return repository
                .findByIdAndUserId(response.data().id(), userId)
                .orElseThrow();
    }

    private SSHServer registerServer() throws Exception {
        return registerServer(SSHKeyAlgorithm.ED25519);
    }

    private SSHCredentials retrieveCredentials(SSHServer server)
            throws GeneralSecurityException {

        return credentialService.getCredentials(
                userId,
                server.id()
        );
    }

    private void updateStatus(
            UUID serverId,
            SSHServerStatus status
    ) {
        int affected = jdbcTemplate.update(
                """
                UPDATE public.servers_ssh
                SET status = CAST(? AS ssh_server_status)
                WHERE id = ? AND user_id = ?
                """,
                status.name().toLowerCase(java.util.Locale.ROOT),
                serverId,
                userId
        );

        assertEquals(1, affected);
    }

    private void updateFingerprint(
            UUID serverId,
            String fingerprint
    ) {
        int affected = jdbcTemplate.update(
                """
                UPDATE public.servers_ssh
                SET host_key_fingerprint = ?
                WHERE id = ? AND user_id = ?
                """,
                fingerprint,
                serverId,
                userId
        );

        assertEquals(1, affected);
    }

    private void updateEncryptedKey(
            UUID serverId,
            String encryptedKey
    ) {
        int affected = jdbcTemplate.update(
                """
                UPDATE public.servers_ssh
                SET private_key_encrypted = ?
                WHERE id = ? AND user_id = ?
                """,
                encryptedKey,
                serverId,
                userId
        );

        assertEquals(1, affected);
    }

    private void updateEncryptionVersion(
            UUID serverId,
            int version
    ) {
        int affected = jdbcTemplate.update(
                """
                UPDATE public.servers_ssh
                SET encryption_key_version = ?
                WHERE id = ? AND user_id = ?
                """,
                version,
                serverId,
                userId
        );

        assertEquals(1, affected);
    }

    private UUID differentUUID(UUID original) {
        return new UUID(
                original.getMostSignificantBits() ^ 1L,
                original.getLeastSignificantBits()
        );
    }

    private PrivateKey decodePrivateKey(
            String pem,
            SSHKeyAlgorithm algorithm
    ) throws GeneralSecurityException {

        String encoded = pem
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s+", "");

        byte[] decoded = Base64.getDecoder().decode(encoded);

        String keyFactoryAlgorithm =
                algorithm == SSHKeyAlgorithm.RSA
                        ? "RSA"
                        : "Ed25519";

        return KeyFactory
                .getInstance(keyFactoryAlgorithm)
                .generatePrivate(new PKCS8EncodedKeySpec(decoded));
    }

    private byte[] readSSHField(ByteBuffer buffer) {
        int length = buffer.getInt();

        assertTrue(length >= 0);
        assertTrue(length <= buffer.remaining());

        byte[] field = new byte[length];
        buffer.get(field);

        return field;
    }

    private PublicKey decodePublicKey(
            String publicKey,
            SSHKeyAlgorithm algorithm
    ) throws GeneralSecurityException {

        String[] parts = publicKey.trim().split("\\s+", 3);

        assertTrue(parts.length >= 2);

        ByteBuffer buffer = ByteBuffer.wrap(
                Base64.getDecoder().decode(parts[1])
        );

        String encodedAlgorithm = new String(
                readSSHField(buffer),
                StandardCharsets.US_ASCII
        );

        assertEquals(parts[0], encodedAlgorithm);

        if (algorithm == SSHKeyAlgorithm.RSA) {

            assertEquals("ssh-rsa", encodedAlgorithm);

            BigInteger exponent =
                    new BigInteger(readSSHField(buffer));

            BigInteger modulus =
                    new BigInteger(readSSHField(buffer));

            assertFalse(buffer.hasRemaining());

            return KeyFactory.getInstance("RSA")
                    .generatePublic(
                            new RSAPublicKeySpec(modulus, exponent)
                    );
        }

        assertEquals("ssh-ed25519", encodedAlgorithm);

        byte[] compressed = readSSHField(buffer);

        assertEquals(32, compressed.length);
        assertFalse(buffer.hasRemaining());

        boolean xOdd = (compressed[31] & 0x80) != 0;

        compressed[31] &= 0x7F;

        byte[] bigEndian = new byte[32];

        for (int i = 0; i < 32; i++) {
            bigEndian[i] = compressed[31 - i];
        }

        BigInteger y = new BigInteger(1, bigEndian);

        EdECPoint point = new EdECPoint(xOdd, y);

        return KeyFactory.getInstance("Ed25519")
                .generatePublic(
                        new EdECPublicKeySpec(
                                NamedParameterSpec.ED25519,
                                point
                        )
                );
    }

    private void verifyKeyPair(
            SSHServer server,
            SSHCredentials credentials
    ) throws GeneralSecurityException {

        PrivateKey privateKey = decodePrivateKey(
                credentials.privateKey(),
                credentials.algorithm()
        );

        PublicKey publicKey = decodePublicKey(
                server.publicKey(),
                credentials.algorithm()
        );

        String signatureAlgorithm =
                credentials.algorithm() == SSHKeyAlgorithm.RSA
                        ? "SHA256withRSA"
                        : "Ed25519";

        byte[] challenge = "Zora SSH credential verification"
                .getBytes(StandardCharsets.UTF_8);

        Signature signer =
                Signature.getInstance(signatureAlgorithm);

        signer.initSign(privateKey);
        signer.update(challenge);

        byte[] signature = signer.sign();

        Signature verifier =
                Signature.getInstance(signatureAlgorithm);

        verifier.initVerify(publicKey);
        verifier.update(challenge);

        assertTrue(
                verifier.verify(signature),
                "Public and private keys do not correspond"
        );
    }

    // ==========================================
    // Successful credential retrieval
    // ==========================================

    // TEST 01
    @Test
    void shouldRetrieveEd25519Credentials() throws Exception {

        SSHServer server =
                registerServer(SSHKeyAlgorithm.ED25519);

        SSHCredentials credentials =
                retrieveCredentials(server);

        assertNotNull(credentials);
        assertNotNull(credentials.privateKey());

        assertEquals(
                SSHKeyAlgorithm.ED25519,
                credentials.algorithm()
        );
    }

    // TEST 02
    @Test
    void shouldRetrieveRSACredentials() throws Exception {

        SSHServer server =
                registerServer(SSHKeyAlgorithm.RSA);

        SSHCredentials credentials =
                retrieveCredentials(server);

        assertNotNull(credentials);
        assertNotNull(credentials.privateKey());

        assertEquals(
                SSHKeyAlgorithm.RSA,
                credentials.algorithm()
        );
    }

    // TEST 03
    @Test
    void shouldReturnCorrectServerInformation() throws Exception {

        SSHServer server = registerServer();

        SSHCredentials credentials =
                retrieveCredentials(server);

        assertEquals(server.id(), credentials.serverId());
        assertEquals(server.host(), credentials.host());
        assertEquals(server.port(), credentials.port());

        assertEquals(
                server.sshUsername(),
                credentials.sshUsername()
        );

        assertEquals(
                server.keyAlgorithm(),
                credentials.algorithm()
        );

        assertEquals(
                server.hostKeyFingerprint(),
                credentials.hostKeyFingerprint()
        );
    }

    // TEST 04
    @Test
    void shouldReturnValidDecryptedPrivateKey() throws Exception {

        SSHServer server = registerServer();

        SSHCredentials credentials =
                retrieveCredentials(server);

        String privateKey = credentials.privateKey();

        assertTrue(
                privateKey.startsWith(
                        "-----BEGIN PRIVATE KEY-----"
                )
        );

        assertTrue(
                privateKey.trim().endsWith(
                        "-----END PRIVATE KEY-----"
                )
        );

        assertNotEquals(
                server.privateKeyEncrypted(),
                privateKey
        );

        assertNotNull(
                decodePrivateKey(
                        privateKey,
                        credentials.algorithm()
                )
        );
    }

    // TEST 05
    @Test
    void shouldReturnMatchingPublicAndPrivateKeys()
            throws Exception {

        for (SSHKeyAlgorithm algorithm : new SSHKeyAlgorithm[]{
                SSHKeyAlgorithm.ED25519,
                SSHKeyAlgorithm.RSA
        }) {
            SSHServer server = registerServer(algorithm);

            SSHCredentials credentials =
                    retrieveCredentials(server);

            verifyKeyPair(server, credentials);
        }
    }

    // ==========================================
    // Server status validation
    // ==========================================

    // TEST 06
    @Test
    void shouldAllowPendingSetupServer() throws Exception {

        SSHServer server = registerServer();

        assertEquals(
                SSHServerStatus.PENDING_SETUP,
                server.status()
        );

        SSHCredentials credentials =
                retrieveCredentials(server);

        assertNotNull(credentials);
        assertNull(credentials.hostKeyFingerprint());
    }

    // TEST 07
    @Test
    void shouldAllowVerifiedServer() throws Exception {

        SSHServer server = registerServer();

        updateFingerprint(server.id(), TEST_FINGERPRINT);

        updateStatus(
                server.id(),
                SSHServerStatus.VERIFIED
        );

        SSHCredentials credentials =
                retrieveCredentials(server);

        assertNotNull(credentials);

        assertEquals(
                TEST_FINGERPRINT,
                credentials.hostKeyFingerprint()
        );
    }

    // TEST 08
    @Test
    void shouldRejectRevokedServer() throws Exception {

        SSHServer server = registerServer();

        updateStatus(
                server.id(),
                SSHServerStatus.REVOKED
        );

        assertThrows(
                IllegalStateException.class,
                () -> retrieveCredentials(server)
        );
    }

    // TEST 09
    @Test
    void shouldRejectServerWithChangedHostKey()
            throws Exception {

        SSHServer server = registerServer();

        updateFingerprint(server.id(), TEST_FINGERPRINT);

        updateStatus(
                server.id(),
                SSHServerStatus.HOST_KEY_CHANGED
        );

        assertThrows(
                IllegalStateException.class,
                () -> retrieveCredentials(server)
        );
    }

    // ==========================================
    // Host fingerprint validation
    // ==========================================

    // TEST 10
    @Test
    void shouldRejectVerifiedServerWithoutFingerprint()
            throws Exception {

        SSHServer server = registerServer();

        updateFingerprint(server.id(), null);

        updateStatus(
                server.id(),
                SSHServerStatus.VERIFIED
        );

        assertThrows(
                IllegalStateException.class,
                () -> retrieveCredentials(server)
        );
    }

    // TEST 11
    @Test
    void shouldRejectVerifiedServerWithBlankFingerprint()
            throws Exception {

        SSHServer server = registerServer();

        updateFingerprint(server.id(), "   ");

        updateStatus(
                server.id(),
                SSHServerStatus.VERIFIED
        );

        assertThrows(
                IllegalStateException.class,
                () -> retrieveCredentials(server)
        );
    }

    // TEST 12
    @Test
    void shouldRejectPendingServerWithBlankFingerprint()
            throws Exception {

        SSHServer server = registerServer();

        updateFingerprint(server.id(), "   ");

        assertThrows(
                IllegalStateException.class,
                () -> retrieveCredentials(server)
        );
    }

    // ==========================================
    // Parameter validation
    // ==========================================

    // TEST 13
    @Test
    void shouldRejectNullUserId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> credentialService.getCredentials(
                        null,
                        UUID.randomUUID()
                )
        );
    }

    // TEST 14
    @Test
    void shouldRejectNullServerId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> credentialService.getCredentials(
                        userId,
                        null
                )
        );
    }

    // TEST 15
    @Test
    void shouldRejectNonexistentServer() {

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> credentialService.getCredentials(
                        userId,
                        UUID.randomUUID()
                )
        );

        assertEquals(
                "SSH server not found or access denied",
                exception.getMessage()
        );
    }

    // ==========================================
    // Ownership isolation
    // ==========================================

    // TEST 16
    @Test
    void shouldRejectIncorrectOwner() throws Exception {

        SSHServer server = registerServer();

        UUID incorrectUserId = differentUUID(userId);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> credentialService.getCredentials(
                        incorrectUserId,
                        server.id()
                )
        );

        assertEquals(
                "SSH server not found or access denied",
                exception.getMessage()
        );
    }

    // ==========================================
    // Encryption and tampering protection
    // ==========================================

    // TEST 17
    @Test
    void shouldRejectTamperedEncryptedPrivateKey()
            throws Exception {

        SSHServer server = registerServer();

        byte[] payload = Base64.getDecoder()
                .decode(server.privateKeyEncrypted());

        // Modify the last byte of the authentication tag.
        payload[payload.length - 1] ^= 0x01;

        String tamperedPayload = Base64.getEncoder()
                .encodeToString(payload);

        updateEncryptedKey(server.id(), tamperedPayload);

        assertThrows(
                GeneralSecurityException.class,
                () -> retrieveCredentials(server)
        );
    }

    // TEST 18
    @Test
    void shouldRejectUnknownEncryptionKeyVersion()
            throws Exception {

        SSHServer server = registerServer();

        updateEncryptionVersion(
                server.id(),
                Integer.MAX_VALUE
        );

        assertThrows(
                GeneralSecurityException.class,
                () -> retrieveCredentials(server)
        );
    }

    // TEST 19
    @Test
    void shouldRejectEncryptedKeySwappedBetweenServers()
            throws Exception {

        SSHServer firstServer = registerServer();
        SSHServer secondServer = registerServer();

        assertNotEquals(
                firstServer.id(),
                secondServer.id()
        );

        assertEquals(
                firstServer.encryptionKeyVersion(),
                secondServer.encryptionKeyVersion()
        );

        // Replace the second server's encrypted key
        // with the first server's encrypted key.

        updateEncryptedKey(
                secondServer.id(),
                firstServer.privateKeyEncrypted()
        );

        // AAD must prevent decryption because
        // the server identifiers are different.

        assertThrows(
                GeneralSecurityException.class,
                () -> retrieveCredentials(secondServer)
        );

        // The original server must remain decryptable.

        assertNotNull(
                retrieveCredentials(firstServer).privateKey()
        );
    }

    // ==========================================
    // Sensitive information protection
    // ==========================================

    // TEST 20
    @Test
    void shouldNotExposePrivateKeyThroughToString()
            throws Exception {

        SSHServer server = registerServer();

        SSHCredentials credentials =
                retrieveCredentials(server);

        String representation = credentials.toString();

        assertFalse(
                representation.contains(credentials.privateKey()),
                "toString() exposes the decrypted private key"
        );

        assertFalse(
                representation.contains("BEGIN PRIVATE KEY")
        );

        assertFalse(
                representation.contains(
                        server.privateKeyEncrypted()
                )
        );

        assertTrue(
                representation.contains(server.id().toString())
        );

        assertTrue(
                representation.contains("[REDACTED]")
        );
    }
}
