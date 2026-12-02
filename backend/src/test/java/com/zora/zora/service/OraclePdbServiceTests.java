package com.zora.zora.service;

import com.zora.zora.dto.PdbActionInput;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OraclePdbServiceTests {

    @Mock
    private OracleConnectionManager connectionManager;

    private OraclePdbService service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        service = new OraclePdbService(connectionManager);
    }

    @Test
    void previewsCreateSqlWithoutExposingThePassword() {
        var preview = service.getSqlPreview(
                "CREATE",
                new PdbActionInput("APP_PDB", null, null, "APP_ADMIN", null, 2L * 1024 * 1024 * 1024, true)
        );

        assertTrue(preview.sql().contains("CREATE PLUGGABLE DATABASE APP_PDB"));
        assertTrue(preview.sql().contains("ADMIN USER APP_ADMIN"));
        assertTrue(preview.sql().contains("IDENTIFIED BY \"<password>\""));
        assertTrue(preview.sql().contains("STORAGE (MAXSIZE 2048M)"));
        assertTrue(preview.sql().contains("ALTER PLUGGABLE DATABASE APP_PDB OPEN READ WRITE"));
    }

    @Test
    void rejectsUnsafePdbNamesInSqlPreview() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.getSqlPreview(
                        "DROP",
                        new PdbActionInput("APP; DROP USER ADMIN", null, null, null, null, null, null)
                )
        );

        assertTrue(exception.getMessage().contains("PDB name must start with a letter"));
    }

    @Test
    void generatesImmediateCloseSql() {
        var preview = service.getSqlPreview(
                "CLOSE",
                new PdbActionInput("APP_PDB", null, true, null, null, null, null)
        );

        assertEquals("ALTER PLUGGABLE DATABASE APP_PDB CLOSE IMMEDIATE", preview.sql());
    }
}
