package com.zora.zora.service;

import org.junit.jupiter.api.Test;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.SchemaGenerator;
import graphql.schema.idl.RuntimeWiring;
import java.nio.file.Path;
import java.sql.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OracleContainerContextTests {
    private static final String CURRENT = "SELECT SYS_CONTEXT('USERENV', 'CON_NAME') FROM DUAL";
    private static final String PDB = "SELECT OPEN_MODE FROM V$PDBS WHERE NAME = ?";

    @Test
    void rootSessionSwitchesToVisibleOpenPdbAndVerifiesContainer() throws SQLException {
        var f = new Fixture("CDB$ROOT", "DEV", "READ WRITE");
        OracleConnectionManager.selectContainer(f.connection, "DEV");
        verify(f.check).setString(1, "DEV");
        verify(f.statement).execute("ALTER SESSION SET CONTAINER = \"DEV\"");
        verify(f.statement, times(2)).executeQuery(CURRENT);
    }

    @Test
    void failsWhenOracleDidNotSwitch() throws SQLException {
        var f = new Fixture("CDB$ROOT", "CDB$ROOT", "READ WRITE");
        assertThrows(SQLException.class, () -> OracleConnectionManager.selectContainer(f.connection, "DEV"));
    }

    @Test
    void rejectsClosedPdbAndSiblingSwitchFromDirectPdb() throws SQLException {
        var closed = new Fixture("CDB$ROOT", "CDB$ROOT", "MOUNTED");
        assertThrows(IllegalArgumentException.class, () -> OracleConnectionManager.selectContainer(closed.connection, "DEV"));
        verify(closed.statement, never()).execute(anyString());
        var direct = new Fixture("DEV", "DEV", "READ WRITE");
        OracleConnectionManager.selectContainer(direct.connection, "DEV");
        assertThrows(IllegalArgumentException.class, () -> OracleConnectionManager.selectContainer(direct.connection, "TEST"));
        verify(direct.statement, never()).execute(anyString());
    }

    @Test
    void rejectsSeedAndInvalidSqlIdentifierBeforeAccessingDatabase() throws SQLException {
        Connection connection = mock(Connection.class);
        assertThrows(IllegalArgumentException.class, () -> OracleConnectionManager.selectContainer(connection, "PDB$SEED"));
        assertThrows(IllegalArgumentException.class, () -> OracleConnectionManager.selectContainer(connection, "DEV\"; DROP USER APP"));
        verifyNoInteractions(connection);
    }

    @Test
    void graphQlSchemaExposesContainerDiscoveryAndScopedOperations() {
        var parser = new SchemaParser();
        var root = Path.of("src/main/resources/graphql");
        var types = parser.parse(root.resolve("schema.graphqls").toFile());
        for (String name : new String[]{"auth.graphqls", "migration.graphqls", "container.graphqls"})
            types.merge(parser.parse(root.resolve(name).toFile()));
        var schema = new SchemaGenerator().makeExecutableSchema(types, RuntimeWiring.newRuntimeWiring().build());
        assertNotNull(schema.getQueryType().getFieldDefinition("oracleContainers"));
        assertNotNull(schema.getQueryType().getFieldDefinition("migrationInventory").getArgument("container"));
        assertNotNull(schema.getMutationType().getFieldDefinition("openPdb").getArgument("serverId"));
    }

    private static class Fixture {
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        PreparedStatement check = mock(PreparedStatement.class);
        Fixture(String first, String second, String openMode) throws SQLException {
            var before = row(first);
            var after = row(second);
            when(connection.createStatement()).thenReturn(statement);
            when(statement.executeQuery(CURRENT)).thenReturn(before, after, after);
            when(connection.prepareStatement(PDB)).thenReturn(check);
            var status = row(openMode);
            when(check.executeQuery()).thenReturn(status);
        }
        private ResultSet row(String value) throws SQLException {
            var rows = mock(ResultSet.class);
            when(rows.next()).thenReturn(true);
            when(rows.getString(1)).thenReturn(value);
            return rows;
        }
    }
}
