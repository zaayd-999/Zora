package com.zora.zora.database.oracle.rman.executor;

import com.zora.zora.database.oracle.rman.dto.RmanResult;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.UUID;
public interface RmanExecutor {
 RmanResult execute(UUID userId, UUID serverId, String script, Duration timeout) throws IOException, GeneralSecurityException;
}
