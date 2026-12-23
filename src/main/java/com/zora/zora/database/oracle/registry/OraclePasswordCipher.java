package com.zora.zora.database.oracle.registry;
import java.util.*;
import com.zora.zora.common.error.ApiException;
import com.zora.zora.config.EnvLoader;
import org.springframework.graphql.execution.ErrorType;
import java.nio.charset.StandardCharsets;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
@Component public class OraclePasswordCipher {
 private final SecretKey key; private final SecureRandom random=new SecureRandom();
 public OraclePasswordCipher(@Value("${ZORA_ORACLE_MASTER_KEY_V1:}") String encoded){
  if (encoded.isBlank()) {
   encoded = EnvLoader.getInstance().getOrDefault("ZORA_ORACLE_MASTER_KEY_V1", "");
  }
  if (encoded.isBlank()) { key = null; return; }
  byte[] b=Base64.getDecoder().decode(encoded); if(b.length!=32)throw new IllegalArgumentException("Oracle key must be 32 bytes"); key=new SecretKeySpec(b,"AES"); Arrays.fill(b,(byte)0);}
 private Cipher cipher(int mode,UUID user,UUID id,byte[] nonce)throws GeneralSecurityException {
  if (key == null) throw new ApiException("Configure ZORA_ORACLE_MASTER_KEY_V1 on the backend to register or verify servers.", "ORACLE_KEY_MISSING", ErrorType.INTERNAL_ERROR);
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(mode,key,new GCMParameterSpec(128,nonce));c.updateAAD(("oracle-password:v1:"+user+":"+id).getBytes(StandardCharsets.UTF_8));return c;}
 public String encrypt(UUID user,UUID id,String password)throws GeneralSecurityException {byte[] n=new byte[12];random.nextBytes(n);byte[] b=cipher(Cipher.ENCRYPT_MODE,user,id,n).doFinal(password.getBytes(StandardCharsets.UTF_8));byte[] out=Arrays.copyOf(n,n.length+b.length);System.arraycopy(b,0,out,12,b.length);return Base64.getEncoder().encodeToString(out);}
 public String decrypt(OracleServer s)throws GeneralSecurityException {if(!Integer.valueOf(1).equals(s.encryptionKeyVersion()))throw new GeneralSecurityException("Unsupported key version");byte[] b=Base64.getDecoder().decode(s.passwordEncrypted());if(b.length<28)throw new GeneralSecurityException("Invalid ciphertext");return new String(cipher(Cipher.DECRYPT_MODE,s.userId(),s.id(),Arrays.copyOf(b,12)).doFinal(Arrays.copyOfRange(b,12,b.length)),StandardCharsets.UTF_8);}
}
