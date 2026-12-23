package com.zora.zora.infrastructure.ssh.encryption;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;
import java.util.NoSuchElementException;
import java.util.UUID;

import javax.crypto.AEADBadTagException;

import com.zora.zora.infrastructure.ssh.encryption.context.SSHKeyEncryptionContext;
import com.zora.zora.infrastructure.ssh.encryption.enums.EncryptionAlgorithm;
import com.zora.zora.infrastructure.ssh.encryption.exception.SSHKeyEncryptionException;
import com.zora.zora.infrastructure.ssh.encryption.strategy.SSHKeyEncryptionProvider;

public class EncryptionDemo {

    private static final int MAX_PRIVATE_KEY_SIZE = 16 * 1024;
    private static final int NONCE_SIZE = 12;
    private static final int TAG_SIZE = 16;
    private static final int PAYLOAD_OVERHEAD = NONCE_SIZE + TAG_SIZE;

    private static final int MAX_PAYLOAD_SIZE =
            MAX_PRIVATE_KEY_SIZE + PAYLOAD_OVERHEAD;

    private static final int MAX_BASE64_PAYLOAD_SIZE =
            4 * ((MAX_PAYLOAD_SIZE + 2) / 3);

    private static int passed = 0;
    private static int failed = 0;

    @FunctionalInterface
    private interface TestAction {
        void execute() throws Exception;
    }

    public static void main(String[] args) throws Exception {

        SSHKeyEncryption encryption =
                SSHKeyEncryptionProvider.getInstance()
                        .getStrategy(EncryptionAlgorithm.AES_256_GCM);

        SSHKeyEncryptionContext context =
                new SSHKeyEncryptionContext(
                        UUID.randomUUID(),
                        UUID.randomUUID()
                );

        String privateKey = "ZORA-SSH-ENCRYPTION-TEST";

        EncryptedSSHKey encrypted =
                encryption.encrypt(privateKey, context);

        int version = encrypted.version();

        printSection("1. REGRESSION TESTS");

        test("Encryption and decryption round trip", () -> {
            String decrypted = encryption.decrypt(encrypted, context);
            require(privateKey.equals(decrypted));
        });

        test("Correct binary payload structure", () -> {
            byte[] payload =
                    Base64.getDecoder().decode(encrypted.payload());

            require(payload.length ==
                    privateKey.getBytes(StandardCharsets.UTF_8).length
                            + PAYLOAD_OVERHEAD);
        });

        test("Unique nonces", () -> {
            EncryptedSSHKey second =
                    encryption.encrypt(privateKey, context);

            byte[] firstNonce = Arrays.copyOf(
                    Base64.getDecoder().decode(encrypted.payload()),
                    NONCE_SIZE
            );

            byte[] secondNonce = Arrays.copyOf(
                    Base64.getDecoder().decode(second.payload()),
                    NONCE_SIZE
            );

            require(!Arrays.equals(firstNonce, secondNonce));
        });

        test("Different encrypted payloads", () -> {
            EncryptedSSHKey second =
                    encryption.encrypt(privateKey, context);

            require(!encrypted.payload().equals(second.payload()));
        });

        test("Tampered nonce rejected", () -> {
            expectRejected(
                    () -> encryption.decrypt(
                            tamper(encrypted, 0), context
                    ),
                    AEADBadTagException.class
            );
        });

        test("Tampered ciphertext rejected", () -> {
            expectRejected(
                    () -> encryption.decrypt(
                            tamper(encrypted, NONCE_SIZE), context
                    ),
                    AEADBadTagException.class
            );
        });

        test("Tampered authentication tag rejected", () -> {
            byte[] payload =
                    Base64.getDecoder().decode(encrypted.payload());

            expectRejected(
                    () -> encryption.decrypt(
                            tamper(encrypted, payload.length - 1),
                            context
                    ),
                    AEADBadTagException.class
            );
        });

        test("Incorrect user ID rejected", () -> {
            SSHKeyEncryptionContext wrongContext =
                    new SSHKeyEncryptionContext(
                            differentUUID(context.userId()),
                            context.serverId()
                    );

            expectRejected(
                    () -> encryption.decrypt(encrypted, wrongContext),
                    AEADBadTagException.class
            );
        });

        test("Incorrect server ID rejected", () -> {
            SSHKeyEncryptionContext wrongContext =
                    new SSHKeyEncryptionContext(
                            context.userId(),
                            differentUUID(context.serverId())
                    );

            expectRejected(
                    () -> encryption.decrypt(encrypted, wrongContext),
                    AEADBadTagException.class
            );
        });

        test("Incorrect user and server IDs rejected", () -> {
            SSHKeyEncryptionContext wrongContext =
                    new SSHKeyEncryptionContext(
                            differentUUID(context.userId()),
                            differentUUID(context.serverId())
                    );

            expectRejected(
                    () -> encryption.decrypt(encrypted, wrongContext),
                    AEADBadTagException.class
            );
        });

        test("Reconstructed context accepted", () -> {
            SSHKeyEncryptionContext reconstructed =
                    new SSHKeyEncryptionContext(
                            UUID.fromString(context.userId().toString()),
                            UUID.fromString(context.serverId().toString())
                    );

            require(privateKey.equals(
                    encryption.decrypt(encrypted, reconstructed)
            ));
        });

        printSection("2. ENCRYPTION INPUT VALIDATION");

        test("Null private key rejected", () ->
                expectRejected(
                        () -> encryption.encrypt(null, context)
                )
        );

        test("Empty private key rejected", () ->
                expectRejected(
                        () -> encryption.encrypt("", context)
                )
        );

        test("Blank private key rejected", () ->
                expectRejected(
                        () -> encryption.encrypt(" \n\t ", context)
                )
        );

        test("Null encryption context rejected", () ->
                expectRejected(
                        () -> encryption.encrypt(privateKey, null)
                )
        );

        test("Null user ID rejected during encryption", () ->
                expectRejected(
                        () -> encryption.encrypt(
                                privateKey,
                                new SSHKeyEncryptionContext(
                                        null, context.serverId()
                                )
                        )
                )
        );

        test("Null server ID rejected during encryption", () ->
                expectRejected(
                        () -> encryption.encrypt(
                                privateKey,
                                new SSHKeyEncryptionContext(
                                        context.userId(), null
                                )
                        )
                )
        );

        printSection("3. DECRYPTION INPUT VALIDATION");

        test("Null encrypted key rejected", () ->
                expectRejected(
                        () -> encryption.decrypt(null, context)
                )
        );

        test("Null payload rejected", () ->
                expectRejected(
                        () -> encryption.decrypt(
                                new EncryptedSSHKey(null, version),
                                context
                        )
                )
        );

        test("Empty payload rejected", () ->
                expectRejected(
                        () -> encryption.decrypt(
                                new EncryptedSSHKey("", version),
                                context
                        )
                )
        );

        test("Blank payload rejected", () ->
                expectRejected(
                        () -> encryption.decrypt(
                                new EncryptedSSHKey(" \n\t ", version),
                                context
                        )
                )
        );

        test("Zero key version rejected", () ->
                expectRejected(
                        () -> encryption.decrypt(
                                new EncryptedSSHKey(
                                        encrypted.payload(), 0
                                ),
                                context
                        )
                )
        );

        test("Negative key version rejected", () ->
                expectRejected(
                        () -> encryption.decrypt(
                                new EncryptedSSHKey(
                                        encrypted.payload(), -1
                                ),
                                context
                        )
                )
        );

        test("Null decryption context rejected", () ->
                expectRejected(
                        () -> encryption.decrypt(encrypted, null)
                )
        );

        test("Null user ID rejected during decryption", () ->
                expectRejected(
                        () -> encryption.decrypt(
                                encrypted,
                                new SSHKeyEncryptionContext(
                                        null, context.serverId()
                                )
                        )
                )
        );

        test("Null server ID rejected during decryption", () ->
                expectRejected(
                        () -> encryption.decrypt(
                                encrypted,
                                new SSHKeyEncryptionContext(
                                        context.userId(), null
                                )
                        )
                )
        );

        printSection("4. EXCEPTION HANDLING");

        test("Malformed Base64 rejected with preserved cause", () ->
                expectRejected(
                        () -> encryption.decrypt(
                                new EncryptedSSHKey(
                                        "INVALID-BASE64-@@@", version
                                ),
                                context
                        ),
                        IllegalArgumentException.class
                )
        );

        test("Unknown master key version rejected", () ->
                expectRejected(
                        () -> encryption.decrypt(
                                new EncryptedSSHKey(
                                        encrypted.payload(),
                                        Integer.MAX_VALUE
                                ),
                                context
                        ),
                        NoSuchElementException.class
                )
        );

        test("Validation exception has no wrapped cause", () -> {
            SSHKeyEncryptionException exception =
                    expectRejected(
                            () -> encryption.encrypt(null, context)
                    );

            require(exception.getCause() == null);
        });

        printSection("5. PRIVATE KEY SIZE LIMITS");

        test("Private key below maximum size accepted", () -> {
            String input = "A".repeat(MAX_PRIVATE_KEY_SIZE - 1);

            assertRoundTrip(encryption, input, context);
        });

        test("Private key at maximum size accepted", () -> {
            String input = "A".repeat(MAX_PRIVATE_KEY_SIZE);

            assertRoundTrip(encryption, input, context);
        });

        test("Private key above maximum size rejected", () -> {
            String input = "A".repeat(MAX_PRIVATE_KEY_SIZE + 1);

            expectRejected(
                    () -> encryption.encrypt(input, context)
            );
        });

        test("UTF-8 input at maximum byte size accepted", () -> {
            String input = "\u00E9".repeat(MAX_PRIVATE_KEY_SIZE / 2);

            require(input.getBytes(StandardCharsets.UTF_8).length
                    == MAX_PRIVATE_KEY_SIZE);

            assertRoundTrip(encryption, input, context);
        });

        test("UTF-8 input exceeding byte limit rejected", () -> {
            String input =
                    "\u00E9".repeat(MAX_PRIVATE_KEY_SIZE / 2 + 1);

            require(input.length() <= MAX_PRIVATE_KEY_SIZE);

            require(input.getBytes(StandardCharsets.UTF_8).length
                    > MAX_PRIVATE_KEY_SIZE);

            expectRejected(
                    () -> encryption.encrypt(input, context)
            );
        });

        printSection("6. ENCRYPTED PAYLOAD SIZE LIMITS");

        test("Oversized Base64 payload rejected", () -> {
            String payload =
                    "A".repeat(MAX_BASE64_PAYLOAD_SIZE + 4);

            expectRejected(
                    () -> encryption.decrypt(
                            new EncryptedSSHKey(payload, version),
                            context
                    )
            );
        });

        test("Payload smaller than overhead rejected", () -> {
            String payload = Base64.getEncoder().encodeToString(
                    new byte[PAYLOAD_OVERHEAD - 1]
            );

            expectRejected(
                    () -> encryption.decrypt(
                            new EncryptedSSHKey(payload, version),
                            context
                    )
            );
        });

        test("Payload equal to overhead rejected", () -> {
            String payload = Base64.getEncoder().encodeToString(
                    new byte[PAYLOAD_OVERHEAD]
            );

            expectRejected(
                    () -> encryption.decrypt(
                            new EncryptedSSHKey(payload, version),
                            context
                    )
            );
        });

        test("Oversized binary payload rejected before decryption", () -> {
            String payload = Base64.getEncoder().encodeToString(
                    new byte[MAX_PAYLOAD_SIZE + 1]
            );

            require(payload.length() <= MAX_BASE64_PAYLOAD_SIZE);

            SSHKeyEncryptionException exception =
                    expectRejected(
                            () -> encryption.decrypt(
                                    new EncryptedSSHKey(payload, version),
                                    context
                            )
                    );

            require(exception.getCause() == null);
            require("Invalid encrypted payload length"
                    .equals(exception.getMessage()));
        });

        test("Maximum valid encrypted payload accepted", () -> {
            String input = "A".repeat(MAX_PRIVATE_KEY_SIZE);

            EncryptedSSHKey maximum =
                    encryption.encrypt(input, context);

            byte[] decoded =
                    Base64.getDecoder().decode(maximum.payload());

            require(decoded.length == MAX_PAYLOAD_SIZE);

            require(maximum.payload().length()
                    == MAX_BASE64_PAYLOAD_SIZE);

            require(input.equals(
                    encryption.decrypt(maximum, context)
            ));
        });

        test("Minimum valid encrypted payload accepted", () -> {
            String input = "A";

            EncryptedSSHKey minimum =
                    encryption.encrypt(input, context);

            byte[] decoded =
                    Base64.getDecoder().decode(minimum.payload());

            require(decoded.length == PAYLOAD_OVERHEAD + 1);

            require(input.equals(
                    encryption.decrypt(minimum, context)
            ));
        });

        printSummary();
    }

    private static void assertRoundTrip(
            SSHKeyEncryption encryption,
            String input,
            SSHKeyEncryptionContext context)
            throws GeneralSecurityException {

        EncryptedSSHKey encrypted =
                encryption.encrypt(input, context);

        String decrypted =
                encryption.decrypt(encrypted, context);

        require(input.equals(decrypted));
    }

    private static EncryptedSSHKey tamper(
            EncryptedSSHKey encrypted,
            int index) {

        byte[] payload =
                Base64.getDecoder().decode(encrypted.payload());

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

    private static SSHKeyEncryptionException expectRejected(
            TestAction action) throws Exception {

        try {
            action.execute();

        } catch (SSHKeyEncryptionException e) {
            return e;
        }

        throw new AssertionError(
                "Expected SSHKeyEncryptionException"
        );
    }

    private static void expectRejected(
            TestAction action,
            Class<? extends Throwable> expectedCause)
            throws Exception {

        SSHKeyEncryptionException exception =
                expectRejected(action);

        require(expectedCause.isInstance(exception.getCause()));
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new AssertionError("Assertion failed");
        }
    }

    private static void test(
            String name,
            TestAction action) {

        try {
            action.execute();

            passed++;

            System.out.printf("[PASS] %s%n", name);

        } catch (Exception | AssertionError e) {

            failed++;

            System.out.printf(
                    "[FAIL] %s (%s)%n",
                    name,
                    e.getClass().getSimpleName()
            );
        }
    }

    private static void printSection(String title) {
        System.out.println();
        System.out.println("=".repeat(65));
        System.out.println(title);
        System.out.println("=".repeat(65));
    }

    private static void printSummary() {

        int total = passed + failed;

        printSection("FINAL TEST RESULTS");

        System.out.println("Total tests : " + total);
        System.out.println("Passed      : " + passed);
        System.out.println("Failed      : " + failed);

        System.out.printf(
                "Success rate: %.2f%%%n",
                total == 0 ? 0.0 : passed * 100.0 / total
        );

        if (failed > 0) {
            throw new AssertionError(
                    failed + " encryption checks failed"
            );
        }

        System.out.println();
        System.out.println("ALL ENCRYPTION CHECKS PASSED");
    }
}