package com.smartdb.mcp.service;

import com.smartdb.mcp.model.DatabaseConnectionStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

/**
 * Provides database connectivity validation and metadata inspection.
 */
@Service
public class DatabaseService {

    private static final Logger log = LoggerFactory.getLogger(DatabaseService.class);
    private static final int VALIDATION_TIMEOUT_SECONDS = 5;

    private final DataSource dataSource;

    public DatabaseService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /**
     * Obtains a JDBC connection from the configured {@link DataSource}, validates it,
     * and returns structured database metadata or a graceful failure status.
     *
     * @return structured database connection status
     */
    public DatabaseConnectionStatus testConnection() {
        try (Connection connection = dataSource.getConnection()) {
            if (!connection.isValid(VALIDATION_TIMEOUT_SECONDS)) {
                return new DatabaseConnectionStatus(
                        false,
                        null,
                        null,
                        null,
                        "Database connection validation failed."
                );
            }

            DatabaseMetaData metaData = connection.getMetaData();
            String product = metaData.getDatabaseProductName();
            String version = metaData.getDatabaseProductVersion();
            String databaseName = connection.getCatalog();

            return new DatabaseConnectionStatus(
                    true,
                    product,
                    version,
                    databaseName,
                    "Successfully connected to the database."
            );
        } catch (SQLException ex) {
            log.warn("Database connection check failed: {}", ex.getMessage());
            return new DatabaseConnectionStatus(
                    false,
                    null,
                    null,
                    null,
                    "Database connection failed: " + ex.getMessage()
            );
        }
    }
}
