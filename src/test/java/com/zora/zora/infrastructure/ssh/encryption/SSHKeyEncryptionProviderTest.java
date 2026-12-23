package com.zora.zora.infrastructure.ssh.encryption;

import static org.junit.jupiter.api.Assertions.*;

import java.util.NoSuchElementException;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;

import com.zora.zora.infrastructure.ssh.encryption.context.SSHKeyEncryptionContext;
import com.zora.zora.infrastructure.ssh.encryption.enums.EncryptionAlgorithm;
import com.zora.zora.infrastructure.ssh.encryption.exception.SSHKeyEncryptionException;
import com.zora.zora.infrastructure.ssh.encryption.provider.EnvironmentKeyProvider;
import com.zora.zora.infrastructure.ssh.encryption.strategy.AESGCMKeyEncryption;
import com.zora.zora.infrastructure.ssh.encryption.strategy.SSHKeyEncryptionProvider;

class SSHKeyEncryptionProviderTest {

    // =====================================================
    // 1. SINGLETON PATTERN
    // =====================================================

    @Test
    void shouldReturnSameEncryptionProviderInstance() {

        SSHKeyEncryptionProvider first =
                SSHKeyEncryptionProvider.getInstance();

        SSHKeyEncryptionProvider second =
                SSHKeyEncryptionProvider.getInstance();

        assertNotNull(first);
        assertNotNull(second);

        assertSame(first, second);
    }

    @Test
    void shouldReturnSameEnvironmentKeyProviderInstance() {

        EnvironmentKeyProvider first =
                EnvironmentKeyProvider.getInstance();

        EnvironmentKeyProvider second =
                EnvironmentKeyProvider.getInstance();

        assertNotNull(first);
        assertNotNull(second);

        assertSame(first, second);
    }

    // =====================================================
    // 2. STRATEGY PATTERN
    // =====================================================

    @Test
    void shouldReturnCorrectEncryptionStrategy() {

        SSHKeyEncryptionProvider provider =
                SSHKeyEncryptionProvider.getInstance();

        SSHKeyEncryption strategy =
                provider.getStrategy(
                        EncryptionAlgorithm.AES_256_GCM
                );

        assertNotNull(strategy);

        assertInstanceOf(
                AESGCMKeyEncryption.class,
                strategy
        );
    }

    @Test
    void shouldReuseEncryptionStrategyInstance() {

        SSHKeyEncryptionProvider provider =
                SSHKeyEncryptionProvider.getInstance();

        SSHKeyEncryption first =
                provider.getStrategy(
                        EncryptionAlgorithm.AES_256_GCM
                );

        SSHKeyEncryption second =
                provider.getStrategy(
                        EncryptionAlgorithm.AES_256_GCM
                );

        assertSame(first, second);
    }

    @Test
    void shouldRejectNullEncryptionAlgorithm() {

        SSHKeyEncryptionProvider provider =
                SSHKeyEncryptionProvider.getInstance();

        assertThrows(
                NoSuchElementException.class,
                () -> provider.getStrategy(null)
        );
    }

    // =====================================================
    // 3. ENVIRONMENT MASTER KEY VALIDATION
    // =====================================================

    @Test
    void shouldLoadValidAES256MasterKey() {

        EnvironmentKeyProvider provider =
                EnvironmentKeyProvider.getInstance();

        int version = provider.getCurrentVersion();

        assertTrue(version >= 1);

        SecretKey masterKey =
                provider.getKey(version);

        assertNotNull(masterKey);

        assertEquals(
                "AES",
                masterKey.getAlgorithm()
        );

        assertNotNull(masterKey.getEncoded());

        assertEquals(
                32,
                masterKey.getEncoded().length
        );
    }

    @Test
    void shouldRejectUnknownMasterKeyVersion() {

        EnvironmentKeyProvider provider =
                EnvironmentKeyProvider.getInstance();

        assertThrows(
                NoSuchElementException.class,
                () -> provider.getKey(0)
        );
    }

    @Test
    void shouldRejectNegativeMasterKeyVersion() {

        EnvironmentKeyProvider provider =
                EnvironmentKeyProvider.getInstance();

        assertThrows(
                NoSuchElementException.class,
                () -> provider.getKey(-1)
        );
    }

    // =====================================================
    // 4. REAL PROVIDER INTEGRATION
    // =====================================================

    @Test
    void shouldEncryptAndDecryptUsingRealMasterKey()
            throws Exception {

        SSHKeyEncryption encryption =
                SSHKeyEncryptionProvider.getInstance()
                        .getStrategy(
                                EncryptionAlgorithm.AES_256_GCM
                        );

        SSHKeyEncryptionContext context =
                new SSHKeyEncryptionContext(
                        UUID.randomUUID(),
                        UUID.randomUUID()
                );

        String privateKey =
                "ZORA-REAL-PROVIDER-INTEGRATION-TEST";

        EncryptedSSHKey encrypted =
                encryption.encrypt(privateKey, context);

        assertNotNull(encrypted);
        assertNotNull(encrypted.payload());

        assertFalse(encrypted.payload().isBlank());

        assertNotEquals(
                privateKey,
                encrypted.payload()
        );

        assertEquals(
                EnvironmentKeyProvider.getInstance()
                        .getCurrentVersion(),
                encrypted.version()
        );

        String decrypted =
                encryption.decrypt(encrypted, context);

        assertEquals(privateKey, decrypted);
    }

    @Test
    void shouldRejectInvalidInputUsingRealProvider() {

        SSHKeyEncryption encryption =
                SSHKeyEncryptionProvider.getInstance()
                        .getStrategy(
                                EncryptionAlgorithm.AES_256_GCM
                        );

        SSHKeyEncryptionContext context =
                new SSHKeyEncryptionContext(
                        UUID.randomUUID(),
                        UUID.randomUUID()
                );

        SSHKeyEncryptionException exception =
                assertThrows(
                        SSHKeyEncryptionException.class,
                        () -> encryption.encrypt(null, context)
                );

        assertNull(exception.getCause());
    }

    @Test
    void shouldAuthenticateContextUsingRealProvider()
            throws Exception {

        SSHKeyEncryption encryption =
                SSHKeyEncryptionProvider.getInstance()
                        .getStrategy(
                                EncryptionAlgorithm.AES_256_GCM
                        );

        SSHKeyEncryptionContext context =
                new SSHKeyEncryptionContext(
                        UUID.randomUUID(),
                        UUID.randomUUID()
                );

        EncryptedSSHKey encrypted =
                encryption.encrypt(
                        "ZORA-AAD-INTEGRATION-TEST",
                        context
                );

        UUID differentServerId = new UUID(
                context.serverId().getMostSignificantBits() ^ 1L,
                context.serverId().getLeastSignificantBits()
        );

        SSHKeyEncryptionContext wrongContext =
                new SSHKeyEncryptionContext(
                        context.userId(),
                        differentServerId
                );

        SSHKeyEncryptionException exception =
                assertThrows(
                        SSHKeyEncryptionException.class,
                        () -> encryption.decrypt(
                                encrypted,
                                wrongContext
                        )
                );

        assertInstanceOf(
                javax.crypto.AEADBadTagException.class,
                exception.getCause()
        );
    }
}