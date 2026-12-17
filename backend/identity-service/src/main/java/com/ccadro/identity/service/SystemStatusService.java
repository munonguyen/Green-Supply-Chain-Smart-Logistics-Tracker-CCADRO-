package com.ccadro.identity.service;

import java.time.Instant;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.ccadro.identity.dto.response.SystemHealthResponse;
import com.ccadro.identity.repository.custom.SystemStatusRepositoryCustom;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SystemStatusService {
    private final SystemStatusRepositoryCustom queries;

    public SystemHealthResponse checkHealth() {
        String databaseVersion;
        String status;
        try {
            databaseVersion = queries.findCheckhealth();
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
