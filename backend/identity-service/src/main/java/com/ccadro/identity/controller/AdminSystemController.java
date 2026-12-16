package com.ccadro.identity.controller;

import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.service.SystemHealthService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/system")
@PreAuthorize(IdentityAccess.ADMIN)
public class AdminSystemController {
    private final SystemHealthService service;

    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health() {
        return ApiResponse.success(service.health());
    }
}
