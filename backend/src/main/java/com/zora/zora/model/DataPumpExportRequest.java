package com.zora.zora.model

public record DataPumpExportRequest(
    String jobName,
    String operationType,
    String[] schemas,
    String[] tables,
    String dumpFileName,
    String logFileName,
    String directoryName,
    String version
){

}