package com.smartdb.mcp.service;

import com.smartdb.mcp.model.DatabaseConnectionStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DatabaseServiceTest {

    @Mock
    private DataSource dataSource;

    @Mock
    private Connection connection;

    @Mock
    private DatabaseMetaData metaData;

    @Test
    void testConnectionReturnsConnectedStatusWhenValid() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(5)).thenReturn(true);
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getDatabaseProductName()).thenReturn("MySQL");
        when(metaData.getDatabaseProductVersion()).thenReturn("8.0.36");
        when(connection.getCatalog()).thenReturn("smartdb");

        DatabaseService service = new DatabaseService(dataSource);
        DatabaseConnectionStatus status = service.testConnection();

        assertThat(status.connected()).isTrue();
        assertThat(status.databaseProduct()).isEqualTo("MySQL");
        assertThat(status.databaseVersion()).isEqualTo("8.0.36");
        assertThat(status.databaseName()).isEqualTo("smartdb");
        assertThat(status.message()).contains("Successfully connected");
        verify(connection).close();
    }

    @Test
    void testConnectionReturnsFailureWhenConnectionInvalid() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(5)).thenReturn(false);

        DatabaseService service = new DatabaseService(dataSource);
        DatabaseConnectionStatus status = service.testConnection();

        assertThat(status.connected()).isFalse();
        assertThat(status.databaseProduct()).isNull();
        assertThat(status.message()).contains("validation failed");
        verify(connection).close();
    }

    @Test
    void testConnectionHandlesSqlExceptionGracefully() throws SQLException {
        when(dataSource.getConnection()).thenThrow(new SQLException("Communications link failure"));

        DatabaseService service = new DatabaseService(dataSource);
        DatabaseConnectionStatus status = service.testConnection();

        assertThat(status.connected()).isFalse();
        assertThat(status.databaseProduct()).isNull();
        assertThat(status.databaseVersion()).isNull();
        assertThat(status.databaseName()).isNull();
        assertThat(status.message()).contains("Communications link failure");
    }
}
