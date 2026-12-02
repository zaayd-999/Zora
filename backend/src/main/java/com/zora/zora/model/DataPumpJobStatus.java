package com.zora.zora.model;

import java.util.List;

public record DataPumpJobStatus(
    String jobName,
    String state,
    Double progressPercent,
    Long bytesProcessed,
    List<String> errors
) {
}