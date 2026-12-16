package com.ccadro.identity.controller;

import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.dto.ApiResponse;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.service.SystemDataInventoryService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/system")
@PreAuthorize(IdentityAccess.ADMIN)
public class AdminDataController {
    private final SystemDataInventoryService service;

    @GetMapping("/data")
    public ApiResponse<Map<String, Object>> inventory() {
        return ApiResponse.success(service.inventory());
    }
}
