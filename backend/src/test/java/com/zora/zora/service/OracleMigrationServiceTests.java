package com.zora.zora.service;

import com.zora.zora.database.oracle.datapump.dto.SchemaRemap;
import com.zora.zora.database.oracle.datapump.enums.*;
import com.zora.zora.model.Server;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OracleMigrationServiceTests {
    private final UUID owner = UUID.randomUUID();
    private final OracleConnectionManager connections = mock(OracleConnectionManager.class);

    @Test
    void previewShowsExplicitDestinationAndRemapsWithoutConnecting() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var service = new OracleMigrationService(connections, factory.getValidator());
            var registered = new OracleConnectionManager.RegisteredConnection(new Server("target", "TEST", "db.test", 1521, "TESTPDB", "ADMIN"), "ADMIN", "secret");
            when(connections.requireConnection(owner, "target")).thenReturn(registered);
            var input = input(PumpMode.SCHEMA, false, List.of(), List.of(new SchemaRemap("APP", "APP_TEST")));
            var preview = service.preview(owner, input);
            assertTrue(preview.contains("TESTPDB"));
            assertTrue(preview.contains("APP_TEST"));
            assertFalse(preview.contains("secret"));
            verify(connections).requireConnection(owner, "target");
            verifyNoMoreInteractions(connections);
        }
    }

    @Test
    void physicalImportsRequireDistinctAbsoluteFilesAndConfirmation() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var service = new OracleMigrationService(connections, factory.getValidator());
            assertThrows(IllegalArgumentException.class, () -> service.start(owner, input(PumpMode.FULL, true, List.of("relative.dbf"), List.of()), true));
            assertThrows(IllegalArgumentException.class, () -> service.start(owner, input(PumpMode.TRANSPORTABLE, false, List.of("/data/a.dbf", "/data/a.dbf"), List.of()), true));
            var error = assertThrows(IllegalArgumentException.class, () -> service.start(owner, input(PumpMode.FULL, true, List.of("/data/a.dbf"), List.of()), false));
            assertTrue(error.getMessage().contains("confirm"));
            verifyNoInteractions(connections);
        }
    }

    @Test
    void clonePreviewProtectsPathsAndReservedTargets() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var service = new OracleMigrationService(connections, factory.getValidator());
            var sql = service.clonePreview(owner, new OracleMigrationService.CloneInput("root", "DEV", "TEST", "/data/dev/", "/data/test/", true));
            assertTrue(sql.contains("CREATE PLUGGABLE DATABASE TEST FROM DEV"));
            assertTrue(sql.contains("FILE_NAME_CONVERT"));
            assertTrue(sql.contains("OPEN READ WRITE"));
            assertThrows(IllegalArgumentException.class, () -> service.clonePreview(owner, new OracleMigrationService.CloneInput("root", "DEV", "DEV", null, null, false)));
            assertThrows(IllegalArgumentException.class, () -> service.clonePreview(owner, new OracleMigrationService.CloneInput("root", "DEV", "TEST", "/data/", "/data/test/", false)));
            assertThrows(IllegalArgumentException.class, () -> service.clonePreview(owner, new OracleMigrationService.CloneInput(null, "DEV", "TEST", null, null, false)));
        }
    }

    private static OracleMigrationService.Input input(PumpMode mode, boolean full, List<String> paths, List<SchemaRemap> remaps) {
        return new OracleMigrationService.Input("target", PumpOperation.IMPORT, mode, "IMPORT_TEST", "DATA_PUMP_DIR", List.of("backup.dmp"), "import.log",
                mode == PumpMode.SCHEMA ? List.of("APP") : List.of(), List.of(), List.of(), 1, PumpContent.ALL, PumpCompression.NONE,
                TableExistsAction.SKIP, remaps, List.of(), List.of(), full, paths, null);
    }
}
