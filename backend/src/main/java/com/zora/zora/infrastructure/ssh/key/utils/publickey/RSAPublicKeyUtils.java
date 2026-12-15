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
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;

import java.util.Base64;

public final class RSAPublicKeyUtils
        implements SSHPublicKeyUtils {

    private static final SSHKeyAlgorithm ALGORITHM =
            SSHKeyAlgorithm.RSA;

    @Override
    public String encode(PublicKey key) throws IOException {

        if (!(key instanceof RSAPublicKey rsaKey)) {
            throw new IllegalArgumentException(
                    "Expected an RSA public key"
            );
        }

        ByteArrayOutputStream buffer =
                new ByteArrayOutputStream();

        try (DataOutputStream output =
                     new DataOutputStream(buffer)) {

            SSHBinaryUtils.writeString(
                    output,
                    ALGORITHM.getSshAlgorithm()
            );

            SSHBinaryUtils.writeMpint(
                    output,
                    rsaKey.getPublicExponent()
            );

            SSHBinaryUtils.writeMpint(
                    output,
                    rsaKey.getModulus()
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

            BigInteger exponent =
                    SSHBinaryUtils.readMpint(input);

            BigInteger modulus =
                    SSHBinaryUtils.readMpint(input);

            SSHBinaryUtils.verifyEnd(input);

            if (exponent.signum() <= 0 ||
                    modulus.signum() <= 0) {

                throw new IOException(
                        "Invalid RSA public key components"
                );
            }

            RSAPublicKeySpec keySpec =
                    new RSAPublicKeySpec(modulus, exponent);

            KeyFactory keyFactory =
                    KeyFactory.getInstance(
                            ALGORITHM.getAlgorithm()
                    );

            return keyFactory.generatePublic(keySpec);
        }
    }
}
