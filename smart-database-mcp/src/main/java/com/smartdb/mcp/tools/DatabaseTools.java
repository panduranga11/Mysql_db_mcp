package com.smartdb.mcp.tools;

import com.smartdb.mcp.model.*;
import com.smartdb.mcp.service.DatabaseService;
import com.smartdb.mcp.service.SchemaDiscoveryService;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.stereotype.Component;

/**
 * MCP tools for verifying database connectivity and discovering database schema.
 *
 * <p>All schema-inspection tools are strictly read-only and delegate business logic
 * to {@link SchemaDiscoveryService}.
 */
@Component
public class DatabaseTools {

    private final DatabaseService databaseService;
    private final SchemaDiscoveryService schemaDiscoveryService;

    public DatabaseTools(DatabaseService databaseService,
                         SchemaDiscoveryService schemaDiscoveryService) {
        this.databaseService = databaseService;
        this.schemaDiscoveryService = schemaDiscoveryService;
    }

    // -------------------------------------------------------------------------
    // Connectivity
    // -------------------------------------------------------------------------

    /**
     * Tests connectivity to the configured MySQL database and returns connection details.
     *
     * @return structured database connection status
     */
    @McpTool(
            name = "test_database_connection",
            description = "Tests connectivity to the configured MySQL database and returns connection details."
    )
    public DatabaseConnectionStatus testDatabaseConnection() {
        return databaseService.testConnection();
    }

    // -------------------------------------------------------------------------
    // Schema Discovery
    // -------------------------------------------------------------------------

    /**
     * Lists all tables and views in the currently connected database.
     *
     * @return list of table names and their types (TABLE or VIEW)
     */
    @McpTool(
            name = "list_tables",
            description = "Lists all tables and views in the currently connected database, " +
                          "returning each table's name and type (TABLE or VIEW). " +
                          "System schemas are excluded."
    )
    public TableListResult listTables() {
        return schemaDiscoveryService.listTables();
    }

    /**
     * Returns the full structural description of a table including columns,
     * data types, sizes, nullability, default values, primary keys, and auto-increment flags.
     *
     * @param tableName the name of the table to describe
     * @return detailed column-level description of the table
     */
    @McpTool(
            name = "describe_table",
            description = "Returns the full structural description of a table: column names, " +
                          "data types, sizes, nullable status, default values, primary key " +
                          "membership, and auto-increment information."
    )
    public TableDescription describeTable(String tableName) {
        return schemaDiscoveryService.describeTable(tableName);
    }

    /**
     * Returns approximate storage statistics for a table from information_schema.
     *
     * @param tableName the name of the table to inspect
     * @return engine, approximate row count, data size, and index size
     */
    @McpTool(
            name = "get_table_stats",
            description = "Returns approximate storage statistics for a table: storage engine, " +
                          "approximate row count, data size in bytes, and index size in bytes. " +
                          "Statistics are sourced from information_schema.TABLES and are approximate."
    )
    public TableStats getTableStats(String tableName) {
        return schemaDiscoveryService.getTableStats(tableName);
    }

    /**
     * Returns foreign-key relationships for a specific table or for the entire database.
     *
     * @param tableName optional table name; when blank or null, all relationships in the
     *                  current database are returned
     * @return foreign-key relationships with source table, source column, referenced table,
     *         and referenced column
     */
    @McpTool(
            name = "list_relationships",
            description = "Returns foreign-key relationships. When tableName is provided, " +
                          "returns all FK relationships where that table is either the source " +
                          "or the referenced side. When tableName is omitted or blank, returns " +
                          "all FK relationships in the current database."
    )
    public RelationshipResult listRelationships(String tableName) {
        return schemaDiscoveryService.listRelationships(tableName);
    }
}
