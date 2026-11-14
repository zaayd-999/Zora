package com.zora.zora.model

public record DataPumpJobStatus(
    String jobName,
    String status,
    String progressPercentage,
    String bytesProcessed,
    String[] errors
){

}