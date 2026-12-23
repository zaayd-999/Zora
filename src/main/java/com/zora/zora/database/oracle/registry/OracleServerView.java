package com.zora.zora.database.oracle.registry;
public record OracleServerView(String id,String sshServerId,String name,String host,int port,String serviceName,String oracleSid,String oracleHome,String username,String status,String createdAt,String verifiedAt) {
 public static OracleServerView from(OracleServer s){return new OracleServerView(s.id().toString(),s.sshServerId()==null?null:s.sshServerId().toString(),s.name(),s.host(),s.port(),s.serviceName(),s.oracleSid(),s.oracleHome(),s.username(),s.status(),s.createdAt().toString(),s.verifiedAt()==null?null:s.verifiedAt().toString());}
}
