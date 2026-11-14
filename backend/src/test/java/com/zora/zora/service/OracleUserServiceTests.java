package com.zora.zora.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OracleUserServiceTests {

    private final OracleUserService service = new OracleUserService();

    @Test
    void rejectsPrivilegesOutsideTheAllowlist() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.createUser(
                        "missing-server",
                        "APP_USER",
                        "SecurePassword123!",
                        "admin-password",
                        List.of("CREATE ANY TABLE")
                )
        );

        assertEquals("Unsupported Oracle privilege: CREATE ANY TABLE", exception.getMessage());
    }

    @Test
    void acceptsAllowedPrivilegesBeforeLookingUpTheConnection() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.createUser(
                        "missing-server",
                        "APP_USER",
                        "SecurePassword123!",
                        "admin-password",
                        List.of("CREATE TABLE", "create view", "CREATE SEQUENCE")
                )
        );

        assertEquals(
                "Oracle server connection was not found. Add the server again to reconnect.",
                exception.getMessage()
        );
    }
}
