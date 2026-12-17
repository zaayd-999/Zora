package com.zora.zora.controller;

import com.zora.zora.service.OracleMigrationService;
import com.zora.zora.service.OracleMigrationService.*;
import com.zora.zora.service.MigrationTransferService;
import graphql.GraphQLContext;
import org.springframework.graphql.data.method.annotation.*;
import org.springframework.stereotype.Controller;
import java.sql.SQLException;

@Controller
public class OracleMigrationController {
    private final OracleMigrationService service;
    private final MigrationTransferService transfers;
    public OracleMigrationController(OracleMigrationService service, MigrationTransferService transfers) { this.service = service; this.transfers = transfers; }
    @QueryMapping public Inventory migrationInventory(@Argument String serverId, @Argument String container, GraphQLContext context) throws SQLException { return service.inventory(RegistrationOwner.from(context), serverId, container); }
    @QueryMapping public String migrationPreview(@Argument Input input, GraphQLContext context) { return service.preview(RegistrationOwner.from(context), input); }
    @MutationMapping public Job startMigration(@Argument Input input, @Argument boolean confirmed, GraphQLContext context) throws SQLException { return service.start(RegistrationOwner.from(context), input, confirmed); }
    @MutationMapping public boolean migrationJobAction(@Argument String serverId, @Argument String container, @Argument String jobOwner, @Argument String name, @Argument boolean restart, GraphQLContext context) throws SQLException { return service.jobAction(RegistrationOwner.from(context), serverId, container, jobOwner, name, restart); }
    @MutationMapping public boolean migrationDirectory(@Argument String serverId, @Argument String container, @Argument String name, @Argument String path, @Argument boolean drop, GraphQLContext context) throws SQLException { return service.directory(RegistrationOwner.from(context), serverId, container, name, path, drop); }
    @QueryMapping public String migrationClonePreview(@Argument CloneInput input, GraphQLContext context) { return service.clonePreview(RegistrationOwner.from(context), input); }
    @MutationMapping public String migrationClonePdb(@Argument CloneInput input, @Argument boolean confirmed, GraphQLContext context) throws SQLException { return service.clonePdb(RegistrationOwner.from(context), input, confirmed); }
    @QueryMapping public SchemaReport migrationVerify(@Argument String serverId, @Argument String container, @Argument String schema, GraphQLContext context) throws SQLException { return service.verify(RegistrationOwner.from(context), serverId, container, schema); }
    @MutationMapping public SchemaReport migrationRecompile(@Argument String serverId, @Argument String container, @Argument String schema, @Argument boolean confirmed, GraphQLContext context) throws SQLException { return service.recompile(RegistrationOwner.from(context), serverId, container, schema, confirmed); }
    @MutationMapping public boolean migrationTablespaceState(@Argument String serverId, @Argument String container, @Argument String name, @Argument boolean readOnly, @Argument boolean confirmed, GraphQLContext context) throws SQLException { return service.tablespaceState(RegistrationOwner.from(context),serverId,container,name,readOnly,confirmed); }
    @MutationMapping public MigrationTransferService.Transfer startMigrationTransfer(@Argument MigrationTransferService.Input input, @Argument boolean confirmed, GraphQLContext context) throws SQLException { return transfers.start(RegistrationOwner.from(context),input,confirmed); }
    @QueryMapping public MigrationTransferService.Transfer migrationTransfer(@Argument String id, GraphQLContext context) { return transfers.status(RegistrationOwner.from(context),id); }
}
