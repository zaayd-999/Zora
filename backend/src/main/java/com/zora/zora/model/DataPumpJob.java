package com.zora.zora.model

public record DataPumpJob(
        String jobId,
        String jobName,
        String operation,
        String state,
        String jobMode,
        String owner,
        string startTime,
        String endTime,
        String errorMessage
) {
    
}