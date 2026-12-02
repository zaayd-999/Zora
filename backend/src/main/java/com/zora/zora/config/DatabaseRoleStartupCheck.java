package com.zora.zora.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class DatabaseRoleStartupCheck implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    public DatabaseRoleStartupCheck(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.queryForObject(
                    "select 1 from users limit 1",
                    Integer.class
            );
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Database startup check failed: the configured DB role cannot read the users table.",
                    exception
            );
        }
    }
}
