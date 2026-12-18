package com.ccadro.identity.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.response.SystemHealthResponse;
import com.ccadro.identity.service.SystemStatusService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/health")
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class SystemStatusController {
    SystemStatusService service;

    @GetMapping
    public ResponseEntity<SystemHealthResponse> checkHealth() {
        var result = service.checkHealth();
        return ResponseEntity.status(result.httpStatusCode()).body(result);
    }
}
