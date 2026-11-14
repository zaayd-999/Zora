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
import java.util.List;

@Controller
public class PdbController {

    private final OraclePdbService pdbService;

    public PdbController(OraclePdbService pdbService) {
        this.pdbService = pdbService;
    }

    @QueryMapping
    public CdbInfo cdbInfo() throws SQLException {
        return pdbService.getCdbInfo();
    }

    @QueryMapping
    public List<Pdb> pdbs() throws SQLException {
        return pdbService.getPdbs();
    }

    @QueryMapping
    public Pdb pdb(@Argument String name) throws SQLException {
        return pdbService.getPdb(name);
    }

    @QueryMapping
    public List<PdbDatafile> pdbDatafiles(@Argument String name) throws SQLException {
        return pdbService.getPdbDatafiles(name);
    }

    @QueryMapping
    public List<PdbServiceInfo> pdbServices(@Argument String name) throws SQLException {
        return pdbService.getPdbServices(name);
    }

    @QueryMapping
    public List<PdbSession> pdbSessions(@Argument String name) throws SQLException {
        return pdbService.getPdbSessions(name);
    }

    @QueryMapping
    public SqlPreview sqlPreview(@Argument String action, @Argument PdbActionInput input) {
        return pdbService.getSqlPreview(action, input);
    }

    @QueryMapping
    public PdbJob job(@Argument String id) {
        return pdbService.getJob(id);
    }

    @QueryMapping
    public List<PdbOperationLogEntry> operationLog(@Argument Integer limit) {
        return pdbService.getOperationLog(limit == null ? 50 : limit);
    }

    @MutationMapping
    public PdbJob openPdb(@Argument String name, @Argument String mode) {
        return pdbService.openPdb(name, mode);
    }

    @MutationMapping
    public PdbJob closePdb(@Argument String name, @Argument Boolean immediate) {
        return pdbService.closePdb(name, Boolean.TRUE.equals(immediate));
    }

    @MutationMapping
    public PdbJob savePdbState(@Argument String name) {
        return pdbService.savePdbState(name);
    }

    @MutationMapping
    public PdbJob createPdb(@Argument CreatePdbInput input) {
        return pdbService.createPdb(input);
    }

    @MutationMapping
    public PdbJob dropPdb(@Argument String name, @Argument Boolean includingDatafiles) {
        return pdbService.dropPdb(name, Boolean.TRUE.equals(includingDatafiles));
    }
}
