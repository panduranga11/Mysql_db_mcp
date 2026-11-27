package com.smartdb.mcp.model;

/**
 * Represents a single foreign-key relationship returned by {@code list_relationships}.
 */
public record ForeignKeyInfo(
        String constraintName,
        String sourceTable,
        String sourceColumn,
        String referencedTable,
        String referencedColumn
) {}
