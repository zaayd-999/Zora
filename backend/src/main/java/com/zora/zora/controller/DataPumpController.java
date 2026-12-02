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
import java.util.List;

@Controller
public class DataPumpController {

    private final DataPumpService dataPumpService;

    public DataPumpController(DataPumpService dataPumpService) {
        this.dataPumpService = dataPumpService;
    }

    // ==================== Query Mappings ====================

    @QueryMapping
    public List<DataPumpDirectory> dataPumpDirectories() throws SQLException {
        return dataPumpService.listDirectories();
    }

    @QueryMapping
    public List<DataPumpJob> dataPumpJobs() throws SQLException {
        return dataPumpService.listJobs();
    }

    @QueryMapping
    public DataPumpJobStatus dataPumpJobStatus(@Argument String jobName) throws SQLException {
        return dataPumpService.getJobStatus(jobName);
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
    public DataPumpJob dataPumpJob(@Argument String id) {
        return dataPumpService.getJob(id);
    }

    // ==================== Mutation Mappings ====================

    @MutationMapping
    public DataPumpDirectory createDataPumpDirectory(
            @Argument String name,
            @Argument String path
    ) throws SQLException {
        return dataPumpService.createDirectory(name, path);
    }

    @MutationMapping
    public DataPumpJob startExport(@Argument DataPumpExportInput input) {
        return dataPumpService.startExport(input);
    }

    @MutationMapping
    public DataPumpJob startImport(@Argument DataPumpImportInput input) {
        return dataPumpService.startImport(input);
    }

    @MutationMapping
    public Boolean stopDataPumpJob(@Argument String jobName) throws SQLException {
        dataPumpService.stopJob(jobName);
        return true;
    }

    @MutationMapping
    public Boolean dropDataPumpDirectory(@Argument String name) throws SQLException {
        dataPumpService.dropDirectory(name);
        return true;
    }
}
