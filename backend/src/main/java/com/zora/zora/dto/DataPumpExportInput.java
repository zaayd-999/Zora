package com.zora.zora.dto;

import java.util.List;

public record DataPumpExportInput(
    String jobName,
    String mode,
    List<String> schemas,
    List<String> tables,
    String dumpFileName,
    String logFileName,
    String directoryName,
    Integer parallelism
) {
}