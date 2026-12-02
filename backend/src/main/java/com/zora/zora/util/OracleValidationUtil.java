package com.zora.zora.util;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Utility class for validating Oracle identifiers, file names, and other inputs.
 * All methods are static and stateless.
 */
public final class OracleValidationUtil {

    /**
     * Oracle identifier pattern: starts with letter, contains letters/numbers/_/$/#, max 30 chars.
     */
    private static final Pattern IDENTIFIER = Pattern.compile("^[A-Za-z][A-Za-z0-9_$#]{0,29}$");

    /**
     * Private constructor to prevent instantiation.
     */
    private OracleValidationUtil() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /**
     * Validates an Oracle identifier (schema, table, directory, etc.).
     * Oracle identifiers must:
     * - Start with a letter (A-Z, a-z)
     * - Contain only letters, numbers, underscore, dollar sign, or hash
     * - Be 30 characters or less
     *
     * @param value The identifier to validate
     * @param label Descriptive label for error messages (e.g., "Schema name")
     * @return The validated identifier in uppercase
     * @throws IllegalArgumentException If validation fails
     */
    public static String validateIdentifier(String value, String label) {
        if (value == null || !IDENTIFIER.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    label + " must start with a letter and contain only letters, numbers, " +
                            "underscores, dollar signs, or number signs (up to 30 characters)."
            );
        }
        return value.toUpperCase(Locale.ROOT);
    }

    /**
     * Validates a file name to prevent path traversal attacks.
     * File names must not contain:
     * - Path separators (/ or \)
     * - Parent directory references (..)
     * - Be empty or blank
     *
     * @param value The file name to validate
     * @param label Descriptive label for error messages (e.g., "Dump file name")
     * @return The validated file name
     * @throws IllegalArgumentException If validation fails
     */
    public static String validateFileName(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " cannot be empty.");
        }

        // Check for path traversal attempts
        if (value.contains("..") || value.contains("/") || value.contains("\\")) {
            throw new IllegalArgumentException(label + " contains invalid characters.");
        }

        return value;
    }

    /**
     * Validates a password for Oracle users.
     * Passwords must:
     * - Be at least 4 characters long
     * - Not contain control characters
     *
     * @param value The password to validate
     * @return The validated password
     * @throws IllegalArgumentException If validation fails
     */
    public static String validatePassword(String value) {
        if (value == null || value.length() < 4 || value.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(
                    "Password must be at least 4 characters and contain no control characters."
            );
        }
        return value;
    }

    /**
     * Validates a maximum size value.
     *
     * @param maxSizeBytes The size to validate
     * @throws IllegalArgumentException If size is not positive
     */
    public static void validateMaxSize(Long maxSizeBytes) {
        if (maxSizeBytes != null && maxSizeBytes <= 0) {
            throw new IllegalArgumentException("Maximum size must be greater than zero.");
        }
    }

    /**
     * Validates an Oracle port number.
     *
     * @param port Port number to validate
     * @throws IllegalArgumentException If port is out of valid range
     */
    public static void validatePort(Integer port) {
        if (port != null && (port < 1 || port > 65535)) {
            throw new IllegalArgumentException("Port must be between 1 and 65535.");
        }
    }

    /**
     * Validates that a string is not null or blank.
     *
     * @param value The string to validate
     * @param label Descriptive label for error messages
     * @return The validated string
     * @throws IllegalArgumentException If validation fails
     */
    public static String validateNotBlank(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " cannot be empty.");
        }
        return value;
    }

    /**
     * Sanitizes a string for use in SQL by escaping single quotes.
     *
     * @param value The string to sanitize
     * @return Sanitized string with single quotes escaped
     */
    public static String escapeSingleQuotes(String value) {
        return value == null ? null : value.replace("'", "''");
    }
}
