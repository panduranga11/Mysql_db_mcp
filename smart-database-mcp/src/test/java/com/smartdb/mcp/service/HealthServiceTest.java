package com.smartdb.mcp.service;

import com.smartdb.mcp.model.HealthStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HealthServiceTest {

    @Test
    void checkHealthReturnsOperationalStatus() {
        HealthService healthService = new HealthService("smart-database-mcp", "1.0.0");

        HealthStatus status = healthService.checkHealth();

        assertThat(status).isNotNull();
        assertThat(status.status()).isEqualTo("UP");
        assertThat(status.serverName()).isEqualTo("smart-database-mcp");
        assertThat(status.version()).isEqualTo("1.0.0");
        assertThat(status.message()).contains("operational");
        assertThat(status.timestamp()).isNotNull();
    }
}
