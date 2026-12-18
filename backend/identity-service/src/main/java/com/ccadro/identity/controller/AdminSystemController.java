package com.ccadro.identity.controller;

import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.service.SystemHealthService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import reactor.core.publisher.Mono;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/system")
@PreAuthorize(IdentityAccess.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AdminSystemController {
    SystemHealthService service;

    @GetMapping("/health")
    public Mono<ApiResponse<Map<String, Object>>> health() {
        return service.health().map(ApiResponse::success);
    }
}
