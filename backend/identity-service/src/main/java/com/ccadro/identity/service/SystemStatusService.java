package com.ccadro.identity.service;

import java.time.Instant;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SystemStatusService {

    private final JdbcTemplate jdbcTemplate;

    public record HealthStatusResult(boolean healthy, Map<String, Object> body) {}

    public HealthStatusResult checkHealth() {
        String databaseVersion;
        String status;
        try {
            databaseVersion = jdbcTemplate.queryForObject(
                    "SELECT CONCAT(VERSION(),' SRID=',ST_SRID(ST_SRID(POINT(106.7,10.8),4326)))",
                    String.class);
            status = "UP";
        } catch (Exception ex) {
            databaseVersion = "UNAVAILABLE";
            status = "DOWN";
        }

        Map<String, Object> body = Map.of(
                "status", status,
                "service", "identity-service",
                "version", "0.1.0-SNAPSHOT",
                "timestamp", Instant.now().toString(),
                "databaseVersion", databaseVersion,
                "spatialEngine", "MySQL Spatial",
                "dependencies", Map.of("mysqlSpatial", status));
        return new HealthStatusResult("UP".equals(status), body);
    }
}
