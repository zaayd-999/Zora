package com.zora.zora.config;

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
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.jdbc.core.dialect.JdbcDialect;

import java.util.List;

@Configuration
public class JdbcEnumConversionsConfig {
    @Bean
    public JdbcCustomConversions jdbcEnumConversions(JdbcDialect dialect) {
        return JdbcCustomConversions.of(dialect, List.of(
                new DeviceKindReadConverter(),
                new DeviceKindWriteConverter(),
                new VerificationCodeTypeReadConverter(),
                new VerificationCodeTypeWriteConverter(),
                new SSHKeyAlgorithmReadConverter(),
                new SSHKeyAlgorithmWriteConverter(),
                new SSHServerStatusReadConverter(),
                new SSHServerStatusWriteConverter()
        ));
    }
}
