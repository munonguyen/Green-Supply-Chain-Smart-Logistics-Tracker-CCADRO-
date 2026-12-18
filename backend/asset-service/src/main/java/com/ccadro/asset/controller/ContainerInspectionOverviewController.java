package com.ccadro.asset.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.asset.dto.response.ContainerSafetyInspectionResponse.Summary;
import com.ccadro.asset.service.ContainerSafetyInspectionService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequestMapping("/api/v1/assets/container-inspections")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ContainerInspectionOverviewController {
    ContainerSafetyInspectionService service;

    @GetMapping
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<List<Summary>> overview(@AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(service.overview(caller.scope()));
    }
}
