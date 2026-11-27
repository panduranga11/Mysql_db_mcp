package com.smartdb.mcp.model;

/**
 * Represents a single table entry returned by {@code list_tables}.
 */
public record TableInfo(
        String tableName,
        String tableType
) {}
