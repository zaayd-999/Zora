package com.zora.zora.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;

@Configuration
public class DataSourceConfig {

    @Bean
    public DataSource dataSource(Environment environment) {
        String url = environment.getProperty("spring.datasource.url");
        String username = environment.getProperty("spring.datasource.username");
        String password = environment.getProperty("spring.datasource.password");
        if (url == null || url.isBlank()) {
            EnvLoader env = EnvLoader.getInstance();
            url = "jdbc:postgresql://" + env.get("SUPABASE_HOST")
                    + ":" + env.get("SUPABASE_PORT")
                    + "/" + env.get("SUPABASE_DATABASE")
                    + "?sslmode=require";
            username = env.get("SUPABASE_USERNAME");
            password = env.get("SUPABASE_PASSWORD");
        }

        HikariConfig config = new HikariConfig();
        config.setDriverClassName("org.postgresql.Driver");
        config.setJdbcUrl(url);
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(5);

        return new HikariDataSource(config);
    }
}