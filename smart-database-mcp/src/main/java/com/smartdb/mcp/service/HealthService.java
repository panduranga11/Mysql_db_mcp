package com.smartdb.mcp.service;

import com.smartdb.mcp.model.HealthStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Provides server health and operational readiness information.
 */
@Service
public class HealthService {

    private final String serverName;
    private final String serverVersion;

    public HealthService(
            @Value("${spring.ai.mcp.server.name:smart-database-mcp}") String serverName,
            @Value("${spring.ai.mcp.server.version:1.0.0}") String serverVersion) {
        this.serverName = serverName;
        this.serverVersion = serverVersion;
    }

    /**
     * Returns the current operational status of the MCP server.
     *
     * @return structured health status response
     */
    public HealthStatus checkHealth() {
        return new HealthStatus(
                "UP",
                serverName,
                serverVersion,
                "Smart Database Assistant MCP server is running and operational.",
                Instant.now()
        );
    }
}
