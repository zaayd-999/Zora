package com.zora.zora.infrastructure.ssh.key.factory;

import com.zora.zora.common.provider.FactoryProvider;
import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;

public interface SSHKeyFactoryProvider extends FactoryProvider<SSHKeyAlgorithm, SSHKeyGeneratorFactory> {}
