package com.zora.zora.infrastructure.ssh.key.utils;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.Key;

public interface SSHKeyUtils<T extends Key> {

    String encode(T key) throws IOException;

    T decode(String encodedKey) throws IOException, GeneralSecurityException;
}
