package com.smartdb.mcp.service;

import com.smartdb.mcp.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import javax.sql.DataSource;
import java.sql.*;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SchemaDiscoveryServiceTest {

    @Mock private DataSource dataSource;
    @Mock private Connection connection;
    @Mock private DatabaseMetaData metaData;

    private SchemaDiscoveryService service;

    @BeforeEach
    void setup() {
        service = new SchemaDiscoveryService(dataSource);
    }

    // =========================================================================
    // list_tables
    // =========================================================================
    @Nested
    class ListTables {

        @Test
        void returnsTablesFromCurrentCatalog() throws SQLException {
            ResultSet tableRs = buildTableResultSet(
                    List.of("orders", "customers"),
                    List.of("TABLE",  "TABLE")
            );
            when(dataSource.getConnection()).thenReturn(connection);
            when(connection.getCatalog()).thenReturn("shopdb");
            when(connection.getMetaData()).thenReturn(metaData);
            when(metaData.getTables(eq("shopdb"), isNull(), eq("%"), any())).thenReturn(tableRs);

            TableListResult result = service.listTables();

            assertThat(result.databaseName()).isEqualTo("shopdb");
            assertThat(result.tableCount()).isEqualTo(2);
            assertThat(result.tables()).extracting(TableInfo::tableName)
                    .containsExactly("orders", "customers");
        }

        @Test
        void returnsEmptyListWhenNoTablesExist() throws SQLException {
            ResultSet emptyRs = buildTableResultSet(List.of(), List.of());
            when(dataSource.getConnection()).thenReturn(connection);
            when(connection.getCatalog()).thenReturn("emptydb");
            when(connection.getMetaData()).thenReturn(metaData);
            when(metaData.getTables(eq("emptydb"), isNull(), eq("%"), any())).thenReturn(emptyRs);

            TableListResult result = service.listTables();

            assertThat(result.tableCount()).isZero();
            assertThat(result.tables()).isEmpty();
        }

        @Test
        void throwsSchemaDiscoveryExceptionOnSqlError() throws SQLException {
            when(dataSource.getConnection()).thenThrow(new SQLException("connection refused"));

            assertThatThrownBy(() -> service.listTables())
                    .isInstanceOf(SchemaDiscoveryService.SchemaDiscoveryException.class)
                    .hasMessageContaining("connection refused");
        }
    }

    // =========================================================================
    // describe_table
    // =========================================================================
    @Nested
    class DescribeTable {

        @Test
        void returnsColumnDetailsForExistingTable() throws SQLException {
            setupConnectionAndMeta("mydb");

            // resolveTableName
            ResultSet resolveRs = buildTableResultSet(List.of("users"), List.of("TABLE"));
            when(metaData.getTables(eq("mydb"), isNull(), eq("users"), any())).thenReturn(resolveRs);

            // primary keys
            ResultSet pkRs = buildPrimaryKeyResultSet(List.of("id"));
            when(metaData.getPrimaryKeys(eq("mydb"), isNull(), eq("users"))).thenReturn(pkRs);

            // columns
            ResultSet colRs = buildColumnResultSet(
                    List.of(
                            new ColRow(1, "id",   "INT",     11, false, null, "YES"),
                            new ColRow(2, "name", "VARCHAR", 255, true, null, "NO")
                    )
            );
            when(metaData.getColumns(eq("mydb"), isNull(), eq("users"), eq("%"))).thenReturn(colRs);

            TableDescription desc = service.describeTable("users");

            assertThat(desc.tableName()).isEqualTo("users");
            assertThat(desc.columnCount()).isEqualTo(2);

            ColumnInfo idCol = desc.columns().get(0);
            assertThat(idCol.columnName()).isEqualTo("id");
            assertThat(idCol.primaryKey()).isTrue();
            assertThat(idCol.autoIncrement()).isTrue();
            assertThat(idCol.nullable()).isFalse();

            ColumnInfo nameCol = desc.columns().get(1);
            assertThat(nameCol.columnName()).isEqualTo("name");
            assertThat(nameCol.primaryKey()).isFalse();
            assertThat(nameCol.nullable()).isTrue();
        }

        @Test
        void throwsWhenTableNotFoundOnResolve() throws SQLException {
            setupConnectionAndMeta("mydb");
            ResultSet emptyRs = buildTableResultSet(List.of(), List.of());
            when(metaData.getTables(eq("mydb"), isNull(), eq("ghost"), any())).thenReturn(emptyRs);

            assertThatThrownBy(() -> service.describeTable("ghost"))
                    .isInstanceOf(SchemaDiscoveryService.SchemaDiscoveryException.class)
                    .hasMessageContaining("ghost");
        }

        @Test
        void throwsOnInvalidTableName() {
            assertThatThrownBy(() -> service.describeTable("bad; DROP TABLE x"))
                    .isInstanceOf(SchemaDiscoveryService.SchemaDiscoveryException.class)
                    .hasMessageContaining("Invalid table name");
        }

        @Test
        void throwsOnBlankTableName() {
            assertThatThrownBy(() -> service.describeTable("  "))
                    .isInstanceOf(SchemaDiscoveryService.SchemaDiscoveryException.class)
                    .hasMessageContaining("must not be blank");
        }
    }

    // =========================================================================
    // get_table_stats
    // =========================================================================
    @Nested
    class GetTableStats {

        @Test
        void returnsStatsForExistingTable() throws SQLException {
            PreparedStatement ps = mock(PreparedStatement.class);
            ResultSet rs = mock(ResultSet.class);

            when(dataSource.getConnection()).thenReturn(connection);
            when(connection.prepareStatement(anyString())).thenReturn(ps);
            when(ps.executeQuery()).thenReturn(rs);
            when(rs.next()).thenReturn(true);
            when(rs.getString("ENGINE")).thenReturn("InnoDB");
            when(rs.getLong("TABLE_ROWS")).thenReturn(1500L);
            when(rs.getLong("DATA_LENGTH")).thenReturn(98304L);
            when(rs.getLong("INDEX_LENGTH")).thenReturn(16384L);

            TableStats stats = service.getTableStats("orders");

            assertThat(stats.tableName()).isEqualTo("orders");
            assertThat(stats.engine()).isEqualTo("InnoDB");
            assertThat(stats.approximateRowCount()).isEqualTo(1500L);
            assertThat(stats.dataSizeBytes()).isEqualTo(98304L);
            assertThat(stats.indexSizeBytes()).isEqualTo(16384L);
            assertThat(stats.note()).containsIgnoringCase("approximate");
        }

        @Test
        void throwsWhenTableNotInInformationSchema() throws SQLException {
            PreparedStatement ps = mock(PreparedStatement.class);
            ResultSet rs = mock(ResultSet.class);

            when(dataSource.getConnection()).thenReturn(connection);
            when(connection.prepareStatement(anyString())).thenReturn(ps);
            when(ps.executeQuery()).thenReturn(rs);
            when(rs.next()).thenReturn(false);

            assertThatThrownBy(() -> service.getTableStats("nonexistent"))
                    .isInstanceOf(SchemaDiscoveryService.SchemaDiscoveryException.class)
                    .hasMessageContaining("nonexistent");
        }

        @Test
        void throwsOnInvalidTableName() {
            assertThatThrownBy(() -> service.getTableStats("../etc/passwd"))
                    .isInstanceOf(SchemaDiscoveryService.SchemaDiscoveryException.class)
                    .hasMessageContaining("Invalid table name");
        }
    }

    // =========================================================================
    // list_relationships
    // =========================================================================
    @Nested
    class ListRelationships {

        @Test
        void returnsAllRelationshipsWhenNoTableNameProvided() throws SQLException {
            setupConnectionAndMeta("shopdb");

            ResultSet tableRs = buildTableResultSet(List.of("orders"), List.of("TABLE"));
            when(metaData.getTables(eq("shopdb"), isNull(), eq("%"), any())).thenReturn(tableRs);

            ResultSet importedKeys = buildForeignKeyResultSet(
                    List.of("fk_order_customer"),
                    List.of("orders"),
                    List.of("customer_id"),
                    List.of("customers"),
                    List.of("id")
            );
            when(metaData.getImportedKeys(eq("shopdb"), isNull(), eq("orders"))).thenReturn(importedKeys);

            RelationshipResult result = service.listRelationships(null);

            assertThat(result.scope()).contains("shopdb");
            assertThat(result.relationshipCount()).isEqualTo(1);
            ForeignKeyInfo fk = result.relationships().get(0);
            assertThat(fk.constraintName()).isEqualTo("fk_order_customer");
            assertThat(fk.sourceTable()).isEqualTo("orders");
            assertThat(fk.referencedTable()).isEqualTo("customers");
        }

        @Test
        void returnsEmptyWhenNoForeignKeys() throws SQLException {
            setupConnectionAndMeta("shopdb");

            ResultSet tableRs = buildTableResultSet(List.of("config"), List.of("TABLE"));
            when(metaData.getTables(eq("shopdb"), isNull(), eq("%"), any())).thenReturn(tableRs);

            // Build the empty ResultSet BEFORE the when() call to avoid UnfinishedStubbingException
            ResultSet emptyFkRs = mock(ResultSet.class);
            when(emptyFkRs.next()).thenReturn(false);
            when(metaData.getImportedKeys(eq("shopdb"), isNull(), eq("config"))).thenReturn(emptyFkRs);

            RelationshipResult result = service.listRelationships(null);

            assertThat(result.relationshipCount()).isZero();
        }

        @Test
        void returnsRelationshipsForSpecificTable() throws SQLException {
            setupConnectionAndMeta("shopdb");

            // resolveTableName
            ResultSet resolveRs = buildTableResultSet(List.of("orders"), List.of("TABLE"));
            when(metaData.getTables(eq("shopdb"), isNull(), eq("orders"), any())).thenReturn(resolveRs);

            ResultSet exportedKeys = buildForeignKeyResultSet(List.of(), List.of(), List.of(), List.of(), List.of());
            when(metaData.getExportedKeys(eq("shopdb"), isNull(), eq("orders"))).thenReturn(exportedKeys);

            ResultSet importedKeys = buildForeignKeyResultSet(
                    List.of("fk_order_customer"),
                    List.of("orders"),
                    List.of("customer_id"),
                    List.of("customers"),
                    List.of("id")
            );
            when(metaData.getImportedKeys(eq("shopdb"), isNull(), eq("orders"))).thenReturn(importedKeys);

            RelationshipResult result = service.listRelationships("orders");

            assertThat(result.scope()).contains("orders");
            assertThat(result.relationshipCount()).isEqualTo(1);
        }

        @Test
        void throwsOnInvalidTableNameFilter() {
            assertThatThrownBy(() -> service.listRelationships("bad-name!"))
                    .isInstanceOf(SchemaDiscoveryService.SchemaDiscoveryException.class)
                    .hasMessageContaining("Invalid table name");
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void setupConnectionAndMeta(String catalog) throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getCatalog()).thenReturn(catalog);
        when(connection.getMetaData()).thenReturn(metaData);
    }

    private ResultSet buildTableResultSet(List<String> names, List<String> types) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        if (names.isEmpty()) {
            when(rs.next()).thenReturn(false);
        } else {
            // Build the Boolean varargs array: [true, true, ..., false]
            Boolean first = true;
            Boolean[] rest = new Boolean[names.size()]; // rest[last] = false, others = true
            for (int i = 0; i < names.size() - 1; i++) rest[i] = true;
            rest[names.size() - 1] = false;
            when(rs.next()).thenReturn(first, rest);

            String firstName = names.get(0);
            String[] restNames = names.subList(1, names.size()).toArray(new String[0]);
            String firstType = types.get(0);
            String[] restTypes = types.subList(1, types.size()).toArray(new String[0]);
            when(rs.getString("TABLE_NAME")).thenReturn(firstName, restNames);
            when(rs.getString("TABLE_TYPE")).thenReturn(firstType, restTypes);
        }
        return rs;
    }

    private ResultSet buildPrimaryKeyResultSet(List<String> pkCols) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        if (pkCols.isEmpty()) {
            when(rs.next()).thenReturn(false);
        } else {
            Boolean[] nexts = new Boolean[pkCols.size() + 1];
            for (int i = 0; i < pkCols.size(); i++) nexts[i] = true;
            nexts[pkCols.size()] = false;
            when(rs.next()).thenReturn(nexts[0], java.util.Arrays.copyOfRange(nexts, 1, nexts.length));

            String[] colArr = pkCols.toArray(new String[0]);
            when(rs.getString("COLUMN_NAME")).thenReturn(colArr[0],
                    java.util.Arrays.copyOfRange(colArr, 1, colArr.length));
        }
        return rs;
    }

    record ColRow(int ordinal, String name, String type, int size, boolean nullable,
                  String defVal, String autoInc) {}

    private ResultSet buildColumnResultSet(List<ColRow> cols) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        if (cols.isEmpty()) {
            when(rs.next()).thenReturn(false);
        } else {
            Boolean[] nexts = new Boolean[cols.size() + 1];
            for (int i = 0; i < cols.size(); i++) nexts[i] = true;
            nexts[cols.size()] = false;
            when(rs.next()).thenReturn(nexts[0], java.util.Arrays.copyOfRange(nexts, 1, nexts.length));

            Integer[] ordinals = cols.stream().map(ColRow::ordinal).toArray(Integer[]::new);
            String[]  names    = cols.stream().map(ColRow::name).toArray(String[]::new);
            String[]  types    = cols.stream().map(ColRow::type).toArray(String[]::new);
            Integer[] sizes    = cols.stream().map(ColRow::size).toArray(Integer[]::new);
            Integer[] nulls    = cols.stream()
                    .map(c -> c.nullable() ? DatabaseMetaData.columnNullable : DatabaseMetaData.columnNoNulls)
                    .toArray(Integer[]::new);
            String[]  defs     = cols.stream().map(ColRow::defVal).toArray(String[]::new);
            String[]  autoIncs = cols.stream().map(ColRow::autoInc).toArray(String[]::new);

            when(rs.getInt("ORDINAL_POSITION")).thenReturn(ordinals[0],
                    java.util.Arrays.copyOfRange(ordinals, 1, ordinals.length));
            when(rs.getString("COLUMN_NAME")).thenReturn(names[0],
                    java.util.Arrays.copyOfRange(names, 1, names.length));
            when(rs.getString("TYPE_NAME")).thenReturn(types[0],
                    java.util.Arrays.copyOfRange(types, 1, types.length));
            when(rs.getInt("COLUMN_SIZE")).thenReturn(sizes[0],
                    java.util.Arrays.copyOfRange(sizes, 1, sizes.length));
            when(rs.getInt("NULLABLE")).thenReturn(nulls[0],
                    java.util.Arrays.copyOfRange(nulls, 1, nulls.length));
            when(rs.getString("COLUMN_DEF")).thenReturn(defs[0],
                    java.util.Arrays.copyOfRange(defs, 1, defs.length));
            when(rs.getString("IS_AUTOINCREMENT")).thenReturn(autoIncs[0],
                    java.util.Arrays.copyOfRange(autoIncs, 1, autoIncs.length));
        }
        return rs;
    }

    private ResultSet buildForeignKeyResultSet(List<String> constraints,
                                               List<String> fkTables, List<String> fkCols,
                                               List<String> pkTables, List<String> pkCols)
            throws SQLException {
        // Create the mock BEFORE entering any when() chain to avoid UnfinishedStubbingException
        ResultSet rs = mock(ResultSet.class);
        if (constraints.isEmpty()) {
            when(rs.next()).thenReturn(false);
        } else {
            Boolean first = true;
            Boolean[] rest = new Boolean[constraints.size()];
            for (int i = 0; i < constraints.size() - 1; i++) rest[i] = true;
            rest[constraints.size() - 1] = false;
            when(rs.next()).thenReturn(first, rest);

            String firstC  = constraints.get(0);
            String[] restC = constraints.subList(1, constraints.size()).toArray(new String[0]);
            String firstFt  = fkTables.get(0);
            String[] restFt = fkTables.subList(1, fkTables.size()).toArray(new String[0]);
            String firstFc  = fkCols.get(0);
            String[] restFc = fkCols.subList(1, fkCols.size()).toArray(new String[0]);
            String firstPt  = pkTables.get(0);
            String[] restPt = pkTables.subList(1, pkTables.size()).toArray(new String[0]);
            String firstPc  = pkCols.get(0);
            String[] restPc = pkCols.subList(1, pkCols.size()).toArray(new String[0]);

            when(rs.getString("FK_NAME")).thenReturn(firstC, restC);
            when(rs.getString("FKTABLE_NAME")).thenReturn(firstFt, restFt);
            when(rs.getString("FKCOLUMN_NAME")).thenReturn(firstFc, restFc);
            when(rs.getString("PKTABLE_NAME")).thenReturn(firstPt, restPt);
            when(rs.getString("PKCOLUMN_NAME")).thenReturn(firstPc, restPc);
        }
        return rs;
    }
}
