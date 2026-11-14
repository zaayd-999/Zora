package com.zora.zora.model;

public record SchemaTable(
        String name,
        Long numRows,
        String tablespace
) {}
