package com.zora.zora.database.oracle.registry;
import java.util.UUID;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;
@Table("servers_oracle")
public record OracleServer(@Id UUID id, UUID userId, UUID sshServerId, String name, String host, int port,
        String serviceName, String oracleSid, String oracleHome, String username, String passwordEncrypted,
        Integer encryptionKeyVersion, String status, Instant createdAt, Instant updatedAt, Instant verifiedAt) {
 @Override public String toString(){return "OracleServer[id="+id+", status="+status+"]";}
}
