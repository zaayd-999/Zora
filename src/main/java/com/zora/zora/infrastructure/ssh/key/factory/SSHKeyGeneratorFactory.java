package com.zora.zora.infrastructure.ssh.key.factory;

import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.GeneralSecurityException;

public interface SSHKeyGeneratorFactory {
    KeyPairGenerator create() throws GeneralSecurityException;
}
