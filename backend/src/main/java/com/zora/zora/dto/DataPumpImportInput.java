package com.zora.zora.dto;

import java.util.List;

public record DataPumpImportInput(
    String jobName,
    String dumpFileName,
    String directoryName,
    List<String> schemas,
    List<SchemaRemapInput> remapSchema,
    String logFileName,
    Integer parallelism
) {
}