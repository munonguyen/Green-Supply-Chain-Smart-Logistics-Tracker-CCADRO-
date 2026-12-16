package com.ccadro.identity.service;

import java.time.Instant;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.ccadro.identity.dto.response.SystemHealthResponse;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SystemStatusService {

    JdbcTemplate jdbcTemplate;

    public SystemHealthResponse checkHealth() {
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

        return new SystemHealthResponse(
                status,
                "identity-service",
                "0.1.0-SNAPSHOT",
                Instant.now().toString(),
                databaseVersion,
                "MySQL Spatial",
                Map.of("mysqlSpatial", status));
    }
}
