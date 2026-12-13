
package com.zora.zora.auth.security;

import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;

public final class SecurityUtilityService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int SALT_LENGTH = 16;

    private SecurityUtilityService() {
        throw new UnsupportedOperationException("Utility class");
    }

    public static String generateCode(int length) {
        if (length < 1 || length > 18) {
            throw new IllegalArgumentException(
                    "Length must be between 1 and 18"
            );
        }

        long bound = (long) Math.pow(10, length);
        long number = SECURE_RANDOM.nextLong(bound);

        return "0".repeat(length - Long.toString(number).length()) + number;
    }

    public static String generateCode() {
        return generateCode(6);
    }

    public static String generateRefreshToken() {
        byte[] token = new byte[32];
        SECURE_RANDOM.nextBytes(token);

        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(token);
    }

    public static String hash(
            String plainText,
            HashAlgorithm algorithm,
            boolean useSalt
    ) {
        if (plainText == null || plainText.isBlank()) {
            throw new IllegalArgumentException("Value cannot be null or empty");
        }

        if (algorithm == null) {
            algorithm = HashAlgorithm.SHA256;
        }

        if (useSalt) {
            String salt = generateSalt();
            String hash = calculateHash(plainText + ":" + salt, algorithm);

            return "$" + algorithm.getName() + "$" + salt + "$" + hash;
        }

        String hash = calculateHash(plainText, algorithm);

        return "$" + algorithm.getName() + "$" + hash;
    }

    public static String hash(String plainText, boolean useSalt) {
        return hash(plainText, HashAlgorithm.SHA256, useSalt);
    }

    public static boolean verifyHash(String plainText, String hashedText) {
        if (plainText == null || hashedText == null) {
            return false;
        }

        String[] parts = hashedText.split("\\$", -1);

        if (parts.length != 3 && parts.length != 4) {
            return false;
        }

        if (!parts[0].isEmpty()) {
            return false;
        }

        HashAlgorithm algorithm;

        try {
            algorithm = HashAlgorithm.fromName(parts[1]);
        } catch (IllegalArgumentException e) {
            return false;
        }

        boolean useSalt = parts.length == 4;

        String salt = useSalt ? parts[2] : null;
        String expectedHash = useSalt ? parts[3] : parts[2];

        if (expectedHash.isEmpty() || (useSalt && salt.isEmpty())) {
            return false;
        }

        String actualHash = useSalt
                ? calculateHash(plainText + ":" + salt, algorithm)
                : calculateHash(plainText, algorithm);

        return MessageDigest.isEqual(
                actualHash.getBytes(StandardCharsets.UTF_8),
                expectedHash.getBytes(StandardCharsets.UTF_8)
        );
    }

    private static String generateSalt() {
        byte[] salt = new byte[SALT_LENGTH];
        SECURE_RANDOM.nextBytes(salt);

        return HexFormat.of().formatHex(salt);
    }

    private static String calculateHash(
            String value,
            HashAlgorithm algorithm
    ) {
        try {
            MessageDigest digest = MessageDigest.getInstance(
                    algorithm.getAlgorithm()
            );

            byte[] hash = digest.digest(
                    value.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    "Hashing algorithm unavailable: " + algorithm.getAlgorithm(), e
            );
        }
    }
}
