package com.zora.zora.infrastructure.ssh.encryption.strategy;

import com.zora.zora.common.provider.StrategyProvider;
import com.zora.zora.infrastructure.ssh.encryption.SSHKeyEncryption;
import com.zora.zora.infrastructure.ssh.encryption.enums.EncryptionAlgorithm;

public interface SSHKeyEncryptionStrategyProvider extends StrategyProvider<EncryptionAlgorithm, SSHKeyEncryption> {}
