package com.zora.zora.infrastructure.ssh.encryption.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import com.zora.zora.infrastructure.ssh.encryption.provider.EncryptionKeyProvider;
import com.zora.zora.infrastructure.ssh.encryption.provider.EnvironmentKeyProvider;

@Configuration
@ConditionalOnProperty(name = "zora.ssh.encryption.enabled", havingValue = "true")
public class SSHEncryptionConfig {
    @Bean
    public EncryptionKeyProvider encryptionKeyProvider() {
        return EnvironmentKeyProvider.getInstance();
    }
}
