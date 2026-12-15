package com.zora.zora.controller;

import com.zora.zora.dto.DataPumpExportInput;
import com.zora.zora.dto.DataPumpImportInput;
import com.zora.zora.model.DataPumpDirectory;
import com.zora.zora.model.DataPumpJob;
import com.zora.zora.model.DataPumpJobStatus;
import com.zora.zora.model.SqlPreview;
import com.zora.zora.service.DataPumpService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import java.sql.SQLException;
import graphql.GraphQLContext;
import java.util.List;

@Controller
public class DataPumpController {

    private final DataPumpService dataPumpService;

    public DataPumpController(DataPumpService dataPumpService) {
        this.dataPumpService = dataPumpService;
    }

    // ==================== Query Mappings ====================

    @QueryMapping
    public List<DataPumpDirectory> dataPumpDirectories(GraphQLContext context) throws SQLException {
        return dataPumpService.listDirectories(RegistrationOwner.from(context));
    }

    @QueryMapping
    public List<DataPumpJob> dataPumpJobs(GraphQLContext context) throws SQLException {
        return dataPumpService.listJobs(RegistrationOwner.from(context));
    }

    @QueryMapping
    public DataPumpJobStatus dataPumpJobStatus(@Argument String jobName, GraphQLContext context) throws SQLException {
        return dataPumpService.getJobStatus(RegistrationOwner.from(context), jobName);
    }

    @QueryMapping
    public SqlPreview exportPreview(@Argument DataPumpExportInput input) {
        return dataPumpService.getExportPreview(input);
    }

    @QueryMapping
    public SqlPreview importPreview(@Argument DataPumpImportInput input) {
        return dataPumpService.getImportPreview(input);
    }

    @QueryMapping
    public DataPumpJob dataPumpJob(@Argument String id, GraphQLContext context) {
        return dataPumpService.getJob(RegistrationOwner.from(context), id);
    }

    // ==================== Mutation Mappings ====================

    @MutationMapping
    public DataPumpDirectory createDataPumpDirectory(
            @Argument String name,
            @Argument String path,
            GraphQLContext context
    ) throws SQLException {
        return dataPumpService.createDirectory(RegistrationOwner.from(context), name, path);
    }

    @MutationMapping
    public DataPumpJob startExport(@Argument DataPumpExportInput input, GraphQLContext context) {
        return dataPumpService.startExport(RegistrationOwner.from(context), input);
    }

    @MutationMapping
    public DataPumpJob startImport(@Argument DataPumpImportInput input, GraphQLContext context) {
        return dataPumpService.startImport(RegistrationOwner.from(context), input);
    }

    @MutationMapping
    public Boolean stopDataPumpJob(@Argument String jobName, GraphQLContext context) throws SQLException {
        dataPumpService.stopJob(RegistrationOwner.from(context), jobName);
        return true;
    }

    @MutationMapping
    public Boolean dropDataPumpDirectory(@Argument String name, GraphQLContext context) throws SQLException {
        dataPumpService.dropDirectory(RegistrationOwner.from(context), name);
        return true;
    }
}
