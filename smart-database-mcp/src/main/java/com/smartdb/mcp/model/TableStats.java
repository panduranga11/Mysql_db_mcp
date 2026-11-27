package com.smartdb.mcp.model;

/**
 * Storage and size statistics for a table returned by {@code get_table_stats}.
 * Row count and sizes are approximate values derived from information_schema.
 */
public record TableStats(
        String tableName,
        String engine,
        long approximateRowCount,
        long dataSizeBytes,
        long indexSizeBytes,
        String note
) {}
