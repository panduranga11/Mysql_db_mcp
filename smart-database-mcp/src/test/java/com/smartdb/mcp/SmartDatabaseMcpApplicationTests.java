package com.smartdb.mcp;

import com.smartdb.mcp.model.*;
import com.smartdb.mcp.tools.DatabaseTools;
import com.smartdb.mcp.tools.HealthTools;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@SpringBootTest
class SmartDatabaseMcpApplicationTests {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private HealthTools healthTools;

    @Autowired
    private DatabaseTools databaseTools;

    // -------------------------------------------------------------------------
    // Helper: skip live-DB tests when no credentials are configured
    // -------------------------------------------------------------------------

    /**
     * Returns true when the DB_URL environment variable is set, indicating
     * a real database connection is available for integration tests.
     */
    private static boolean isDatabaseAvailable() {
        String url = System.getenv("DB_URL");
        return url != null && !url.isBlank();
    }

    @Test
    void contextLoadsAndRegistersMcpTools() {
        assertThat(healthTools).isNotNull();
        assertThat(databaseTools).isNotNull();
        assertThat(healthTools.helloDatabase().status()).isEqualTo("UP");

        List<String> mcpRelated = java.util.Arrays.stream(applicationContext.getBeanNamesForType(Object.class))
                .filter(name -> name.toLowerCase().contains("mcp"))
                .toList();
        assertThat(mcpRelated).isNotEmpty();
    }

    // -------------------------------------------------------------------------
    // Level 3: Schema Discovery Tools — integration smoke tests
    // These tests require a live MySQL connection (DB_URL env var must be set).
    // -------------------------------------------------------------------------

    @Test
    void listTablesReturnsResultFromLiveDatabase() {
        assumeTrue(isDatabaseAvailable(), "Skipping: no live DB available (DB_URL not set)");

        TableListResult result = databaseTools.listTables();

        assertThat(result).isNotNull();
        assertThat(result.databaseName()).isNotBlank();
        assertThat(result.tableCount()).isGreaterThanOrEqualTo(0);
        assertThat(result.tables()).hasSize(result.tableCount());
    }

    @Test
    void listRelationshipsWithNoFilterReturnsResultFromLiveDatabase() {
        assumeTrue(isDatabaseAvailable(), "Skipping: no live DB available (DB_URL not set)");

        RelationshipResult result = databaseTools.listRelationships(null);

        assertThat(result).isNotNull();
        assertThat(result.scope()).isNotBlank();
        assertThat(result.relationships()).hasSize(result.relationshipCount());
    }

    @Test
    void describeTableReturnsColumnsForFirstAvailableTable() {
        assumeTrue(isDatabaseAvailable(), "Skipping: no live DB available (DB_URL not set)");

        TableListResult tables = databaseTools.listTables();
        if (tables.tableCount() == 0) {
            return;
        }
        String firstTable = tables.tables().get(0).tableName();
        TableDescription desc = databaseTools.describeTable(firstTable);

        assertThat(desc.tableName()).isEqualTo(firstTable);
        assertThat(desc.columnCount()).isGreaterThan(0);
        assertThat(desc.columns()).hasSize(desc.columnCount());
    }

    @Test
    void getTableStatsReturnsStatsForFirstAvailableTable() {
        assumeTrue(isDatabaseAvailable(), "Skipping: no live DB available (DB_URL not set)");

        TableListResult tables = databaseTools.listTables();
        if (tables.tableCount() == 0) {
            return;
        }
        String firstBaseTable = tables.tables().stream()
                .filter(t -> "TABLE".equals(t.tableType()))
                .map(TableInfo::tableName)
                .findFirst()
                .orElse(null);
        if (firstBaseTable == null) return;

        TableStats stats = databaseTools.getTableStats(firstBaseTable);

        assertThat(stats.tableName()).isEqualTo(firstBaseTable);
        assertThat(stats.approximateRowCount()).isGreaterThanOrEqualTo(0);
        assertThat(stats.note()).containsIgnoringCase("approximate");
    }
}