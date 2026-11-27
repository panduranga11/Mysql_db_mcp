package com.smartdb.mcp.model;

import java.util.List;

/**
 * Full structural description of a table returned by {@code describe_table}.
 */
public record TableDescription(
        String tableName,
        int columnCount,
        List<ColumnInfo> columns
) {}
