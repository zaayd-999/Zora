package com.zora.zora.database.oracle.rman.executor;

import com.zora.zora.database.oracle.rman.dto.RmanResult;
import com.zora.zora.infrastructure.ssh.service.SSHCommandService;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.UUID;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
@Component
public class SshRmanExecutor implements RmanExecutor {
 private static final Pattern ERROR = Pattern.compile("(?m)^\\s*(?:RMAN-00569|RMAN-03002|RMAN-03009|ORA-[0-9]{5})\\b[^\\r\\n]*");
 private final SSHCommandService ssh;
 public SshRmanExecutor(SSHCommandService ssh) { this.ssh=ssh; }
 @Override public RmanResult execute(UUID userId, UUID serverId, String script, Duration timeout) throws IOException, GeneralSecurityException {
  return executeTarget(userId,serverId,script,timeout,null,null);
 }
 public RmanResult executeTarget(UUID userId, UUID serverId, String script, Duration timeout, String home, String sid) throws IOException, GeneralSecurityException {
  Objects.requireNonNull(script);
  if (script.isBlank() || script.indexOf(0)>=0) throw new IllegalArgumentException("Invalid RMAN script");
  String delimiter = "ZORA_RMAN_"+UUID.randomUUID().toString().replace("-", "");
  String shell = "rman target / <<'"+delimiter+"'\n"+script+"\nEXIT;\n"+delimiter+"\n";
  if(home!=null){ if(!home.matches("/[A-Za-z0-9_./-]{1,511}") || sid==null || !sid.matches("[A-Za-z0-9_]{1,128}")) throw new IllegalArgumentException("Invalid Oracle target"); shell="unset TWO_TASK LOCAL\nORACLE_HOME="+quote(home)+" ORACLE_SID="+quote(sid)+" "+quote(home+"/bin/rman")+shell.substring(4); }
  var result = ssh.execute(userId, serverId, "bash -lc "+quote(shell), timeout);
  var errors = ERROR.matcher(result.stdout()+"\n"+result.stderr()).results().map(m -> m.group().trim()).toList();
  return new RmanResult(result.stdout(),result.stderr(),result.exitCode(),result.duration(),result.timedOut(),result.isOutputTruncated(),errors);
 }
 private static String quote(String s) { return "'"+s.replace("'", "'\"'\"'")+"'"; }
}
