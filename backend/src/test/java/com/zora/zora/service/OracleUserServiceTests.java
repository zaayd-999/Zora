package com.zora.zora.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OracleUserServiceTests {

    private final UUID owner = UUID.randomUUID();
    private final OracleConnectionManager connections = mock(OracleConnectionManager.class);
    private final OracleUserService service = new OracleUserService(connections);

    @Test
    void rejectsPrivilegesOutsideTheAllowlist() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.createUser(
                        owner,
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
        when(connections.requireConnection(owner, "missing-server"))
                .thenThrow(new IllegalArgumentException("Server not found"));
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.createUser(
                        owner,
                        "missing-server",
                        "APP_USER",
                        "SecurePassword123!",
                        "admin-password",
                        List.of("CREATE TABLE", "create view", "CREATE SEQUENCE")
                )
        );

        assertEquals(
                "Server not found",
                exception.getMessage()
        );
    }
}
