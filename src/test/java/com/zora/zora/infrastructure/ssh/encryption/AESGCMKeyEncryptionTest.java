package com.zora.zora.infrastructure.ssh.encryption;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.crypto.AEADBadTagException;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.zora.zora.infrastructure.ssh.encryption.context.SSHKeyEncryptionContext;
import com.zora.zora.infrastructure.ssh.encryption.exception.SSHKeyEncryptionException;
import com.zora.zora.infrastructure.ssh.encryption.provider.EncryptionKeyProvider;
import com.zora.zora.infrastructure.ssh.encryption.strategy.AESGCMKeyEncryption;

class AESGCMKeyEncryptionTest {

    private static final int NONCE_SIZE = 12;
    private static final int TAG_SIZE = 16;

    private static final int PAYLOAD_OVERHEAD =
            NONCE_SIZE + TAG_SIZE;

    private static final int MAX_PRIVATE_KEY_SIZE =
            16 * 1024;

    private static final int MAX_PAYLOAD_SIZE =
            MAX_PRIVATE_KEY_SIZE + PAYLOAD_OVERHEAD;

    private static final int MAX_BASE64_PAYLOAD_SIZE =
            4 * ((MAX_PAYLOAD_SIZE + 2) / 3);

    private static final String PLAINTEXT =
            "ZORA-SSH-PRIVATE-KEY-TEST";

    private TestKeyProvider keyProvider;

    private SSHKeyEncryption encryption;

    private SSHKeyEncryptionContext context;

    @BeforeEach
    void setUp() throws GeneralSecurityException {

        keyProvider = new TestKeyProvider();

        keyProvider.addKey(1, generateMasterKey());
        keyProvider.setCurrentVersion(1);

        encryption = new AESGCMKeyEncryption(keyProvider);

        context = new SSHKeyEncryptionContext(
                UUID.randomUUID(),
                UUID.randomUUID()
        );
    }

    // =====================================================
    // 1. BASIC ENCRYPTION AND DECRYPTION
    // =====================================================

    @Test
    void shouldEncryptAndDecryptPlaintext() throws Exception {

        assertRoundTrip(PLAINTEXT);
    }

    @Test
    void shouldEncryptAndDecryptRSAPrivateKey() throws Exception {

        java.security.KeyPairGenerator generator =
                java.security.KeyPairGenerator.getInstance("RSA");

        generator.initialize(4096);

        String privateKey = toPem(
                generator.generateKeyPair().getPrivate().getEncoded()
        );

        assertRoundTrip(privateKey);
    }

    @Test
    void shouldEncryptAndDecryptEd25519PrivateKey() throws Exception {

        java.security.KeyPairGenerator generator =
                java.security.KeyPairGenerator.getInstance("Ed25519");

        String privateKey = toPem(
                generator.generateKeyPair().getPrivate().getEncoded()
        );

        assertRoundTrip(privateKey);
    }

    @Test
    void shouldProduceCorrectPayloadStructure() throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        byte[] payload = decode(encrypted);

        int expectedLength =
                PLAINTEXT.getBytes(StandardCharsets.UTF_8).length
                        + PAYLOAD_OVERHEAD;

        assertEquals(expectedLength, payload.length);
        assertEquals(1, encrypted.version());
    }

    @Test
    void shouldGenerateUniqueNonces() throws Exception {

        Set<String> nonces = new HashSet<>();

        for (int i = 0; i < 1000; i++) {

            EncryptedSSHKey encrypted =
                    encryption.encrypt(PLAINTEXT, context);

            byte[] nonce = Arrays.copyOf(
                    decode(encrypted),
                    NONCE_SIZE
            );

            String encodedNonce =
                    Base64.getEncoder().encodeToString(nonce);

            assertTrue(
                    nonces.add(encodedNonce),
                    "Duplicate nonce detected"
            );
        }

        assertEquals(1000, nonces.size());
    }

    @Test
    void shouldGenerateDifferentEncryptedPayloads()
            throws Exception {

        EncryptedSSHKey first =
                encryption.encrypt(PLAINTEXT, context);

        EncryptedSSHKey second =
                encryption.encrypt(PLAINTEXT, context);

        assertNotEquals(first.payload(), second.payload());
    }

    // =====================================================
    // 2. TAMPERING DETECTION
    // =====================================================

    @Test
    void shouldRejectTamperedNonce() throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        EncryptedSSHKey tampered = tamper(encrypted, 0);

        assertAuthenticationFailure(
                () -> encryption.decrypt(tampered, context)
        );
    }

    @Test
    void shouldRejectTamperedCiphertext() throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        EncryptedSSHKey tampered =
                tamper(encrypted, NONCE_SIZE);

        assertAuthenticationFailure(
                () -> encryption.decrypt(tampered, context)
        );
    }

    @Test
    void shouldRejectTamperedAuthenticationTag()
            throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        EncryptedSSHKey tampered =
                tamper(encrypted, decode(encrypted).length - 1);

        assertAuthenticationFailure(
                () -> encryption.decrypt(tampered, context)
        );
    }

    @Test
    void shouldRejectWrongMasterKey() throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        byte[] wrongKeyBytes =
                keyProvider.getKey(1).getEncoded().clone();

        wrongKeyBytes[0] ^= 0x01;

        TestKeyProvider wrongProvider = new TestKeyProvider();

        wrongProvider.addKey(
                1,
                new SecretKeySpec(wrongKeyBytes, "AES")
        );

        wrongProvider.setCurrentVersion(1);

        SSHKeyEncryption wrongEncryption =
                new AESGCMKeyEncryption(wrongProvider);

        assertAuthenticationFailure(
                () -> wrongEncryption.decrypt(encrypted, context)
        );
    }

    // =====================================================
    // 3. MASTER KEY VERSION MANAGEMENT
    // =====================================================

    @Test
    void shouldSupportMultipleMasterKeyVersions()
            throws Exception {

        EncryptedSSHKey encryptedV1 =
                encryption.encrypt(PLAINTEXT, context);

        keyProvider.addKey(2, generateMasterKey());
        keyProvider.setCurrentVersion(2);

        EncryptedSSHKey encryptedV2 =
                encryption.encrypt(PLAINTEXT, context);

        assertEquals(1, encryptedV1.version());
        assertEquals(2, encryptedV2.version());

        assertEquals(
                PLAINTEXT,
                encryption.decrypt(encryptedV1, context)
        );

        assertEquals(
                PLAINTEXT,
                encryption.decrypt(encryptedV2, context)
        );
    }

    @Test
    void shouldRejectTamperedKeyVersion() throws Exception {

        keyProvider.addKey(2, generateMasterKey());

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        EncryptedSSHKey tampered =
                new EncryptedSSHKey(encrypted.payload(), 2);

        assertAuthenticationFailure(
                () -> encryption.decrypt(tampered, context)
        );
    }

    @Test
    void shouldRejectUnknownKeyVersion() throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        EncryptedSSHKey unknownVersion =
                new EncryptedSSHKey(encrypted.payload(), 999);

        assertRejectedWithCause(
                NoSuchElementException.class,
                () -> encryption.decrypt(unknownVersion, context)
        );
    }

    @Test
    void shouldAuthenticateVersionThroughAAD()
            throws Exception {

        // Deliberately use the same AES key for both versions.
        // This isolates version authentication through AAD.

        keyProvider.addKey(2, keyProvider.getKey(1));

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        EncryptedSSHKey tampered =
                new EncryptedSSHKey(encrypted.payload(), 2);

        assertAuthenticationFailure(
                () -> encryption.decrypt(tampered, context)
        );
    }

    // =====================================================
    // 4. AAD CONTEXT AUTHENTICATION
    // =====================================================

    @Test
    void shouldRejectIncorrectUserId() throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        SSHKeyEncryptionContext wrongContext =
                new SSHKeyEncryptionContext(
                        differentUUID(context.userId()),
                        context.serverId()
                );

        assertAuthenticationFailure(
                () -> encryption.decrypt(encrypted, wrongContext)
        );
    }

    @Test
    void shouldRejectIncorrectServerId() throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        SSHKeyEncryptionContext wrongContext =
                new SSHKeyEncryptionContext(
                        context.userId(),
                        differentUUID(context.serverId())
                );

        assertAuthenticationFailure(
                () -> encryption.decrypt(encrypted, wrongContext)
        );
    }

    @Test
    void shouldRejectIncorrectUserAndServerIds()
            throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        SSHKeyEncryptionContext wrongContext =
                new SSHKeyEncryptionContext(
                        differentUUID(context.userId()),
                        differentUUID(context.serverId())
                );

        assertAuthenticationFailure(
                () -> encryption.decrypt(encrypted, wrongContext)
        );
    }

    @Test
    void shouldAcceptReconstructedContext() throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        SSHKeyEncryptionContext reconstructed =
                new SSHKeyEncryptionContext(
                        UUID.fromString(context.userId().toString()),
                        UUID.fromString(context.serverId().toString())
                );

        assertEquals(
                PLAINTEXT,
                encryption.decrypt(encrypted, reconstructed)
        );
    }

    @Test
    void shouldRejectCrossServerCiphertextSwapping()
            throws Exception {

        SSHKeyEncryptionContext serverA = context;

        SSHKeyEncryptionContext serverB =
                new SSHKeyEncryptionContext(
                        context.userId(),
                        differentUUID(context.serverId())
                );

        EncryptedSSHKey encryptedA =
                encryption.encrypt("PRIVATE-KEY-A", serverA);

        EncryptedSSHKey encryptedB =
                encryption.encrypt("PRIVATE-KEY-B", serverB);

        assertAuthenticationFailure(
                () -> encryption.decrypt(encryptedA, serverB)
        );

        assertAuthenticationFailure(
                () -> encryption.decrypt(encryptedB, serverA)
        );

        assertEquals(
                "PRIVATE-KEY-A",
                encryption.decrypt(encryptedA, serverA)
        );

        assertEquals(
                "PRIVATE-KEY-B",
                encryption.decrypt(encryptedB, serverB)
        );
    }

    // =====================================================
    // 5. ENCRYPTION INPUT VALIDATION
    // =====================================================

    @Test
    void shouldRejectNullPrivateKey() {

        assertValidationFailure(
                () -> encryption.encrypt(null, context)
        );
    }

    @Test
    void shouldRejectEmptyPrivateKey() {

        assertValidationFailure(
                () -> encryption.encrypt("", context)
        );
    }

    @Test
    void shouldRejectBlankPrivateKey() {

        assertValidationFailure(
                () -> encryption.encrypt(" \n\t ", context)
        );
    }

    @Test
    void shouldRejectNullEncryptionContext() {

        assertValidationFailure(
                () -> encryption.encrypt(PLAINTEXT, null)
        );
    }

    @Test
    void shouldRejectNullUserIdDuringEncryption() {

        SSHKeyEncryptionContext invalidContext =
                new SSHKeyEncryptionContext(
                        null,
                        context.serverId()
                );

        assertValidationFailure(
                () -> encryption.encrypt(PLAINTEXT, invalidContext)
        );
    }

    @Test
    void shouldRejectNullServerIdDuringEncryption() {

        SSHKeyEncryptionContext invalidContext =
                new SSHKeyEncryptionContext(
                        context.userId(),
                        null
                );

        assertValidationFailure(
                () -> encryption.encrypt(PLAINTEXT, invalidContext)
        );
    }

    // =====================================================
    // 6. DECRYPTION INPUT VALIDATION
    // =====================================================

    @Test
    void shouldRejectNullEncryptedKey() {

        assertValidationFailure(
                () -> encryption.decrypt(null, context)
        );
    }

    @Test
    void shouldRejectNullPayload() {

        assertValidationFailure(
                () -> encryption.decrypt(
                        new EncryptedSSHKey(null, 1),
                        context
                )
        );
    }

    @Test
    void shouldRejectEmptyPayload() {

        assertValidationFailure(
                () -> encryption.decrypt(
                        new EncryptedSSHKey("", 1),
                        context
                )
        );
    }

    @Test
    void shouldRejectBlankPayload() {

        assertValidationFailure(
                () -> encryption.decrypt(
                        new EncryptedSSHKey(" \n\t ", 1),
                        context
                )
        );
    }

    @Test
    void shouldRejectZeroKeyVersion() throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        assertValidationFailure(
                () -> encryption.decrypt(
                        new EncryptedSSHKey(encrypted.payload(), 0),
                        context
                )
        );
    }

    @Test
    void shouldRejectNegativeKeyVersion() throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        assertValidationFailure(
                () -> encryption.decrypt(
                        new EncryptedSSHKey(encrypted.payload(), -1),
                        context
                )
        );
    }

    @Test
    void shouldRejectNullDecryptionContext() throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        assertValidationFailure(
                () -> encryption.decrypt(encrypted, null)
        );
    }

    @Test
    void shouldRejectNullUserIdDuringDecryption()
            throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        SSHKeyEncryptionContext invalidContext =
                new SSHKeyEncryptionContext(
                        null,
                        context.serverId()
                );

        assertValidationFailure(
                () -> encryption.decrypt(encrypted, invalidContext)
        );
    }

    @Test
    void shouldRejectNullServerIdDuringDecryption()
            throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        SSHKeyEncryptionContext invalidContext =
                new SSHKeyEncryptionContext(
                        context.userId(),
                        null
                );

        assertValidationFailure(
                () -> encryption.decrypt(encrypted, invalidContext)
        );
    }

    @Test
    void shouldRejectInvalidBase64() {

        EncryptedSSHKey invalid =
                new EncryptedSSHKey("INVALID-BASE64-@@@", 1);

        assertRejectedWithCause(
                IllegalArgumentException.class,
                () -> encryption.decrypt(invalid, context)
        );
    }

    // =====================================================
    // 7. PRIVATE KEY SIZE LIMITS
    // =====================================================

    @Test
    void shouldAcceptPrivateKeyBelowMaximumSize()
            throws Exception {

        assertRoundTrip(
                "A".repeat(MAX_PRIVATE_KEY_SIZE - 1)
        );
    }

    @Test
    void shouldAcceptPrivateKeyAtMaximumSize()
            throws Exception {

        assertRoundTrip(
                "A".repeat(MAX_PRIVATE_KEY_SIZE)
        );
    }

    @Test
    void shouldRejectOversizedPrivateKey() {

        String oversized =
                "A".repeat(MAX_PRIVATE_KEY_SIZE + 1);

        assertValidationFailure(
                () -> encryption.encrypt(oversized, context)
        );
    }

    @Test
    void shouldAcceptUTF8AtMaximumByteSize()
            throws Exception {

        String input =
                "\u00E9".repeat(MAX_PRIVATE_KEY_SIZE / 2);

        assertEquals(
                MAX_PRIVATE_KEY_SIZE,
                input.getBytes(StandardCharsets.UTF_8).length
        );

        assertRoundTrip(input);
    }

    @Test
    void shouldRejectUTF8ExceedingMaximumByteSize() {

        String input =
                "\u00E9".repeat(MAX_PRIVATE_KEY_SIZE / 2 + 1);

        assertTrue(input.length() <= MAX_PRIVATE_KEY_SIZE);

        assertTrue(
                input.getBytes(StandardCharsets.UTF_8).length
                        > MAX_PRIVATE_KEY_SIZE
        );

        assertValidationFailure(
                () -> encryption.encrypt(input, context)
        );
    }

    // =====================================================
    // 8. ENCRYPTED PAYLOAD SIZE LIMITS
    // =====================================================

    @Test
    void shouldRejectOversizedBase64Payload() {

        String oversized =
                "A".repeat(MAX_BASE64_PAYLOAD_SIZE + 4);

        assertValidationFailure(
                () -> encryption.decrypt(
                        new EncryptedSSHKey(oversized, 1),
                        context
                )
        );
    }

    @Test
    void shouldRejectInvalidPayloadLengths() {

        for (int length = 0;
             length <= PAYLOAD_OVERHEAD;
             length++) {

            String payload =
                    Base64.getEncoder().encodeToString(
                            new byte[length]
                    );

            assertValidationFailure(
                    () -> encryption.decrypt(
                            new EncryptedSSHKey(payload, 1),
                            context
                    )
            );
        }
    }

    @Test
    void shouldRejectOversizedBinaryPayload() {

        String payload =
                Base64.getEncoder().encodeToString(
                        new byte[MAX_PAYLOAD_SIZE + 1]
                );

        // The Base64 length is still within the allowed limit.
        // The decoded binary size must be rejected separately.

        assertTrue(
                payload.length() <= MAX_BASE64_PAYLOAD_SIZE
        );

        SSHKeyEncryptionException exception =
                assertValidationFailure(
                        () -> encryption.decrypt(
                                new EncryptedSSHKey(payload, 1),
                                context
                        )
                );

        assertEquals(
                "Invalid encrypted payload length",
                exception.getMessage()
        );
    }

    @Test
    void shouldAcceptMaximumValidEncryptedPayload()
            throws Exception {

        String input =
                "A".repeat(MAX_PRIVATE_KEY_SIZE);

        EncryptedSSHKey encrypted =
                encryption.encrypt(input, context);

        assertEquals(
                MAX_PAYLOAD_SIZE,
                decode(encrypted).length
        );

        assertEquals(
                MAX_BASE64_PAYLOAD_SIZE,
                encrypted.payload().length()
        );

        assertEquals(
                input,
                encryption.decrypt(encrypted, context)
        );
    }

    @Test
    void shouldAcceptMinimumValidEncryptedPayload()
            throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt("A", context);

        assertEquals(
                PAYLOAD_OVERHEAD + 1,
                decode(encrypted).length
        );

        assertEquals(
                "A",
                encryption.decrypt(encrypted, context)
        );
    }

    // =====================================================
    // 9. SECURE EXCEPTION HANDLING
    // =====================================================

    @Test
    void shouldWrapMissingMasterKeyDuringEncryption() {

        keyProvider.setCurrentVersion(999);

        assertRejectedWithCause(
                NoSuchElementException.class,
                () -> encryption.encrypt(PLAINTEXT, context)
        );
    }

    @Test
    void shouldWrapInvalidMasterKeyDuringEncryption() {

        SecretKey invalidKey =
                new SecretKeySpec(new byte[15], "AES");

        keyProvider.addKey(1, invalidKey);

        assertRejectedWithCause(
                java.security.InvalidKeyException.class,
                () -> encryption.encrypt(PLAINTEXT, context)
        );
    }

    @Test
    void shouldWrapInvalidMasterKeyDuringDecryption()
            throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        keyProvider.addKey(
                1,
                new SecretKeySpec(new byte[15], "AES")
        );

        assertRejectedWithCause(
                java.security.InvalidKeyException.class,
                () -> encryption.decrypt(encrypted, context)
        );
    }

    @Test
    void shouldPreserveEncryptionExceptionMessage() {

        keyProvider.setCurrentVersion(999);

        SSHKeyEncryptionException exception =
                assertThrows(
                        SSHKeyEncryptionException.class,
                        () -> encryption.encrypt(PLAINTEXT, context)
                );

        assertEquals(
                "Failed to encrypt SSH private key",
                exception.getMessage()
        );

        assertInstanceOf(
                NoSuchElementException.class,
                exception.getCause()
        );
    }

    @Test
    void shouldPreserveDecryptionExceptionMessage()
            throws Exception {

        EncryptedSSHKey encrypted =
                encryption.encrypt(PLAINTEXT, context);

        EncryptedSSHKey tampered =
                tamper(encrypted, NONCE_SIZE);

        SSHKeyEncryptionException exception =
                assertThrows(
                        SSHKeyEncryptionException.class,
                        () -> encryption.decrypt(tampered, context)
                );

        assertEquals(
                "Failed to decrypt SSH private key",
                exception.getMessage()
        );

        assertInstanceOf(
                AEADBadTagException.class,
                exception.getCause()
        );
    }

    // =====================================================
    // 10. FAIL FAST VALIDATION
    // =====================================================

    @Test
    void shouldNotAccessKeyProviderForInvalidPrivateKey() {

        SSHKeyEncryption guardedEncryption =
                createGuardedEncryption();

        assertValidationFailure(
                () -> guardedEncryption.encrypt(null, context)
        );

        assertValidationFailure(
                () -> guardedEncryption.encrypt("", context)
        );

        assertValidationFailure(
                () -> guardedEncryption.encrypt("   ", context)
        );
    }

    @Test
    void shouldNotAccessKeyProviderForInvalidContext() {

        SSHKeyEncryption guardedEncryption =
                createGuardedEncryption();

        assertValidationFailure(
                () -> guardedEncryption.encrypt(PLAINTEXT, null)
        );

        assertValidationFailure(
                () -> guardedEncryption.decrypt(
                        new EncryptedSSHKey("AAAA", 1),
                        null
                )
        );
    }

    @Test
    void shouldNotAccessKeyProviderForOversizedPrivateKey() {

        SSHKeyEncryption guardedEncryption =
                createGuardedEncryption();

        String oversized =
                "A".repeat(MAX_PRIVATE_KEY_SIZE + 1);

        assertValidationFailure(
                () -> guardedEncryption.encrypt(oversized, context)
        );
    }

    @Test
    void shouldNotAccessKeyProviderForInvalidEncryptedKey() {

        SSHKeyEncryption guardedEncryption =
                createGuardedEncryption();

        assertValidationFailure(
                () -> guardedEncryption.decrypt(null, context)
        );

        assertValidationFailure(
                () -> guardedEncryption.decrypt(
                        new EncryptedSSHKey(null, 1),
                        context
                )
        );

        assertValidationFailure(
                () -> guardedEncryption.decrypt(
                        new EncryptedSSHKey("AAAA", 0),
                        context
                )
        );
    }

    @Test
    void shouldNotAccessKeyProviderForInvalidBase64() {

        SSHKeyEncryption guardedEncryption =
                createGuardedEncryption();

        assertRejectedWithCause(
                IllegalArgumentException.class,
                () -> guardedEncryption.decrypt(
                        new EncryptedSSHKey("@@@", 1),
                        context
                )
        );
    }

    @Test
    void shouldNotAccessKeyProviderForInvalidPayloadLength() {

        SSHKeyEncryption guardedEncryption =
                createGuardedEncryption();

        String payload =
                Base64.getEncoder().encodeToString(
                        new byte[PAYLOAD_OVERHEAD]
                );

        assertValidationFailure(
                () -> guardedEncryption.decrypt(
                        new EncryptedSSHKey(payload, 1),
                        context
                )
        );
    }

    @Test
    void shouldNotAccessKeyProviderForOversizedBase64() {

        SSHKeyEncryption guardedEncryption =
                createGuardedEncryption();

        String payload =
                "A".repeat(MAX_BASE64_PAYLOAD_SIZE + 4);

        assertValidationFailure(
                () -> guardedEncryption.decrypt(
                        new EncryptedSSHKey(payload, 1),
                        context
                )
        );
    }

    @Test
    void shouldNotAccessKeyProviderForOversizedBinaryPayload() {

        SSHKeyEncryption guardedEncryption =
                createGuardedEncryption();

        String payload =
                Base64.getEncoder().encodeToString(
                        new byte[MAX_PAYLOAD_SIZE + 1]
                );

        assertValidationFailure(
                () -> guardedEncryption.decrypt(
                        new EncryptedSSHKey(payload, 1),
                        context
                )
        );
    }

    // =====================================================
    // 11. THREAD SAFETY
    // =====================================================

    @Test
    void shouldBeThreadSafe() throws Exception {

        int threadCount = 16;
        int operationCount = 1000;

        ExecutorService executor =
                Executors.newFixedThreadPool(threadCount);

        try {

            List<Callable<Boolean>> tasks =
                    new ArrayList<>();

            for (int i = 0; i < operationCount; i++) {

                final int index = i;

                tasks.add(() -> {

                    SSHKeyEncryptionContext localContext =
                            new SSHKeyEncryptionContext(
                                    UUID.randomUUID(),
                                    UUID.randomUUID()
                            );

                    String input = "PRIVATE-KEY-" + index;

                    EncryptedSSHKey encrypted =
                            encryption.encrypt(input, localContext);

                    String decrypted =
                            encryption.decrypt(
                                    encrypted,
                                    localContext
                            );

                    return input.equals(decrypted);
                });
            }

            List<Future<Boolean>> futures =
                    executor.invokeAll(
                            tasks,
                            60,
                            TimeUnit.SECONDS
                    );

            for (Future<Boolean> future : futures) {

                assertFalse(
                        future.isCancelled(),
                        "Concurrent encryption task timed out"
                );

                assertTrue(future.get());
            }

        } finally {

            executor.shutdownNow();
        }
    }

    // =====================================================
    // HELPER METHODS
    // =====================================================

    private void assertRoundTrip(String input)
            throws GeneralSecurityException {

        EncryptedSSHKey encrypted =
                encryption.encrypt(input, context);

        assertNotNull(encrypted);
        assertNotNull(encrypted.payload());
        assertFalse(encrypted.payload().isBlank());
        assertNotEquals(input, encrypted.payload());

        String decrypted =
                encryption.decrypt(encrypted, context);

        assertEquals(input, decrypted);
    }

    private static SSHKeyEncryptionException
    assertValidationFailure(Executable executable) {

        SSHKeyEncryptionException exception =
                assertThrows(
                        SSHKeyEncryptionException.class,
                        executable
                );

        assertNull(exception.getCause());

        return exception;
    }

    private static SSHKeyEncryptionException
    assertRejectedWithCause(
            Class<? extends Throwable> expectedCause,
            Executable executable) {

        SSHKeyEncryptionException exception =
                assertThrows(
                        SSHKeyEncryptionException.class,
                        executable
                );

        assertInstanceOf(
                expectedCause,
                exception.getCause()
        );

        return exception;
    }

    private static void assertAuthenticationFailure(
            Executable executable) {

        assertRejectedWithCause(
                AEADBadTagException.class,
                executable
        );
    }

    private static byte[] decode(EncryptedSSHKey encrypted) {

        return Base64.getDecoder().decode(encrypted.payload());
    }

    private static EncryptedSSHKey tamper(
            EncryptedSSHKey encrypted,
            int index) {

        byte[] payload = decode(encrypted);

        payload[index] ^= 0x01;

        return new EncryptedSSHKey(
                Base64.getEncoder().encodeToString(payload),
                encrypted.version()
        );
    }

    private static UUID differentUUID(UUID original) {

        return new UUID(
                original.getMostSignificantBits() ^ 1L,
                original.getLeastSignificantBits()
        );
    }

    private static SecretKey generateMasterKey()
            throws GeneralSecurityException {

        KeyGenerator generator =
                KeyGenerator.getInstance("AES");

        generator.init(256);

        return generator.generateKey();
    }

    private static String toPem(byte[] privateKey) {

        String encoded = Base64.getMimeEncoder(
                64,
                new byte[]{'\n'}
        ).encodeToString(privateKey);

        return "-----BEGIN PRIVATE KEY-----\n"
                + encoded
                + "\n-----END PRIVATE KEY-----\n";
    }

    private static SSHKeyEncryption createGuardedEncryption() {

        EncryptionKeyProvider guardedProvider =
                new EncryptionKeyProvider() {

                    @Override
                    public SecretKey getKey(int version) {

                        throw new AssertionError(
                                "getKey() must not be called"
                        );
                    }

                    @Override
                    public int getCurrentVersion() {

                        throw new AssertionError(
                                "getCurrentVersion() must not be called"
                        );
                    }
                };

        return new AESGCMKeyEncryption(guardedProvider);
    }

    // =====================================================
    // IN-MEMORY TEST KEY PROVIDER
    // =====================================================

    private static final class TestKeyProvider
            implements EncryptionKeyProvider {

        private final Map<Integer, SecretKey> keys =
                new HashMap<>();

        private int currentVersion;

        void addKey(int version, SecretKey key) {

            keys.put(version, key);
        }

        void setCurrentVersion(int version) {

            this.currentVersion = version;
        }

        @Override
        public SecretKey getKey(int version) {

            SecretKey key = keys.get(version);

            if (key == null) {

                throw new NoSuchElementException(
                        "No master key for version " + version
                );
            }

            return key;
        }

        @Override
        public int getCurrentVersion() {

            return currentVersion;
        }
    }
}