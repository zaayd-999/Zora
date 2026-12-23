package com.zora.zora.database.oracle.registry;
import java.util.UUID;
import java.time.Duration;
import com.zora.zora.database.oracle.rman.executor.SshRmanExecutor;
import com.zora.zora.database.oracle.rman.dto.*;
import com.zora.zora.database.oracle.rman.command.RmanCommandBuilder;
import org.springframework.stereotype.Service;
@Service public class RegisteredRmanService {
 private final OracleRegistryService registry; private final SshRmanExecutor executor;
 public RegisteredRmanService(OracleRegistryService registry,SshRmanExecutor executor){this.registry=registry;this.executor=executor;}
 private RmanResult run(UUID user,UUID id,String script,Duration timeout)throws Exception {OracleServer s=registry.owned(user,id);if(s.sshServerId()==null)throw new IllegalStateException("SSH association required");if(!s.status().equals("VERIFIED"))throw new IllegalStateException("Verify Oracle server first");return executor.executeTarget(user,s.sshServerId(),script,timeout,s.oracleHome(),s.oracleSid());}
 public RmanResult backup(UUID u,UUID s,BackupRequest r,Duration t)throws Exception{return run(u,s,RmanCommandBuilder.backup(r),t);}
 public RmanResult listBackups(UUID u,UUID s)throws Exception{return run(u,s,"LIST BACKUP SUMMARY;",Duration.ofMinutes(2));}
 public RmanResult showConfiguration(UUID u,UUID s)throws Exception{return run(u,s,"SHOW ALL;",Duration.ofMinutes(2));}
 public RmanResult reportSchema(UUID u,UUID s)throws Exception{return run(u,s,"REPORT SCHEMA;",Duration.ofMinutes(2));}
 public RmanResult reportObsolete(UUID u,UUID s)throws Exception{return run(u,s,"REPORT OBSOLETE;",Duration.ofMinutes(5));}
 public RmanResult crosscheck(UUID u,UUID s,Duration t)throws Exception{return run(u,s,"CROSSCHECK BACKUP;",t);}
 public RmanResult validateDatabase(UUID u,UUID s,Duration t)throws Exception{return run(u,s,"BACKUP VALIDATE DATABASE;",t);}
 public RmanResult validateRestore(UUID u,UUID s,Duration t)throws Exception{return run(u,s,"RESTORE DATABASE VALIDATE;",t);}
 public RmanResult restoreAndRecoverDatabase(UUID u,UUID s,boolean confirmed,Duration t)throws Exception{throw new SecurityException("Actual restore disabled until recovery testing is complete");}
}
