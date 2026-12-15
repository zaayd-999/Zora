package com.zora.zora.infrastructure.ssh.key.utils;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class SSHBinaryUtils {

    private static final int MAX_FIELD_LENGTH = 65536;

    private SSHBinaryUtils() {
    }

    public static void writeString(
            DataOutputStream output,
            byte[] value
    ) throws IOException {

        output.writeInt(value.length);
        output.write(value);
    }

    public static void writeString(
            DataOutputStream output,
            String value
    ) throws IOException {

        writeString(
                output,
                value.getBytes(StandardCharsets.US_ASCII)
        );
    }

    public static byte[] readString(
            DataInputStream input
    ) throws IOException {

        int length = input.readInt();

        if (length < 0 || length > MAX_FIELD_LENGTH) {
            throw new IOException("Invalid SSH field length");
        }

        byte[] value = new byte[length];

        input.readFully(value);

        return value;
    }

    public static String readText(
            DataInputStream input
    ) throws IOException {

        return new String(
                readString(input),
                StandardCharsets.US_ASCII
        );
    }

    public static void writeMpint(
            DataOutputStream output,
            BigInteger value
    ) throws IOException {

        if (value.signum() == 0) {
            writeString(output, new byte[0]);
            return;
        }

        writeString(output, value.toByteArray());
    }

    public static BigInteger readMpint(
            DataInputStream input
    ) throws IOException {

        byte[] value = readString(input);

        if (value.length == 0) {
            return BigInteger.ZERO;
        }

        return new BigInteger(value);
    }

    public static byte[] decodePublicKeyBlob(
            String encodedKey,
            String expectedAlgorithm
    ) throws IOException {

        if (encodedKey == null || encodedKey.isBlank()) {
            throw new IOException("Public key cannot be empty");
        }

        String[] parts = encodedKey.trim().split("\\s+", 3);

        if (parts.length < 2) {
            throw new IOException("Invalid OpenSSH public key");
        }

        if (!expectedAlgorithm.equals(parts[0])) {
            throw new IOException("Unexpected SSH key algorithm");
        }

        try {
            return Base64.getDecoder().decode(parts[1]);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid public key Base64", e);
        }
    }

    public static void verifyAlgorithm(
            DataInputStream input,
            String expectedAlgorithm
    ) throws IOException {

        String actualAlgorithm = readText(input);

        if (!expectedAlgorithm.equals(actualAlgorithm)) {
            throw new IOException(
                    "Unexpected binary SSH key algorithm"
            );
        }
    }

    public static void verifyEnd(
            DataInputStream input
    ) throws IOException {

        if (input.read() != -1) {
            throw new IOException("Unexpected trailing key data");
        }
    }
}
