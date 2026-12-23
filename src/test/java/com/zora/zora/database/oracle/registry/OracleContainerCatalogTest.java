package com.zora.zora.database.oracle.registry;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OracleContainerCatalogTest {
    private final Connection connection = mock(Connection.class);
    private final Statement statement = mock(Statement.class);

    @BeforeEach
    void setup() throws SQLException {
        when(connection.createStatement()).thenReturn(statement);
        var current = mock(ResultSet.class);
        when(statement.executeQuery(contains("SYS_CONTEXT"))).thenReturn(current);
        when(current.next()).thenReturn(true);
        when(current.getString(1)).thenReturn("APP");
    }

    @Test
    void preservesOpenModesAndDoesNotDuplicateCurrentContainer() throws SQLException {
        var rows = mock(ResultSet.class);
        when(statement.executeQuery(contains("v$containers"))).thenReturn(rows);
        when(rows.next()).thenReturn(true, true, false);
        when(rows.getString(1)).thenReturn("APP", "ARCHIVE");
        when(rows.getString(2)).thenReturn("READ WRITE", "MOUNTED");
        var catalog = OracleContainerCatalog.read(connection);
        assertEquals(2, catalog.containers().size());
        assertEquals("READ WRITE", catalog.containers().get(0).openMode());
        assertEquals("MOUNTED", catalog.containers().get(1).openMode());
    }

    @Test
    void limitedAccountCanStillSelectItsCurrentContainer() throws SQLException {
        when(statement.executeQuery(contains("v$containers"))).thenThrow(new SQLException("Denied", "", 942));
        var catalog = OracleContainerCatalog.read(connection);
        assertEquals("APP", catalog.current());
        assertEquals(new OracleContainerCatalog.Option("APP", "CONNECTED"), catalog.containers().get(0));
    }

    @Test
    void connectionErrorsAreNotTreatedAsPermissionErrors() throws SQLException {
        when(statement.executeQuery(contains("v$containers"))).thenThrow(new SQLException("Disconnected", "", 3113));
        assertThrows(SQLException.class, () -> OracleContainerCatalog.read(connection));
    }
}
