package com.ccadro.identity.dto.response;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnore;

public record SystemHealthResponse(
        String status,
        String service,
        String version,
        String timestamp,
        String databaseVersion,
        String spatialEngine,
        Map<String, String> dependencies) {
    @JsonIgnore
    public int httpStatusCode() {
        return "UP".equals(status) ? 200 : 503;
    }
}
