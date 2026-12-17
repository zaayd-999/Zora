package com.zora.zora.service;

import com.zora.zora.dto.ServerInput;
import com.zora.zora.common.error.ApiException;
import com.zora.zora.dto.SshInput;
import com.zora.zora.repository.ServerRegistrationRepository;
import com.zora.zora.support.PostgresTestDatabase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ServerRegistrationTests {
    private final String key = Base64.getEncoder().encodeToString(new SecureRandom().generateSeed(32));

    @Test
    void encryptedPasswordsAreBoundToTheirRegistration() {
        var cipher = new ServerCredentialCipher(() -> key);
        UUID id = UUID.randomUUID();
        String encrypted = cipher.encrypt(id, "oracle-password");
        assertNotEquals(encrypted, cipher.encrypt(id, "oracle-password"));
        assertEquals("oracle-password", cipher.decrypt(id, encrypted));
        assertThrows(IllegalStateException.class, () -> cipher.decrypt(UUID.randomUUID(), encrypted));
    }

    @Test
    void missingOrInvalidEncryptionKeyProducesAnActionableError() {
        UUID id = UUID.randomUUID();
        for (String invalid : new String[]{null, "", "not base64!", "YWJj"}) {
            var cipher = new ServerCredentialCipher(() -> invalid);
            var error = assertThrows(ApiException.class, () -> cipher.encrypt(id, "oracle-password"));
            assertEquals("SERVER_CREDENTIAL_KEY_INVALID", error.getCode());
            assertFalse(error.getMessage().contains("oracle-password"));
        }
        var missing = new ServerCredentialCipher(() -> { throw new IllegalArgumentException("Missing environment variable"); });
        assertEquals("SERVER_CREDENTIAL_KEY_INVALID",
                assertThrows(ApiException.class, () -> missing.encrypt(id, "oracle-password")).getCode());
    }

    @Test
    @EnabledIf("com.zora.zora.support.PostgresTestDatabase#isAvailable")
    void registrationsSurviveReopeningAndAreIsolatedByOwner() {
        var db = PostgresTestDatabase.get();
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(db.jdbcUrl(), db.username(), db.password()));
        var repo = new ServerRegistrationRepository(jdbc, new ServerCredentialCipher(() -> key));
        UUID owner = PostgresTestDatabase.SEED_USER_ID;
        UUID other = UUID.randomUUID();
        var saved = repo.add(owner, new ServerInput("dev", "localhost", null, "FREE", "dba", "original"));
        UUID id = UUID.fromString(saved.id());
        var reopened = new ServerRegistrationRepository(jdbc, new ServerCredentialCipher(() -> key));
        assertTrue(reopened.list(owner).contains(saved));
        assertEquals(1521, saved.port());
        assertEquals("original", reopened.resolve(owner, id).password());
        assertNotEquals("original", jdbc.queryForObject(
                "SELECT password_encrypted FROM servers_oracle WHERE id = ?", String.class, id));
        var renamed = new ServerInput("renamed", "localhost", 1522, "FREE", "dba", "");
        assertTrue(reopened.list(other).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> reopened.resolve(other, id));
        assertThrows(IllegalArgumentException.class, () -> reopened.update(other, id, renamed));
        assertFalse(reopened.remove(other, id));
        reopened.update(owner, id, renamed);
        assertEquals("renamed", reopened.resolve(owner, id).server().name());
        assertEquals("original", reopened.resolve(owner, id).password());
        reopened.update(owner, id, new ServerInput("renamed", "localhost", 1522, "FREE", "dba", "replacement"));
        assertEquals("replacement", reopened.resolve(owner, id).password());
        assertTrue(reopened.remove(owner, id));
        assertThrows(IllegalArgumentException.class, () -> repo.resolve(owner, id));
    }

    @Test
    @EnabledIf("com.zora.zora.support.PostgresTestDatabase#isAvailable")
    void sshSettingsAreEncryptedOwnedAndRemovable() {
        var db = PostgresTestDatabase.get();
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(db.jdbcUrl(), db.username(), db.password()));
        var repo = new ServerRegistrationRepository(jdbc, new ServerCredentialCipher(() -> key));
        UUID owner = PostgresTestDatabase.SEED_USER_ID;
        UUID other = UUID.randomUUID();
        var server = repo.add(owner, new ServerInput("ssh-test", "localhost", null, "FREE", "dba", null));
        UUID id = UUID.fromString(server.id());
        var input = new SshInput("oracle.example.test", 22, "oracle",
                "SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", "-----BEGIN OPENSSH PRIVATE KEY-----\nsecret\n-----END OPENSSH PRIVATE KEY-----");
        assertTrue(repo.configureSsh(owner, id, input).sshConfigured());
        assertEquals(input.privateKey(), repo.resolveSsh(owner, id).privateKey());
        assertNotEquals(input.privateKey(), jdbc.queryForObject(
                "SELECT ssh_private_key_encrypted FROM servers_oracle WHERE id = ?", String.class, id));
        assertThrows(IllegalArgumentException.class, () -> repo.resolveSsh(other, id));
        assertThrows(IllegalArgumentException.class, () -> repo.configureSsh(other, id, input));
        assertFalse(repo.removeSsh(owner, id).sshConfigured());
        assertThrows(IllegalArgumentException.class, () -> repo.resolveSsh(owner, id));
        repo.remove(owner, id);
    }
}
