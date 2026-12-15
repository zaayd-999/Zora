package com.zora.zora.infrastructure.ssh.key.utils.publickey;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;
import com.zora.zora.infrastructure.ssh.key.utils.SSHBinaryUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import java.math.BigInteger;

import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.GeneralSecurityException;
import java.security.interfaces.EdECPublicKey;
import java.security.spec.EdECPoint;
import java.security.spec.EdECPublicKeySpec;
import java.security.spec.NamedParameterSpec;

import java.util.Base64;

public final class Ed25519PublicKeyUtils
        implements SSHPublicKeyUtils {

    private static final SSHKeyAlgorithm ALGORITHM =
            SSHKeyAlgorithm.ED25519;

    private static final int KEY_LENGTH = 32;

    private static final BigInteger FIELD_PRIME =
            BigInteger.ONE.shiftLeft(255)
                    .subtract(BigInteger.valueOf(19));

    @Override
    public String encode(PublicKey key) throws IOException {

        if (!(key instanceof EdECPublicKey edKey)) {
            throw new IllegalArgumentException(
                    "Expected an Ed25519 public key"
            );
        }

        if (!NamedParameterSpec.ED25519.getName()
                .equalsIgnoreCase(edKey.getParams().getName())) {

            throw new IllegalArgumentException(
                    "Unsupported Edwards curve"
            );
        }

        byte[] compressedPoint =
                compressPoint(edKey.getPoint());

        ByteArrayOutputStream buffer =
                new ByteArrayOutputStream();

        try (DataOutputStream output =
                     new DataOutputStream(buffer)) {

            SSHBinaryUtils.writeString(
                    output,
                    ALGORITHM.getSshAlgorithm()
            );

            SSHBinaryUtils.writeString(
                    output,
                    compressedPoint
            );
        }

        return ALGORITHM.getSshAlgorithm()
                + " "
                + Base64.getEncoder()
                        .encodeToString(buffer.toByteArray());
    }

    @Override
    public PublicKey decode(String encodedKey)
            throws IOException, GeneralSecurityException {

        byte[] decoded = SSHBinaryUtils.decodePublicKeyBlob(
                encodedKey,
                ALGORITHM.getSshAlgorithm()
        );

        try (DataInputStream input = new DataInputStream(
                new ByteArrayInputStream(decoded))) {

            SSHBinaryUtils.verifyAlgorithm(
                    input,
                    ALGORITHM.getSshAlgorithm()
            );

            byte[] compressedPoint =
                    SSHBinaryUtils.readString(input);

            SSHBinaryUtils.verifyEnd(input);

            EdECPoint point =
                    decompressPoint(compressedPoint);

            EdECPublicKeySpec keySpec =
                    new EdECPublicKeySpec(
                            NamedParameterSpec.ED25519,
                            point
                    );

            KeyFactory keyFactory =
                    KeyFactory.getInstance(
                            ALGORITHM.getAlgorithm()
                    );

            return keyFactory.generatePublic(keySpec);
        }
    }

    private byte[] compressPoint(EdECPoint point) {

        BigInteger y = point.getY();

        if (y.signum() < 0 ||
                y.compareTo(FIELD_PRIME) >= 0) {

            throw new IllegalArgumentException(
                    "Invalid Ed25519 Y coordinate"
            );
        }

        byte[] bigEndian = y.toByteArray();

        byte[] littleEndian = new byte[KEY_LENGTH];

        for (int i = 0;
             i < Math.min(bigEndian.length, KEY_LENGTH);
             i++) {

            littleEndian[i] =
                    bigEndian[bigEndian.length - 1 - i];
        }

        if (point.isXOdd()) {
            littleEndian[KEY_LENGTH - 1] |= (byte) 0x80;
        }

        return littleEndian;
    }

    private EdECPoint decompressPoint(byte[] compressed)
            throws IOException {

        if (compressed.length != KEY_LENGTH) {
            throw new IOException(
                    "Invalid Ed25519 public key length"
            );
        }

        byte[] littleEndian = compressed.clone();

        boolean xOdd =
                (littleEndian[KEY_LENGTH - 1] & 0x80) != 0;

        littleEndian[KEY_LENGTH - 1] &= (byte) 0x7F;

        byte[] bigEndian = new byte[KEY_LENGTH];

        for (int i = 0; i < KEY_LENGTH; i++) {

            bigEndian[i] =
                    littleEndian[KEY_LENGTH - 1 - i];
        }

        BigInteger y = new BigInteger(1, bigEndian);

        if (y.compareTo(FIELD_PRIME) >= 0) {
            throw new IOException(
                    "Invalid Ed25519 Y coordinate"
            );
        }

        return new EdECPoint(xOdd, y);
    }
}
