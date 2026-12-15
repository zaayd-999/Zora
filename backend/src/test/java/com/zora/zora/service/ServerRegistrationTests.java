package com.zora.zora.service;

import com.zora.zora.dto.ServerInput;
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
}
