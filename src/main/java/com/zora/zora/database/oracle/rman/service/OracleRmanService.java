package com.zora.zora.database.oracle.rman.service;

import com.zora.zora.database.oracle.rman.executor.RmanExecutor;
import com.zora.zora.database.oracle.rman.command.RmanCommandBuilder;
import com.zora.zora.database.oracle.rman.dto.*;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.stereotype.Service;
@Service
public class OracleRmanService {
 private final RmanExecutor executor;
 public OracleRmanService(RmanExecutor executor) { this.executor=executor; }
 private RmanResult run(UUID u, UUID s, String script, Duration timeout) throws IOException, GeneralSecurityException { return executor.execute(u,s,script,timeout); }
 public RmanResult backup(UUID u, UUID s, BackupRequest request, Duration timeout) throws IOException, GeneralSecurityException { return run(u,s,RmanCommandBuilder.backup(request),timeout); }
 public RmanResult listBackups(UUID u, UUID s) throws IOException, GeneralSecurityException { return run(u,s,"LIST BACKUP SUMMARY;",Duration.ofMinutes(2)); }
 public RmanResult showConfiguration(UUID u, UUID s) throws IOException, GeneralSecurityException { return run(u,s,"SHOW ALL;",Duration.ofMinutes(2)); }
 public RmanResult reportSchema(UUID u, UUID s) throws IOException, GeneralSecurityException { return run(u,s,"REPORT SCHEMA;",Duration.ofMinutes(2)); }
 public RmanResult reportObsolete(UUID u, UUID s) throws IOException, GeneralSecurityException { return run(u,s,"REPORT OBSOLETE;",Duration.ofMinutes(5)); }
 public RmanResult crosscheck(UUID u, UUID s, Duration timeout) throws IOException, GeneralSecurityException { return run(u,s,"CROSSCHECK BACKUP;",timeout); }
 public RmanResult validateDatabase(UUID u, UUID s, Duration timeout) throws IOException, GeneralSecurityException { return run(u,s,"BACKUP VALIDATE DATABASE;",timeout); }
 public RmanResult validateRestore(UUID u, UUID s, Duration timeout) throws IOException, GeneralSecurityException { return run(u,s,"RESTORE DATABASE VALIDATE;",timeout); }
 public RmanResult restoreAndRecoverDatabase(UUID u, UUID s, boolean confirmed, Duration timeout) throws IOException, GeneralSecurityException {
  if (!confirmed) throw new IllegalArgumentException("Explicit restore confirmation required");
  return run(u,s,"RESTORE DATABASE;\nRECOVER DATABASE;",timeout);
 }
}
