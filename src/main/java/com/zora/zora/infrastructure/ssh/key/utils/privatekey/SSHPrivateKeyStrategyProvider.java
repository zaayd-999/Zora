package com.zora.zora.infrastructure.ssh.key.utils.privatekey;

import com.zora.zora.common.provider.StrategyProvider;
import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;

public interface SSHPrivateKeyStrategyProvider extends StrategyProvider<SSHKeyAlgorithm, SSHPrivateKeyUtils> {}
