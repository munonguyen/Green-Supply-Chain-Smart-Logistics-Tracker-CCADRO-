package com.ccadro.asset.controller;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.asset.dto.request.ContainerControlRoundRequest;
import com.ccadro.asset.dto.request.ContainerControlStageRequest;
import com.ccadro.asset.dto.response.ContainerControlResponse;
import com.ccadro.asset.service.ContainerControlService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequestMapping("/api/v1/assets/containers/{containerCode}/control")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ContainerControlController {
    ContainerControlService service;

    @GetMapping
    @PreAuthorize(ServicePermissions.FLEET_CUSTOMER_READ)
    public ApiResponse<ContainerControlResponse> get(
            @PathVariable String containerCode, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.get(containerCode, caller.scope()));
    }

    @PostMapping("/rounds")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerControlResponse> start(
            @PathVariable String containerCode,
            @RequestBody @Valid ContainerControlRoundRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Đã mở đợt kiểm soát", service.start(containerCode, request, caller.username(), caller.scope()));
    }

    @PostMapping("/stages/{stage}")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerControlResponse> complete(
            @PathVariable String containerCode,
            @PathVariable String stage,
            @RequestBody @Valid ContainerControlStageRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Đã lưu xác nhận giai đoạn",
                service.complete(containerCode, stage, request, caller.username(), caller.scope()));
    }
}
