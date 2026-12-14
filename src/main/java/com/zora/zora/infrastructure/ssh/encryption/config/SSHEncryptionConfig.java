package com.zora.zora.infrastructure.ssh.encryption.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.zora.zora.infrastructure.ssh.encryption.provider.EncryptionKeyProvider;
import com.zora.zora.infrastructure.ssh.encryption.provider.EnvironmentKeyProvider;

@Configuration
public class SSHEncryptionConfig {
    @Bean
    public EncryptionKeyProvider encryptionKeyProvider() {
        return EnvironmentKeyProvider.getInstance();
    }
}
