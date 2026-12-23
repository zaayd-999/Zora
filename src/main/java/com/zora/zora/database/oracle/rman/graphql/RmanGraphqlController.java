package com.zora.zora.database.oracle.rman.graphql;
import com.zora.zora.database.oracle.registry.RegisteredRmanService;
import java.security.Principal;
import org.springframework.graphql.data.method.annotation.ContextValue;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.stereotype.Controller;

@Controller
public class RmanGraphqlController {
    private final RegisteredRmanService service;
    private final boolean restoreEnabled;
    public RmanGraphqlController(RegisteredRmanService service,
            @Value("${zora.rman.restore-enabled:false}") boolean restoreEnabled) {
        this.service = service;
        this.restoreEnabled = restoreEnabled;
    }
    // Integration seam: adapt to your verified access-token principal if its name is not the user UUID.
    private UUID userId(Principal principal) {
        if (principal == null) throw new SecurityException("Authentication required");
        try { return UUID.fromString(principal.getName()); }
        catch (IllegalArgumentException e) { throw new SecurityException("Invalid authenticated identity"); }
    }
    private UUID server(String id) { return UUID.fromString(id); }
    private Duration timeout(Integer seconds, int fallback) {
        int value = seconds == null ? fallback : seconds;
        if (value < 1 || value > 86400) throw new IllegalArgumentException("Timeout must be 1–86400 seconds");
        return Duration.ofSeconds(value);
    }
    @QueryMapping
    public RmanExecutionResult rmanListBackups(@Argument("oracleServerId") String oracleServerId, @ContextValue("sessionPrincipal") Principal principal) throws Exception {
        return RmanExecutionResult.from(service.listBackups(userId(principal), server(oracleServerId)));
    }
    @QueryMapping
    public RmanExecutionResult rmanConfiguration(@Argument("oracleServerId") String oracleServerId, @ContextValue("sessionPrincipal") Principal principal) throws Exception {
        return RmanExecutionResult.from(service.showConfiguration(userId(principal), server(oracleServerId)));
    }
    @QueryMapping
    public RmanExecutionResult rmanSchema(@Argument("oracleServerId") String oracleServerId, @ContextValue("sessionPrincipal") Principal principal) throws Exception {
        return RmanExecutionResult.from(service.reportSchema(userId(principal), server(oracleServerId)));
    }
    @QueryMapping
    public RmanExecutionResult rmanObsoleteBackups(@Argument("oracleServerId") String oracleServerId, @ContextValue("sessionPrincipal") Principal principal) throws Exception {
        return RmanExecutionResult.from(service.reportObsolete(userId(principal), server(oracleServerId)));
    }
    @MutationMapping
    public RmanExecutionResult rmanBackup(@Argument("oracleServerId") String oracleServerId,
            @Argument("input") RmanBackupInput input, @Argument("timeoutSeconds") Integer timeoutSeconds,
            @ContextValue("sessionPrincipal") Principal principal) throws Exception {
        return RmanExecutionResult.from(service.backup(userId(principal), server(oracleServerId), input.toRequest(), timeout(timeoutSeconds, 1800)));
    }
    @MutationMapping
    public RmanExecutionResult rmanCrosscheck(@Argument("oracleServerId") String oracleServerId,
            @Argument("timeoutSeconds") Integer timeoutSeconds, @ContextValue("sessionPrincipal") Principal principal) throws Exception {
        return RmanExecutionResult.from(service.crosscheck(userId(principal), server(oracleServerId), timeout(timeoutSeconds, 300)));
    }
    @MutationMapping
    public RmanExecutionResult rmanValidateDatabase(@Argument("oracleServerId") String oracleServerId,
            @Argument("timeoutSeconds") Integer timeoutSeconds, @ContextValue("sessionPrincipal") Principal principal) throws Exception {
        return RmanExecutionResult.from(service.validateDatabase(userId(principal), server(oracleServerId), timeout(timeoutSeconds, 1800)));
    }
    @MutationMapping
    public RmanExecutionResult rmanValidateRestore(@Argument("oracleServerId") String oracleServerId,
            @Argument("timeoutSeconds") Integer timeoutSeconds, @ContextValue("sessionPrincipal") Principal principal) throws Exception {
        return RmanExecutionResult.from(service.validateRestore(userId(principal), server(oracleServerId), timeout(timeoutSeconds, 1800)));
    }
    @MutationMapping
    public RmanExecutionResult rmanRestoreAndRecover(@Argument("oracleServerId") String oracleServerId,
            @Argument("confirmed") boolean confirmed, @Argument("timeoutSeconds") Integer timeoutSeconds,
            @ContextValue("sessionPrincipal") Principal principal) throws Exception {
        UUID user = userId(principal);
        if (!restoreEnabled || !confirmed) throw new SecurityException("Restore is disabled or not confirmed");
        return RmanExecutionResult.from(service.restoreAndRecoverDatabase(user, server(oracleServerId), true, timeout(timeoutSeconds, 1800)));
    }
}
