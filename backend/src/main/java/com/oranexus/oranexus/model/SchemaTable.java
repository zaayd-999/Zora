package com.oranexus.oranexus.model;

public record SchemaTable(
        String name,
        Long numRows,
        String tablespace
) {}
