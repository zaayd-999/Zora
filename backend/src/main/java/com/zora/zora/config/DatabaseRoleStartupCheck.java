package com.zora.zora.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@ConditionalOnProperty(
        name = "app.database.schema-check.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class DatabaseRoleStartupCheck implements ApplicationRunner {

    public static final String SCHEMA_BEHIND_MESSAGE =
            "Database schema is behind the code: apply migrations through V7 (see docs/apply-migrations.md)";

    private static final List<String> EXPECTED_COLUMNS = List.of(
            "users.role",
            "email_verification_codes.purpose",
            "user_sessions.id",
            "user_sessions.user_id",
            "user_sessions.refresh_token_hash",
            "user_sessions.issued_at",
            "user_sessions.expires_at",
            "user_sessions.revoked_at",
            "user_sessions.device_label",
            "user_sessions.ip_address",
            "user_sessions.device_id",
            "devices.id",
            "user_verification_codes.id"
    );

    private final JdbcTemplate jdbcTemplate;

    public DatabaseRoleStartupCheck(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Long.class);
        } catch (DataAccessException exception) {
            throw new IllegalStateException(
                    "Database startup check failed: the configured DB role cannot read the users table.",
                    exception
            );
        }

        List<String> existingColumns;
        try {
            existingColumns = jdbcTemplate.queryForList(
                    """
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
                        ('user_sessions', 'ip_address'),
                        ('user_sessions', 'device_id'),
                        ('devices', 'id'),
                        ('user_verification_codes', 'id')
                      )
                    """,
                    String.class
            );
        } catch (DataAccessException exception) {
            throw new IllegalStateException("Database schema startup check failed.", exception);
        }

        Set<String> existingColumnSet = new HashSet<>(existingColumns);
        List<String> missingColumns = EXPECTED_COLUMNS.stream()
                .filter(column -> !existingColumnSet.contains(column))
                .toList();
        if (!missingColumns.isEmpty()) {
            throw new IllegalStateException(SCHEMA_BEHIND_MESSAGE + ". Missing: " + String.join(", ", missingColumns));
        }
    }
}
