package com.zora.zora.support;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

/**
 * Creates an isolated PostgreSQL database for integration tests and applies the
 * production migrations in the same order as the live database.
 *
 * <p>Resolution order:</p>
 * <ol>
 *   <li>{@code TEST_POSTGRES_URL} (or {@code -Dtest.postgres.url}) points at a
 *       maintenance database such as {@code .../postgres};</li>
 *   <li>the disposable local PostgreSQL used during diagnosis on
 *       {@code 127.0.0.1:55432};</li>
 *   <li>Testcontainers, when Docker is available.</li>
 * </ol>
 *
 * <p>Each test JVM gets a fresh database, so tests never touch the live
 * database and never depend on rows left by another test run.</p>
 */
public final class PostgresTestDatabase {

    public static final UUID SEED_USER_ID =
            UUID.fromString("11111111-1111-4111-8111-111111111111");
    public static final String SEED_USERNAME = "zaayd_kaiche";
    public static final String SEED_EMAIL = "zaayd_kaiche@example.test";
    public static final String SEED_PASSWORD = "DiagPass123!";
    public static final String SEED_PASSWORD_HASH =
            new BCryptPasswordEncoder().encode(SEED_PASSWORD);

    private static final String DEFAULT_LOCAL_URL =
            "jdbc:postgresql://127.0.0.1:55432/postgres";
    private static final String MIGRATION_ROOT = "db/migration/";

    private static boolean initialized;
    private static PostgresTestDatabase instance;

    private final String jdbcUrl;
    private final String maintenanceUrl;
    private final String username;
    private final String password;
    private final String databaseName;
    private final PostgreSQLContainer<?> container;

    private PostgresTestDatabase(
            String jdbcUrl,
            String maintenanceUrl,
            String username,
            String password,
            String databaseName,
            PostgreSQLContainer<?> container
    ) {
        this.jdbcUrl = jdbcUrl;
        this.maintenanceUrl = maintenanceUrl;
        this.username = username;
        this.password = password;
        this.databaseName = databaseName;
        this.container = container;
    }

    /**
     * Used by {@code @EnabledIf}; returns false (and therefore skips the test
     * class) when neither Docker nor an external PostgreSQL is reachable.
     */
    public static synchronized boolean isAvailable() {
        if (!initialized) {
            initialized = true;
            try {
                instance = create();
            } catch (RuntimeException exception) {
                System.err.println("[PostgresTestDatabase] PostgreSQL is unavailable: "
                        + exception.getMessage());
                instance = null;
            }
        }
        return instance != null;
    }

    public static synchronized PostgresTestDatabase get() {
        if (!isAvailable()) {
            throw new IllegalStateException(
                    "No PostgreSQL available for integration tests. Start Docker or set "
                            + "TEST_POSTGRES_URL to a maintenance database.");
        }
        return instance;
    }

    public String jdbcUrl() {
        return jdbcUrl;
    }

    public String username() {
        return username;
    }

    public String password() {
        return password;
    }

    private static PostgresTestDatabase create() {
        String explicitUrl = firstNonBlank(
                System.getenv("TEST_POSTGRES_URL"),
                System.getProperty("test.postgres.url")
        );
        String explicitUser = firstNonBlank(
                System.getenv("TEST_POSTGRES_USERNAME"),
                System.getProperty("test.postgres.username"),
                "postgres"
        );
        String explicitPassword = firstNonBlank(
                System.getenv("TEST_POSTGRES_PASSWORD"),
                System.getProperty("test.postgres.password"),
                ""
        );

        if (explicitUrl != null) {
            return createFrom(explicitUrl, explicitUser, explicitPassword, null);
        }

        DriverManager.setLoginTimeout(2);
        try (Connection ignored = DriverManager.getConnection(DEFAULT_LOCAL_URL, "postgres", "")) {
            return createFrom(DEFAULT_LOCAL_URL, "postgres", "", null);
        } catch (SQLException ignored) {
            // Fall through to Docker.
        }

        if (DockerClientFactory.instance().isDockerAvailable()) {
            PostgreSQLContainer<?> container = new PostgreSQLContainer<>("postgres:16-alpine");
            container.start();
            return createFrom(
                    container.getJdbcUrl(),
                    container.getUsername(),
                    container.getPassword(),
                    container
            );
        }

        throw new IllegalStateException(
                "Docker is not running and the disposable PostgreSQL is not reachable"
        );
    }

    private static PostgresTestDatabase createFrom(
            String maintenanceUrl,
            String username,
            String password,
            PostgreSQLContainer<?> container
    ) {
        String databaseName = "oranexus_it_"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 20);

        try (Connection connection = DriverManager.getConnection(maintenanceUrl, username, password);
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE \"" + databaseName + "\"");
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not create the test database", exception);
        }

        PostgresTestDatabase database = new PostgresTestDatabase(
                withDatabase(maintenanceUrl, databaseName),
                maintenanceUrl,
                username,
                password,
                databaseName,
                container
        );

        try {
            database.migrate();
        } catch (RuntimeException exception) {
            database.dropQuietly();
            throw exception;
        }

        Runtime.getRuntime().addShutdownHook(
                new Thread(database::dropQuietly, "drop-" + databaseName)
        );
        return database;
    }

    private void migrate() {
        apply("V1__baseline_existing_schema.sql");
        seedLegacyUser();
        apply("V2__auth_roles_and_recovery.sql");
        apply("V3__user_sessions.sql");
        apply("V4__persist_servers.sql");
        applyIfPresent("V5__session_ip_and_signup_defaults.sql");
        apply("V6__align_server_registrations.sql");
        apply("V7__friend_auth_devices_and_recovery.sql");
        apply("V8__oracle_server_ssh.sql");
    }

    private void seedLegacyUser() {
        try (Connection connection = DriverManager.getConnection(jdbcUrl, username, password);
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO users
                         (id, username, email, password_hash, created_at, updated_at)
                     VALUES (?, ?, ?, ?, now(), now())
                     """)) {
            statement.setObject(1, SEED_USER_ID);
            statement.setString(2, SEED_USERNAME);
            statement.setString(3, SEED_EMAIL);
            statement.setString(4, SEED_PASSWORD_HASH);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not seed the legacy user", exception);
        }
    }

    private void applyIfPresent(String migration) {
        if (resource(MIGRATION_ROOT + migration) != null) {
            apply(migration);
        }
    }

    private void apply(String migration) {
        String sql = read(MIGRATION_ROOT + migration);
        try (Connection connection = DriverManager.getConnection(jdbcUrl, username, password);
             Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            try {
                statement.execute(sql);
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not apply migration " + migration, exception);
        }
    }

    private String read(String resource) {
        try (InputStream input = resource(resource)) {
            if (input == null) {
                throw new IllegalStateException("Missing test resource: " + resource);
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read test resource: " + resource, exception);
        }
    }

    private InputStream resource(String resource) {
        return Thread.currentThread().getContextClassLoader().getResourceAsStream(resource);
    }

    private void dropQuietly() {
        if (container != null) {
            try {
                container.stop();
            } catch (RuntimeException ignored) {
                // Best effort only.
            }
            return;
        }
        try (Connection connection = DriverManager.getConnection(maintenanceUrl, username, password);
             Statement statement = connection.createStatement()) {
            statement.execute(
                    "DROP DATABASE IF EXISTS \"" + databaseName + "\" WITH (FORCE)"
            );
        } catch (SQLException ignored) {
            // Best effort only; the disposable server can be cleaned up manually.
        }
    }

    private static String withDatabase(String jdbcUrl, String databaseName) {
        String prefix = "jdbc:postgresql://";
        int authorityStart = prefix.length();
        int slash = jdbcUrl.indexOf('/', authorityStart);
        if (slash < 0) {
            return jdbcUrl + "/" + databaseName;
        }
        int query = jdbcUrl.indexOf('?', slash);
        String suffix = query >= 0 ? jdbcUrl.substring(query) : "";
        return jdbcUrl.substring(0, slash + 1) + databaseName + suffix;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
