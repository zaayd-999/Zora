package com.zora.zora.service;

import com.zora.zora.config.DatabaseRoleStartupCheck;
import com.zora.zora.dto.AuthPayload;
import com.zora.zora.dto.LoginInput;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "app.database.schema-check.enabled=false"
)
class AuthDatabaseMigrationIntegrationTests {

    private static final String USERNAME = "zaayd_kaiche";
    private static final String EMAIL = "zaaydkaiche@example.test";
    private static final String PASSWORD = "integration-test-password";

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private AuthService authService;

    @MockitoBean
    private JwtService jwtService;

    private UUID userId;

    @BeforeEach
    void createBaselineAndApplyAuthMigrations() throws Exception {
        createBaselineSchema();
        insertLegacyUser();
        insertRevokedSessions();

        IllegalStateException schemaError = assertThrows(
                IllegalStateException.class,
                () -> new DatabaseRoleStartupCheck(jdbcTemplate)
                        .run(new DefaultApplicationArguments())
        );
        assertEquals(
                DatabaseRoleStartupCheck.SCHEMA_BEHIND_MESSAGE
                        + ". Missing: users.role, email_verification_codes.purpose, "
                        + "user_sessions.device_label, user_sessions.ip_address",
                schemaError.getMessage()
        );

        executeMigration("db/migration/V2__auth_roles_and_recovery.sql");
        executeMigration("db/migration/V3__user_sessions.sql");
        executeMigration("db/migration/V5__session_ip_and_signup_defaults.sql");

        new DatabaseRoleStartupCheck(jdbcTemplate).run(new DefaultApplicationArguments());
        assertEquals(
                "admin",
                jdbcTemplate.queryForObject(
                        "SELECT role FROM users WHERE username = ?",
                        String.class,
                        USERNAME
                )
        );
        assertEquals(
                2,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM user_sessions WHERE revoked_at IS NOT NULL",
                        Integer.class
                )
        );
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM user_sessions WHERE refresh_token_hash = 'legacy-refresh-hash'",
                        Integer.class
                )
        );
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        """
                        SELECT COUNT(*) FROM information_schema.columns
                        WHERE table_schema = current_schema()
                          AND table_name = 'users'
                          AND column_name = 'refresh_token_hash'
                        """,
                        Integer.class
                )
        );
    }

    @Test
    void appliesMigrationsThenRunsLoginRefreshLogoutAndMeAgainstPostgres() {
        Claims refreshClaims = claims("refresh", userId);
        Claims accessClaims = claims("access", userId);
        when(jwtService.generateAccessToken(any())).thenReturn("access-token-1", "access-token-2");
        when(jwtService.generateRefreshToken(any())).thenReturn("refresh-token-1", "refresh-token-2");
        when(jwtService.parseToken("refresh-token-1")).thenReturn(refreshClaims);
        when(jwtService.parseToken("access-token-2")).thenReturn(accessClaims);

        AuthPayload login = authService.login(new LoginInput(USERNAME, PASSWORD));
        assertEquals("admin", login.user().role());
        assertEquals("refresh-token-1", login.refreshToken());

        AuthPayload refreshed = authService.refreshToken(login.refreshToken());
        assertEquals("admin", refreshed.user().role());
        assertEquals("refresh-token-2", refreshed.refreshToken());

        var me = authService.me(refreshed.accessToken());
        assertEquals(USERNAME, me.username());
        assertEquals("admin", me.role());

        assertTrue(authService.logout(refreshed.refreshToken()));
        assertFalse(authService.logout(refreshed.refreshToken()));
        assertEquals(
                3,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM user_sessions WHERE revoked_at IS NOT NULL",
                        Integer.class
                )
        );
    }

    private void createBaselineSchema() {
        jdbcTemplate.execute("""
                CREATE TABLE users (
                    id UUID PRIMARY KEY,
                    username VARCHAR(255) NOT NULL,
                    email VARCHAR(320) NOT NULL,
                    password_hash VARCHAR(255) NOT NULL,
                    refresh_token_hash VARCHAR(255),
                    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
                )
                """);
        jdbcTemplate.execute("CREATE UNIQUE INDEX users_username_key ON users (username)");
        jdbcTemplate.execute("CREATE UNIQUE INDEX users_email_key ON users (email)");
        jdbcTemplate.execute("""
                CREATE TABLE email_verification_codes (
                    id UUID PRIMARY KEY,
                    email VARCHAR(320) NOT NULL,
                    code_hash VARCHAR(100) NOT NULL,
                    issued_at TIMESTAMPTZ NOT NULL,
                    expires_at TIMESTAMPTZ NOT NULL,
                    used_at TIMESTAMPTZ,
                    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0)
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE user_sessions (
                    id UUID PRIMARY KEY,
                    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                    refresh_token_hash VARCHAR(255) NOT NULL UNIQUE,
                    issued_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                    expires_at TIMESTAMPTZ NOT NULL,
                    revoked_at TIMESTAMPTZ
                )
                """);
    }

    private void insertLegacyUser() {
        userId = UUID.randomUUID();
        String passwordHash = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder()
                .encode(PASSWORD);
        jdbcTemplate.update(
                """
                INSERT INTO users
                    (id, username, email, password_hash, refresh_token_hash, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                userId,
                USERNAME,
                EMAIL,
                passwordHash,
                "legacy-refresh-hash",
                OffsetDateTime.now().minusDays(1),
                OffsetDateTime.now().minusDays(1)
        );
    }

    private void insertRevokedSessions() {
        OffsetDateTime now = OffsetDateTime.now();
        for (int index = 1; index <= 2; index++) {
            jdbcTemplate.update(
                    """
                    INSERT INTO user_sessions
                        (id, user_id, refresh_token_hash, issued_at, expires_at, revoked_at)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    UUID.randomUUID(),
                    userId,
                    "revoked-session-hash-" + index,
                    now.minusDays(2),
                    now.plusDays(5),
                    now.minusDays(1)
            );
        }
    }

    private void executeMigration(String resourcePath) throws Exception {
        String sql;
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(resourcePath)) {
            if (input == null) {
                throw new IOException("Migration resource not found: " + resourcePath);
            }
            sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            statement.execute(sql);
            connection.commit();
        }
    }

    private Claims claims(String type, UUID subject) {
        Claims claims = mock(Claims.class);
        when(claims.get("type", String.class)).thenReturn(type);
        when(claims.getSubject()).thenReturn(subject.toString());
        return claims;
    }
}
