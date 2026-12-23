package com.zora.zora.database.oracle.registry;

import com.zora.zora.config.EnvLoader;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class OraclePasswordCipherTest {
    @Test
    void usesResourceKeyWhenSpringPropertyIsBlank() throws Exception {
        String configured = EnvLoader.getInstance().getOrDefault("ZORA_ORACLE_MASTER_KEY_V1", "");
        assumeFalse(configured.isBlank());
        UUID user = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        String ciphertext = new OraclePasswordCipher("").encrypt(user, id, "test-password");
        OracleServer profile = new OracleServer(id, user, null, "test", "localhost", 1521,
                "demo", "demo", "/opt/oracle", "demo", ciphertext, 1, "PENDING_SETUP", null, null, null);
        assertEquals("test-password", new OraclePasswordCipher(configured).decrypt(profile));
    }
}
