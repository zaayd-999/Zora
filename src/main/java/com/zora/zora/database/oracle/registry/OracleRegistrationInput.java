package com.zora.zora.database.oracle.registry;
public record OracleRegistrationInput(String name,String host,Integer port,String serviceName,String oracleSid,String oracleHome,String username,String password,String sshServerId) {
 @Override public String toString(){return "OracleRegistrationInput[redacted]";}
}
