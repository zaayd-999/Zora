package com.zora.zora.model


public record DataPumpImportRequest(
    String jobName,
    String[] schemas,
    String[] tables,
    String dumpFileName,
    String logFileName,
    String directoryName,
    String remapSchema
){}