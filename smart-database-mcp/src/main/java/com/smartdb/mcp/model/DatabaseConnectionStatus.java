package com.smartdb.mcp.model;

/**
 * Represents the result of validating connectivity to the configured database.
 */
public record DatabaseConnectionStatus(
        boolean connected,
        String databaseProduct,
        String databaseVersion,
        String databaseName,
        String message
) {
}
