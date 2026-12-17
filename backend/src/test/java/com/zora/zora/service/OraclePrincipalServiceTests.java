package com.zora.zora.service;

import com.zora.zora.model.OraclePrincipal.Action;
import com.zora.zora.model.OraclePrincipal.Kind;
import com.zora.zora.model.Server;
import com.zora.zora.common.error.ApiException;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OraclePrincipalServiceTests {
    @Test
    void generatesOnlyAllowedOracleCommands() {
        assertEquals("ALTER USER \"APP_USER\" ACCOUNT LOCK",
                OraclePrincipalService.command(Kind.USER, "APP_USER", Action.LOCK, null));
        assertEquals("ALTER USER \"APP_USER\" ACCOUNT UNLOCK",
                OraclePrincipalService.command(Kind.USER, "APP_USER", Action.UNLOCK, null));
        assertEquals("ALTER USER \"APP_USER\" IDENTIFIED BY \"LongPassword123!\"",
                OraclePrincipalService.command(Kind.USER, "APP_USER", Action.RESET_PASSWORD, "LongPassword123!"));
        assertEquals("GRANT CREATE TABLE TO \"APP_ROLE\"",
                OraclePrincipalService.command(Kind.ROLE, "APP_ROLE", Action.GRANT_PRIVILEGE, "CREATE TABLE"));
        assertEquals("REVOKE CREATE VIEW FROM \"APP_USER\"",
                OraclePrincipalService.command(Kind.USER, "APP_USER", Action.REVOKE_PRIVILEGE, "CREATE VIEW"));
    }

    @Test
    void rejectsSqlInjectionAndUnapprovedOperations() {
        assertThrows(IllegalArgumentException.class, () -> OraclePrincipalService.command(Kind.USER,
                "APP_USER; DROP USER SYS", Action.LOCK, null));
        assertThrows(IllegalArgumentException.class, () -> OraclePrincipalService.command(Kind.USER,
                "APP_USER", Action.RESET_PASSWORD, "LongPassword123\" ACCOUNT UNLOCK"));
        assertThrows(IllegalArgumentException.class, () -> OraclePrincipalService.command(Kind.USER,
                "APP_USER", Action.GRANT_PRIVILEGE, "CREATE ANY TABLE"));
        assertThrows(IllegalArgumentException.class, () -> OraclePrincipalService.command(Kind.ROLE,
                "APP_ROLE", Action.UNLOCK, null));
    }

    @Test
    void protectsMaintainedCommonInheritedAndCurrentAccounts() {
        assertTrue(OraclePrincipalService.editable("APP_USER", Kind.USER, "N", "NO", "NO", "ADMIN"));
        assertTrue(OraclePrincipalService.editable("APP_ROLE", Kind.ROLE, "N", "NO", "NO", "ADMIN"));
        assertFalse(OraclePrincipalService.editable("APP_USER", Kind.USER, "Y", "NO", "NO", "ADMIN"));
        assertFalse(OraclePrincipalService.editable("APP_USER", Kind.USER, "N", "YES", "NO", "ADMIN"));
        assertFalse(OraclePrincipalService.editable("APP_ROLE", Kind.ROLE, "N", "NO", "YES", "ADMIN"));
        assertFalse(OraclePrincipalService.editable("ADMIN", Kind.USER, "N", "NO", "NO", "admin"));
        assertFalse(OraclePrincipalService.editable("SYS", Kind.USER, "N", "NO", "NO", "ADMIN"));
        assertFalse(OraclePrincipalService.editable("DBA", Kind.ROLE, "N", "NO", "NO", "ADMIN"));
        assertFalse(OraclePrincipalService.editable("Quoted Name", Kind.USER, "N", "NO", "NO", "ADMIN"));
    }

    @Test
    void listsActualUsersRolesAndLocalGrantsAndUsesOwnerScopedConnection() throws SQLException {
        var f = new Fixture();
        var directory = f.service.list(f.owner, "server-1");
        assertEquals(2, directory.size());
        var user = directory.getFirst();
        assertEquals("APP_USER", user.name());
        assertEquals("OPEN", user.accountStatus());
        assertTrue(user.editable());
        assertEquals(List.of("APP_ROLE"), user.roles());
        assertEquals(List.of("CREATE TABLE", "CREATE VIEW"), user.privileges());
        assertEquals(List.of("CREATE TABLE"), user.revocablePrivileges());
        assertEquals(Kind.ROLE, directory.getLast().kind());
        verify(f.connections).requireConnection(f.owner, "server-1");
    }

    @Test
    void editUsesReenteredCredentialsAndRejectsInheritedGrantRevocation() throws SQLException {
        var f = new Fixture();
        assertThrows(IllegalArgumentException.class, () -> f.service.edit(f.owner, "server-1", Kind.USER,
                "APP_USER", Action.REVOKE_PRIVILEGE, "CREATE VIEW", "reentered"));
        verify(f.connections).openConnection(new OracleConnectionManager.RegisteredConnection(f.server, "ADMIN", "reentered"), 10);
        verify(f.writes, never()).execute(anyString());
    }

    @Test
    void executesLocalRolePrivilegeChangeAndDoesNotExposeDdlOnFailure() throws SQLException {
        var f = new Fixture();
        assertTrue(f.service.edit(f.owner, "server-1", Kind.ROLE, "APP_ROLE", Action.GRANT_PRIVILEGE,
                "CREATE VIEW", "reentered"));
        verify(f.writes).execute("GRANT CREATE VIEW TO \"APP_ROLE\"");
        var failed = new Fixture();
        when(failed.writes.execute(anyString())).thenThrow(new SQLException("DDL contained LongPassword123!", "42000", 1031));
        ApiException error = assertThrows(ApiException.class, () -> failed.service.edit(failed.owner, "server-1", Kind.USER,
                "APP_USER", Action.RESET_PASSWORD, "LongPassword123!", "reentered"));
        assertFalse(error.getMessage().contains("LongPassword123!"));
        assertTrue(error.getMessage().contains("1031"));
    }

    private static class Fixture {
        final UUID owner = UUID.randomUUID();
        final Server server = new Server("server-1", "dev", "localhost", 1521, "FREEPDB1", "ADMIN");
        final OracleConnectionManager connections = mock(OracleConnectionManager.class);
        final OraclePrincipalService service = new OraclePrincipalService(connections);
        final Statement writes = mock(Statement.class);

        Fixture() throws SQLException {
            var connection = mock(Connection.class);
            var reads = mock(Statement.class);
            var registered = new OracleConnectionManager.RegisteredConnection(server, "ADMIN", "stored");
            when(connections.requireConnection(owner, "server-1")).thenReturn(registered);
            when(connections.openConnection(any(OracleConnectionManager.RegisteredConnection.class), eq(10))).thenReturn(connection);
            when(connection.createStatement()).thenReturn(reads, writes);
            ResultSet grants = mock(ResultSet.class);
            when(grants.next()).thenReturn(true, true, false);
            when(grants.getString(1)).thenReturn("APP_USER", "APP_USER");
            when(grants.getString(2)).thenReturn("CREATE TABLE", "CREATE VIEW");
            when(grants.getString(3)).thenReturn("NO", "YES");
            when(grants.getString(4)).thenReturn("NO");
            when(grants.getString(5)).thenReturn("NO");
            when(reads.executeQuery(contains("DBA_SYS_PRIVS"))).thenReturn(grants);
            ResultSet memberships = mock(ResultSet.class);
            when(memberships.next()).thenReturn(true, false);
            when(memberships.getString(1)).thenReturn("APP_USER");
            when(memberships.getString(2)).thenReturn("APP_ROLE");
            when(reads.executeQuery(contains("DBA_ROLE_PRIVS"))).thenReturn(memberships);
            ResultSet users = principal("APP_USER", "OPEN");
            ResultSet roles = principal("APP_ROLE", null);
            when(reads.executeQuery(contains("DBA_USERS"))).thenReturn(users);
            when(reads.executeQuery(contains("DBA_ROLES"))).thenReturn(roles);
        }

        private ResultSet principal(String name, String status) throws SQLException {
            var rows = mock(ResultSet.class);
            when(rows.next()).thenReturn(true, false);
            when(rows.getString(1)).thenReturn(name);
            when(rows.getString(2)).thenReturn(status);
            when(rows.getString(3)).thenReturn("N");
            when(rows.getString(4)).thenReturn("NO");
            when(rows.getString(5)).thenReturn("NO");
            return rows;
        }
    }
}
