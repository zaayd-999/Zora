package com.zora.zora.controller;

import com.zora.zora.dto.CreatePdbInput;
import com.zora.zora.dto.PdbActionInput;
import com.zora.zora.model.CdbInfo;
import com.zora.zora.model.Pdb;
import com.zora.zora.model.PdbDatafile;
import com.zora.zora.model.PdbJob;
import com.zora.zora.model.PdbOperationLogEntry;
import com.zora.zora.model.PdbServiceInfo;
import com.zora.zora.model.PdbSession;
import com.zora.zora.model.SqlPreview;
import com.zora.zora.service.OraclePdbService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import java.sql.SQLException;
import graphql.GraphQLContext;
import java.util.List;

@Controller
public class PdbController {

    private final OraclePdbService pdbService;

    public PdbController(OraclePdbService pdbService) {
        this.pdbService = pdbService;
    }

    @QueryMapping
    public CdbInfo cdbInfo(@Argument String serverId, GraphQLContext context) throws SQLException {
        return pdbService.getCdbInfo(RegistrationOwner.from(context), serverId);
    }

    @QueryMapping
    public List<Pdb> pdbs(@Argument String serverId, GraphQLContext context) throws SQLException {
        return pdbService.getPdbs(RegistrationOwner.from(context), serverId);
    }

    @QueryMapping
    public Pdb pdb(@Argument String serverId, @Argument String name, GraphQLContext context) throws SQLException {
        return pdbService.getPdb(RegistrationOwner.from(context), serverId, name);
    }

    @QueryMapping
    public List<PdbDatafile> pdbDatafiles(@Argument String serverId, @Argument String name, GraphQLContext context) throws SQLException {
        return pdbService.getPdbDatafiles(RegistrationOwner.from(context), serverId, name);
    }

    @QueryMapping
    public List<PdbServiceInfo> pdbServices(@Argument String serverId, @Argument String name, GraphQLContext context) throws SQLException {
        return pdbService.getPdbServices(RegistrationOwner.from(context), serverId, name);
    }

    @QueryMapping
    public List<PdbSession> pdbSessions(@Argument String serverId, @Argument String name, GraphQLContext context) throws SQLException {
        return pdbService.getPdbSessions(RegistrationOwner.from(context), serverId, name);
    }

    @QueryMapping
    public SqlPreview sqlPreview(@Argument String action, @Argument PdbActionInput input) {
        return pdbService.getSqlPreview(action, input);
    }

    @QueryMapping
    public PdbJob job(@Argument String id, GraphQLContext context) {
        return pdbService.getJob(RegistrationOwner.from(context), id);
    }

    @QueryMapping
    public List<PdbOperationLogEntry> operationLog(@Argument String serverId, @Argument Integer limit, GraphQLContext context) {
        return pdbService.getOperationLog(RegistrationOwner.from(context), serverId, limit == null ? 50 : limit);
    }

    @MutationMapping
    public PdbJob openPdb(@Argument String serverId, @Argument String name, @Argument String mode, GraphQLContext context) {
        return pdbService.openPdb(RegistrationOwner.from(context), serverId, name, mode);
    }

    @MutationMapping
    public PdbJob closePdb(@Argument String serverId, @Argument String name, @Argument Boolean immediate, GraphQLContext context) {
        return pdbService.closePdb(RegistrationOwner.from(context), serverId, name, Boolean.TRUE.equals(immediate));
    }

    @MutationMapping
    public PdbJob savePdbState(@Argument String serverId, @Argument String name, GraphQLContext context) {
        return pdbService.savePdbState(RegistrationOwner.from(context), serverId, name);
    }

    @MutationMapping
    public PdbJob createPdb(@Argument String serverId, @Argument CreatePdbInput input, GraphQLContext context) {
        return pdbService.createPdb(RegistrationOwner.from(context), serverId, input);
    }

    @MutationMapping
    public PdbJob dropPdb(@Argument String serverId, @Argument String name, @Argument Boolean includingDatafiles, GraphQLContext context) {
        return pdbService.dropPdb(RegistrationOwner.from(context), serverId, name, Boolean.TRUE.equals(includingDatafiles));
    }
}
