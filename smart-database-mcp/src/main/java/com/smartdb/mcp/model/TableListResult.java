package com.smartdb.mcp.model;

import java.util.List;

/**
 * Response envelope for {@code list_tables}.
 */
public record TableListResult(
        String databaseName,
        int tableCount,
        List<TableInfo> tables
) {}
