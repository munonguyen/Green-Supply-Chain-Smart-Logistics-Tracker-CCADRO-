package com.ccadro.identity.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.service.SystemStatusService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/health")
public class SystemStatusController {
    private final SystemStatusService service;

    @GetMapping
    public ResponseEntity<Map<String, Object>> checkHealth() {
        var result = service.checkHealth();
        return ResponseEntity.status("UP".equals(result.get("status")) ? 200 : 503)
                .body(result);
    }
}
