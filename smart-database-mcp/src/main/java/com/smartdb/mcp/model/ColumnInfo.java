package com.smartdb.mcp.model;

/**
 * Describes a single column returned by {@code describe_table}.
 */
public record ColumnInfo(
        int ordinalPosition,
        String columnName,
        String dataType,
        int columnSize,
        boolean nullable,
        String defaultValue,
        boolean primaryKey,
        boolean autoIncrement
) {}
