package com.zora.zora.database.oracle.connection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class OracleDatabaseServiceTest {

    private OracleDatabaseService databaseService;

    @BeforeEach
    void setUp() {
        databaseService = new OracleDatabaseService(
                "192.168.1.3",
                1521,
                "pdb_test",
                "ZORA_TEST",
                System.getenv("ORACLE_TEST_PASSWORD")
        );
    }

    @AfterEach
    void tearDown() throws SQLException {
        databaseService.disconnect();
    }

    @Test
    void shouldConnectSuccessfully() {
        assertDoesNotThrow(() -> databaseService.connect());
    }

    @Test
    void shouldExecuteConnectionCallback() throws SQLException {
        databaseService.connect();

        String username = databaseService.withConnection(connection -> {
            try (var statement = connection.prepareStatement(
                    "SELECT USER FROM DUAL");
                 var result = statement.executeQuery()) {

                result.next();
                return result.getString(1);
            }
        });

        assertEquals("ZORA_TEST", username);
    }
}