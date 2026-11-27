package com.smartdb.mcp.model;

import java.time.Instant;

/**
 * Represents the operational health status of the Smart Database Assistant MCP server.
 */
public record HealthStatus(
        String status,
        String serverName,
        String version,
        String message,
        Instant timestamp
) {
}
