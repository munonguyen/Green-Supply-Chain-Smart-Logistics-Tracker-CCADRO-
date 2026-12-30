package com.ccadro.identity.controller;

import com.ccadro.identity.service.SystemStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/health")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(name = "System Health", description = "CCADRO system and module health checks")
public class SystemStatusController {

    SystemStatusService systemStatusService;

    @GetMapping
    @Operation(
            summary = "CCADRO Health and Capabilities",
            description = "Verifies DB, MySQL Spatial version, and modular monolith status")
    public ResponseEntity<Map<String, Object>> checkHealth() {
        SystemStatusService.HealthStatusResult result = systemStatusService.checkHealth();
        return ResponseEntity.status(result.healthy() ? 200 : 503).body(result.body());
    }
}
