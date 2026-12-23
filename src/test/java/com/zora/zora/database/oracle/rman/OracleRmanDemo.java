package com.zora.zora.database.oracle.rman;
import com.zora.zora.database.oracle.rman.service.OracleRmanService;
import com.zora.zora.database.oracle.rman.command.RmanCommandBuilder;
import com.zora.zora.database.oracle.rman.dto.BackupRequest;
import com.zora.zora.database.oracle.rman.enums.BackupType;
import java.util.UUID;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
class OracleRmanDemo {
 @Autowired OracleRmanService service;
 @Test void listBackups() throws Exception {
  var result=service.listBackups(UUID.fromString(System.getenv("ZORA_TEST_USER_ID")),UUID.fromString(System.getenv("ZORA_TEST_SERVER_ID")));
  assertTrue(result.isSuccessful(),result.stdout()+result.stderr());
  assertTrue(result.stdout().contains("connected to target database:"));
 }
 @Test void buildFullBackup() { assertEquals("BACKUP DATABASE;",RmanCommandBuilder.backup(new BackupRequest(BackupType.FULL,List.of(),null,false,false))); }
 @Test void rejectInjection() { assertThrows(IllegalArgumentException.class,()->RmanCommandBuilder.backup(new BackupRequest(BackupType.TABLESPACE,List.of("USERS; EXIT"),null,false,false))); }

 @Test
 void testFullDatabaseBackup() throws Exception {

  UUID userId = UUID.fromString(
          System.getenv("ZORA_TEST_USER_ID")
  );

  UUID serverId = UUID.fromString(
          System.getenv("ZORA_TEST_SERVER_ID")
  );

  String tag = "ZORA_FULL_" + System.currentTimeMillis();

  BackupRequest request = new BackupRequest(
          BackupType.FULL,
          List.of(),
          tag,
          false,
          false
  );

  var result = service.backup(
          userId,
          serverId,
          request,
          java.time.Duration.ofMinutes(30)
  );

  System.out.println("BACKUP TAG: " + tag);
  System.out.println(result.stdout());
  System.out.println(result.stderr());

  assertTrue(
          result.isSuccessful(),
          result.stdout() + result.stderr()
  );

  assertTrue(
          result.stdout().contains("Finished backup")
  );

  var backups = service.listBackups(userId, serverId);

  assertTrue(backups.isSuccessful());

  assertTrue(
          backups.stdout().contains(tag),
          "New backup was not found in RMAN metadata"
  );

  System.out.println("FULL DATABASE BACKUP: SUCCESS");
 }

}