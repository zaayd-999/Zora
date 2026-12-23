
package com.zora.zora.persistence.config;

import com.zora.zora.config.EnvLoader;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import com.zora.zora.auth.persistence.DeviceKindReadConverter;
import com.zora.zora.auth.persistence.DeviceKindWriteConverter;
import com.zora.zora.auth.persistence.VerificationCodeTypeReadConverter;
import com.zora.zora.auth.persistence.VerificationCodeTypeWriteConverter;
import com.zora.zora.infrastructure.ssh.persistence.SSHKeyAlgorithmReadConverter;
import com.zora.zora.infrastructure.ssh.persistence.SSHKeyAlgorithmWriteConverter;
import com.zora.zora.infrastructure.ssh.persistence.SSHServerStatusReadConverter;
import com.zora.zora.infrastructure.ssh.persistence.SSHServerStatusWriteConverter;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jdbc.repository.config.AbstractJdbcConfiguration;

import java.util.List;
import javax.sql.DataSource;

@Configuration
public class DataSourceConfig extends AbstractJdbcConfiguration {

    @Bean
    public DataSource dataSource() {
        EnvLoader env = EnvLoader.getInstance();

        String url = "jdbc:postgresql://" + env.get("SUPABASE_HOST")
                + ":" + env.get("SUPABASE_PORT")
                + "/" + env.get("SUPABASE_DATABASE")
                + "?sslmode=require";

        HikariConfig config = new HikariConfig();
        config.setDriverClassName("org.postgresql.Driver");
        config.setJdbcUrl(url);
        config.setUsername(env.get("SUPABASE_USERNAME"));
        config.setPassword(env.get("SUPABASE_PASSWORD"));
        config.setMaximumPoolSize(5);

        return new HikariDataSource(config);
    }

    @Override
    protected List<?> userConverters() {
        return List.of(
                new DeviceKindReadConverter(),
                new DeviceKindWriteConverter(),
                new VerificationCodeTypeReadConverter(),
                new VerificationCodeTypeWriteConverter(),
                new SSHServerStatusReadConverter(),
                new SSHServerStatusWriteConverter(),
                new SSHKeyAlgorithmReadConverter(),
                new SSHKeyAlgorithmWriteConverter()
        );
    }
}
