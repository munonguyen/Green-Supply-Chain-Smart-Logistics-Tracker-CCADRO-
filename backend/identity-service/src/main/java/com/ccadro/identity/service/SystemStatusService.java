package com.ccadro.identity.service;

import java.time.Instant;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SystemStatusService {

    JdbcTemplate jdbcTemplate;

    public Map<String, Object> checkHealth() {
        String databaseVersion;
        String status;
        try {
            databaseVersion = jdbcTemplate.queryForObject(
                    "SELECT CONCAT(VERSION(),' SRID=',ST_SRID(ST_SRID(POINT(106.7,10.8),4326)))", String.class);
            status = "UP";
        } catch (Exception e) {
            databaseVersion = "UNAVAILABLE";
            status = "DOWN";
        }

        return Map.of(
                "status",
                status,
                "service",
                "identity-service",
                "version",
                "0.1.0-SNAPSHOT",
                "timestamp",
                Instant.now().toString(),
                "databaseVersion",
                databaseVersion,
                "spatialEngine",
                "MySQL Spatial",
                "dependencies",
                Map.of("mysqlSpatial", status));
    }
}
