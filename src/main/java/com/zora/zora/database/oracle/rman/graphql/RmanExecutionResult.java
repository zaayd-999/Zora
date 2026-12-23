package com.zora.zora.database.oracle.rman.graphql;
import com.zora.zora.database.oracle.rman.dto.RmanResult;
import java.util.List;
public record RmanExecutionResult(String stdout, String stderr, Integer exitCode,
    String durationMillis, boolean timedOut, boolean truncated, List<String> errors,
    boolean successful) {
    public static RmanExecutionResult from(RmanResult r) {
        return new RmanExecutionResult(r.stdout(), r.stderr(), r.exitCode(),
            Long.toString(r.duration().toMillis()), r.timedOut(), r.truncated(),
            r.errors(), r.isSuccessful());
    }
}
