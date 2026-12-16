package com.ccadro.asset.controller;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.asset.dto.request.ContainerSafetyInspectionRequest;
import com.ccadro.asset.dto.response.ContainerSafetyInspectionResponse;
import com.ccadro.asset.service.ContainerSafetyInspectionService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/assets/containers/{containerCode}/safety-inspections")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
public class ContainerSafetyInspectionController {
    private final ContainerSafetyInspectionService service;

    @GetMapping
    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public ApiResponse<ContainerSafetyInspectionResponse> get(
            @PathVariable String containerCode, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.get(containerCode, caller.scope()));
    }

    @PostMapping
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerSafetyInspectionResponse> submit(
            @PathVariable String containerCode,
            @RequestBody @Valid ContainerSafetyInspectionRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Đã lưu biên bản kiểm tra container",
                service.submit(containerCode, request, caller.username(), caller.scope()));
    }
}
