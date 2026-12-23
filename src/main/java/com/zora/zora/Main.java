package com.zora.zora;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import java.util.Base64;
import java.security.GeneralSecurityException;

public class Main {
    public static void main(String[] args)
            throws GeneralSecurityException {

        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256);

        SecretKey key = generator.generateKey();

        String encodedKey = Base64.getEncoder()
                .encodeToString(key.getEncoded());

        System.out.println(encodedKey);
    }
    
}
