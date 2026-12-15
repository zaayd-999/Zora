package com.zora.zora.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DatabaseRoleStartupCheckTests {

    private static final String EXPECTED_COLUMNS_QUERY = """
            SELECT relation.relname || '.' || attribute.attname
            FROM pg_catalog.pg_attribute AS attribute
            JOIN pg_catalog.pg_class AS relation
              ON relation.oid = attribute.attrelid
            JOIN pg_catalog.pg_namespace AS namespace_info
              ON namespace_info.oid = relation.relnamespace
            WHERE namespace_info.nspname = current_schema()
              AND relation.relkind IN ('r', 'p')
              AND attribute.attnum > 0
              AND NOT attribute.attisdropped
              AND (relation.relname, attribute.attname) IN (
                ('users', 'role'),
                ('email_verification_codes', 'purpose'),
                ('user_sessions', 'id'),
                ('user_sessions', 'user_id'),
                ('user_sessions', 'refresh_token_hash'),
                ('user_sessions', 'issued_at'),
                ('user_sessions', 'expires_at'),
                ('user_sessions', 'revoked_at'),
                ('user_sessions', 'device_label'),
                ('user_sessions', 'ip_address')
              )
            """;

    @Test
    void reportsTheMigrationStepsWhenExpectedColumnsAreMissing() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Long.class)).thenReturn(1L);
        when(jdbcTemplate.queryForList(eq(EXPECTED_COLUMNS_QUERY), eq(String.class)))
                .thenReturn(List.of("users.role"));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> new DatabaseRoleStartupCheck(jdbcTemplate).run(new DefaultApplicationArguments())
        );

        assertEquals(
                DatabaseRoleStartupCheck.SCHEMA_BEHIND_MESSAGE
                        + ". Missing: email_verification_codes.purpose, user_sessions.id, user_sessions.user_id, "
                        + "user_sessions.refresh_token_hash, user_sessions.issued_at, user_sessions.expires_at, "
                        + "user_sessions.revoked_at, user_sessions.device_label, user_sessions.ip_address",
                exception.getMessage()
        );
    }

    @Test
    void passesWhenTheDatabaseRoleCanReadUsersAndAllExpectedColumnsExist() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Long.class)).thenReturn(1L);
        when(jdbcTemplate.queryForList(eq(EXPECTED_COLUMNS_QUERY), eq(String.class)))
                .thenReturn(List.of(
                        "users.role",
                        "email_verification_codes.purpose",
                        "user_sessions.id",
                        "user_sessions.user_id",
                        "user_sessions.refresh_token_hash",
                        "user_sessions.issued_at",
                        "user_sessions.expires_at",
                        "user_sessions.revoked_at",
                        "user_sessions.device_label",
                        "user_sessions.ip_address"
                ));

        assertDoesNotThrow(
                () -> new DatabaseRoleStartupCheck(jdbcTemplate).run(new DefaultApplicationArguments())
        );
    }
}
