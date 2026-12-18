package com.ccadro.asset.controller;

import java.util.*;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.asset.dto.request.ContainerProfileUpdateRequest;
import com.ccadro.asset.dto.response.ContainerResponse;
import com.ccadro.asset.service.ContainerProfileApplicationService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/api/v1/assets/containers")
@RequiredArgsConstructor
@Slf4j
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ContainerProfileController {
    ContainerProfileApplicationService application;

    @PutMapping("/{code}/profile")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerResponse> update(
            @PathVariable String code,
            @Valid @RequestBody ContainerProfileUpdateRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Đã lưu hồ sơ container", application.update(code, request, caller));
    }
}
