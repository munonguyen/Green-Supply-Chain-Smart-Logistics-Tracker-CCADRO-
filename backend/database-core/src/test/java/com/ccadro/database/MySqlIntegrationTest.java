package com.ccadro.database;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import com.ccadro.database.utils.SqlValues;

@EnabledIfEnvironmentVariable(named = "MYSQL_TEST_URL", matches = ".+")
class MySqlIntegrationTest {
    @Test
    void realConnectorPreservesMoneyMicrosecondsAndDuplicateRowCounts() throws Exception {
        var source = new DriverManagerDataSource(
                System.getenv("MYSQL_TEST_URL"),
                System.getenv("MYSQL_TEST_USER"),
                System.getenv("MYSQL_TEST_PASSWORD"));
        try (var connection = new MySqlDataSource(source).getConnection()) {
            connection
                    .createStatement()
                    .execute("CREATE TEMPORARY TABLE verdant_types(id CHAR(36) PRIMARY KEY,observed"
                            + " DATETIME(6),amount DECIMAL(19,2))");
            UUID id = UUID.randomUUID();
            Instant when = Instant.parse("2040-01-02T03:04:05.123456Z");
            try (var insert = connection.prepareStatement(
                    "INSERT INTO verdant_types VALUES(?,?,?) ON DUPLICATE KEY UPDATE id=id")) {
                insert.setObject(1, id);
                insert.setObject(2, when);
                insert.setBigDecimal(3, new BigDecimal("9007199254740993.17"));
                assertEquals(1, insert.executeUpdate());
                assertEquals(0, insert.executeUpdate(), "Duplicate no-op must not create a second inbox delivery");
            }
            try (var row = connection.createStatement().executeQuery("SELECT * FROM verdant_types")) {
                assertTrue(row.next());
                assertEquals(id, SqlValues.uuid(row, "id"));
                assertEquals(when, row.getTimestamp("observed").toInstant());
                assertEquals(new BigDecimal("9007199254740993.17"), row.getBigDecimal("amount"));
            }
        }
    }

    @Test
    void geographicAxesAndRoadLengthUseWgs84Meters() throws Exception {
        try (var connection = DriverManager.getConnection(
                        System.getenv("MYSQL_TEST_URL"),
                        System.getenv("MYSQL_TEST_USER"),
                        System.getenv("MYSQL_TEST_PASSWORD"));
                var query = connection.createStatement()) {
            try (var row = query.executeQuery("SELECT"
                    + " ST_Longitude(ST_SRID(POINT(106.7,10.8),4326)),ST_Latitude(ST_SRID(POINT(106.7,10.8),4326)),ST_Length(ST_GeomFromText('LINESTRING(106.7"
                    + " 10.8,106.71 10.81)',4326,'axis-order=long-lat'))")) {
                assertTrue(row.next());
                assertEquals(106.7, row.getDouble(1), 1e-10);
                assertEquals(10.8, row.getDouble(2), 1e-10);
                assertEquals(1555.448, row.getDouble(3), 0.01);
            }
        }
    }
}
