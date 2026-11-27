package com.smartdb.mcp.tools;

import com.smartdb.mcp.model.HealthStatus;
import com.smartdb.mcp.service.HealthService;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.stereotype.Component;

/**
 * MCP tools for checking Smart Database Assistant server health.
 */
@Component
public class HealthTools {

    private final HealthService healthService;

    public HealthTools(HealthService healthService) {
        this.healthService = healthService;
    }

    /**
     * Checks whether the Smart Database Assistant MCP server is running and operational.
     *
     * @return current server health status
     */
    @McpTool(
            name = "hello_database",
            description = "Checks whether the Smart Database Assistant MCP server is running and operational."
    )
    public HealthStatus helloDatabase() {
        return healthService.checkHealth();
    }
}
