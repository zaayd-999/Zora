package com.zora.zora.infrastructure.ssh.key.utils.publickey;

import com.zora.zora.common.provider.StrategyProvider;
import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;

public interface SSHPublicKeyStrategyProvider extends StrategyProvider<SSHKeyAlgorithm, SSHPublicKeyUtils> {}
