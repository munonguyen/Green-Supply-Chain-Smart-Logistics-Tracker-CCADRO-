package com.ccadro.asset.controller;

import java.util.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.asset.dto.request.ContainerNoteRequest;
import com.ccadro.asset.dto.response.ContainerNoteResponse;
import com.ccadro.asset.service.ContainerDispatchNoteApplicationService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/assets/containers/{code}/dispatch-notes")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
public class ContainerDispatchNoteController {
    private final ContainerDispatchNoteApplicationService application;

    @GetMapping
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<List<ContainerNoteResponse>> list(
            @PathVariable String code, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(application.list(code, caller));
    }

    @PostMapping
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerNoteResponse> create(
            @PathVariable String code,
            @Valid @RequestBody ContainerNoteRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Đã ghi nhận cập nhật điều hành", application.create(code, request, caller));
    }
}
