package com.smartdb.mcp.service;

import com.smartdb.mcp.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.*;
import java.util.*;

/**
 * Provides read-only database schema discovery using JDBC {@link DatabaseMetaData}.
 *
 * <p>All methods are strictly read-only. No DDL or DML statements are executed.
 * Table names supplied by callers are validated against {@link DatabaseMetaData}
 * before being used in any SQL query.
 */
@Service
public class SchemaDiscoveryService {

    private static final Logger log = LoggerFactory.getLogger(SchemaDiscoveryService.class);

    /** Table types exposed to callers. System tables are excluded. */
    private static final String[] VISIBLE_TABLE_TYPES = {"TABLE", "VIEW"};

    private final DataSource dataSource;

    public SchemaDiscoveryService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    // -------------------------------------------------------------------------
    // list_tables
    // -------------------------------------------------------------------------

    /**
     * Lists all tables and views in the currently connected database catalog.
     *
     * @return {@link TableListResult} containing table names and types
     */
    public TableListResult listTables() {
        try (Connection conn = dataSource.getConnection()) {
            String catalog = conn.getCatalog();
            DatabaseMetaData meta = conn.getMetaData();

            List<TableInfo> tables = new ArrayList<>();
            try (ResultSet rs = meta.getTables(catalog, null, "%", VISIBLE_TABLE_TYPES)) {
                while (rs.next()) {
                    String name = rs.getString("TABLE_NAME");
                    String type = rs.getString("TABLE_TYPE");
                    tables.add(new TableInfo(name, type));
                }
            }

            return new TableListResult(catalog, tables.size(), tables);

        } catch (SQLException ex) {
            log.error("Failed to list tables: {}", ex.getMessage(), ex);
            throw new SchemaDiscoveryException("Failed to list tables: " + ex.getMessage(), ex);
        }
    }

    // -------------------------------------------------------------------------
    // describe_table
    // -------------------------------------------------------------------------

    /**
     * Returns a full structural description of {@code tableName}, including
     * columns, primary keys, nullability, default values, and auto-increment flags.
     *
     * @param tableName the table to describe (validated against metadata)
     * @return {@link TableDescription}
     * @throws SchemaDiscoveryException if the table does not exist or cannot be read
     */
    public TableDescription describeTable(String tableName) {
        validateTableName(tableName);

        try (Connection conn = dataSource.getConnection()) {
            String catalog = conn.getCatalog();
            DatabaseMetaData meta = conn.getMetaData();

            // Resolve the exact (case-corrected) table name from metadata
            String resolvedName = resolveTableName(meta, catalog, tableName);

            // Gather primary-key column names
            Set<String> primaryKeys = new LinkedHashSet<>();
            try (ResultSet pkRs = meta.getPrimaryKeys(catalog, null, resolvedName)) {
                while (pkRs.next()) {
                    primaryKeys.add(pkRs.getString("COLUMN_NAME"));
                }
            }

            // Gather columns
            List<ColumnInfo> columns = new ArrayList<>();
            try (ResultSet colRs = meta.getColumns(catalog, null, resolvedName, "%")) {
                while (colRs.next()) {
                    int ordinal    = colRs.getInt("ORDINAL_POSITION");
                    String colName = colRs.getString("COLUMN_NAME");
                    String typeName= colRs.getString("TYPE_NAME");
                    int size       = colRs.getInt("COLUMN_SIZE");
                    boolean nullable = colRs.getInt("NULLABLE") == DatabaseMetaData.columnNullable;
                    String defVal  = colRs.getString("COLUMN_DEF");
                    // IS_AUTOINCREMENT is a standard JDBC 4 column
                    String autoInc = colRs.getString("IS_AUTOINCREMENT");
                    boolean isAutoIncrement = "YES".equalsIgnoreCase(autoInc);
                    boolean isPk   = primaryKeys.contains(colName);

                    columns.add(new ColumnInfo(ordinal, colName, typeName, size, nullable,
                            defVal, isPk, isAutoIncrement));
                }
            }

            if (columns.isEmpty()) {
                throw new SchemaDiscoveryException(
                        "Table '" + tableName + "' was not found in database '" + catalog + "'.");
            }

            return new TableDescription(resolvedName, columns.size(), columns);

        } catch (SchemaDiscoveryException ex) {
            throw ex;
        } catch (SQLException ex) {
            log.error("Failed to describe table '{}': {}", tableName, ex.getMessage(), ex);
            throw new SchemaDiscoveryException(
                    "Failed to describe table '" + tableName + "': " + ex.getMessage(), ex);
        }
    }

    // -------------------------------------------------------------------------
    // get_table_stats
    // -------------------------------------------------------------------------

    /**
     * Returns approximate storage statistics for {@code tableName} from
     * {@code information_schema.TABLES}.
     *
     * @param tableName the table to inspect (validated against metadata)
     * @return {@link TableStats} with engine, row count, and size information
     */
    public TableStats getTableStats(String tableName) {
        validateTableName(tableName);

        // SQL uses a parameterised placeholder – tableName is validated beforehand.
        final String sql = """
                SELECT ENGINE,
                       COALESCE(TABLE_ROWS, 0)        AS TABLE_ROWS,
                       COALESCE(DATA_LENGTH, 0)       AS DATA_LENGTH,
                       COALESCE(INDEX_LENGTH, 0)      AS INDEX_LENGTH
                FROM   information_schema.TABLES
                WHERE  TABLE_SCHEMA = DATABASE()
                  AND  TABLE_NAME   = ?
                """;

        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, tableName);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SchemaDiscoveryException(
                            "Table '" + tableName + "' was not found in the current database.");
                }
                String engine = rs.getString("ENGINE");
                long rows     = rs.getLong("TABLE_ROWS");
                long data     = rs.getLong("DATA_LENGTH");
                long index    = rs.getLong("INDEX_LENGTH");

                return new TableStats(
                        tableName,
                        engine,
                        rows,
                        data,
                        index,
                        "Row count and sizes are approximate values from information_schema.TABLES."
                );
            }

        } catch (SchemaDiscoveryException ex) {
            throw ex;
        } catch (SQLException ex) {
            log.error("Failed to get stats for table '{}': {}", tableName, ex.getMessage(), ex);
            throw new SchemaDiscoveryException(
                    "Failed to get stats for table '" + tableName + "': " + ex.getMessage(), ex);
        }
    }

    // -------------------------------------------------------------------------
    // list_relationships
    // -------------------------------------------------------------------------

    /**
     * Returns foreign-key relationships for the entire database (when
     * {@code tableName} is {@code null} or blank) or for a single table.
     *
     * <p>When a table name is provided, relationships where that table is either
     * the source or the referenced side are included.
     *
     * @param tableName optional table name filter
     * @return {@link RelationshipResult}
     */
    public RelationshipResult listRelationships(String tableName) {
        boolean filtered = tableName != null && !tableName.isBlank();
        if (filtered) {
            validateTableName(tableName);
        }

        try (Connection conn = dataSource.getConnection()) {
            String catalog = conn.getCatalog();
            DatabaseMetaData meta = conn.getMetaData();

            List<ForeignKeyInfo> relationships = new ArrayList<>();
            String scope;

            if (filtered) {
                String resolved = resolveTableName(meta, catalog, tableName);
                scope = "Table: " + resolved;

                // FKs exported FROM resolved (resolved is the referenced/parent side)
                collectExportedKeys(meta, catalog, resolved, relationships);
                // FKs imported INTO resolved (resolved is the source/child side)
                collectImportedKeys(meta, catalog, resolved, relationships);

                // De-duplicate by constraintName
                deduplicateByConstraint(relationships);
            } else {
                scope = "Database: " + catalog;
                // Iterate all tables and collect imported keys (avoids duplicates from exportedKeys)
                try (ResultSet tableRs = meta.getTables(catalog, null, "%", VISIBLE_TABLE_TYPES)) {
                    while (tableRs.next()) {
                        String tbl = tableRs.getString("TABLE_NAME");
                        collectImportedKeys(meta, catalog, tbl, relationships);
                    }
                }
            }

            return new RelationshipResult(scope, relationships.size(), relationships);

        } catch (SchemaDiscoveryException ex) {
            throw ex;
        } catch (SQLException ex) {
            log.error("Failed to list relationships: {}", ex.getMessage(), ex);
            throw new SchemaDiscoveryException("Failed to list relationships: " + ex.getMessage(), ex);
        }
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /**
     * Validates that {@code tableName} contains only alphanumeric characters,
     * underscores, and dollar signs – rejecting any injection attempts.
     */
    private void validateTableName(String tableName) {
        if (tableName == null || tableName.isBlank()) {
            throw new SchemaDiscoveryException("Table name must not be blank.");
        }
        if (!tableName.matches("[A-Za-z0-9_$]+")) {
            throw new SchemaDiscoveryException(
                    "Invalid table name '" + tableName + "'. Only alphanumeric characters, underscores, " +
                    "and dollar signs are allowed.");
        }
    }

    /**
     * Looks up the case-exact table name from the JDBC metadata catalog.
     * Throws {@link SchemaDiscoveryException} when the table does not exist.
     */
    private String resolveTableName(DatabaseMetaData meta, String catalog, String tableName)
            throws SQLException {
        try (ResultSet rs = meta.getTables(catalog, null, tableName, VISIBLE_TABLE_TYPES)) {
            if (rs.next()) {
                return rs.getString("TABLE_NAME");
            }
        }
        throw new SchemaDiscoveryException(
                "Table '" + tableName + "' does not exist in database '" + catalog + "'.");
    }

    /** Populates {@code target} with foreign keys imported into {@code tableName} (child side). */
    private void collectImportedKeys(DatabaseMetaData meta, String catalog,
                                     String tableName, List<ForeignKeyInfo> target)
            throws SQLException {
        try (ResultSet rs = meta.getImportedKeys(catalog, null, tableName)) {
            while (rs.next()) {
                target.add(mapForeignKey(rs));
            }
        }
    }

    /** Populates {@code target} with foreign keys exported from {@code tableName} (parent side). */
    private void collectExportedKeys(DatabaseMetaData meta, String catalog,
                                     String tableName, List<ForeignKeyInfo> target)
            throws SQLException {
        try (ResultSet rs = meta.getExportedKeys(catalog, null, tableName)) {
            while (rs.next()) {
                target.add(mapForeignKey(rs));
            }
        }
    }

    private ForeignKeyInfo mapForeignKey(ResultSet rs) throws SQLException {
        return new ForeignKeyInfo(
                rs.getString("FK_NAME"),
                rs.getString("FKTABLE_NAME"),
                rs.getString("FKCOLUMN_NAME"),
                rs.getString("PKTABLE_NAME"),
                rs.getString("PKCOLUMN_NAME")
        );
    }

    /** Removes duplicate FK entries (same constraintName) that may arise when combining
     *  imported + exported key calls for the same table. */
    private void deduplicateByConstraint(List<ForeignKeyInfo> list) {
        Set<String> seen = new LinkedHashSet<>();
        list.removeIf(fk -> {
            String key = fk.constraintName() + "|" + fk.sourceTable() + "|" + fk.sourceColumn();
            return !seen.add(key);
        });
    }

    // -------------------------------------------------------------------------
    // Exception type
    // -------------------------------------------------------------------------

    /**
     * Unchecked exception thrown when schema discovery fails.
     */
    public static class SchemaDiscoveryException extends RuntimeException {
        public SchemaDiscoveryException(String message) {
            super(message);
        }
        public SchemaDiscoveryException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
