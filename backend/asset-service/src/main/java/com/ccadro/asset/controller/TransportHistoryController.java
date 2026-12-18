package com.ccadro.asset.controller;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.asset.service.TransportHistoryService;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequestMapping("/api/v1/assets")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class TransportHistoryController {

    TransportHistoryService history;

    @GetMapping("/containers/{code}/transport-history")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<TransportHistoryService.History> container(
            @PathVariable String code,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "") String q) {
        return ApiResponse.success(history.container(code, page, q));
    }

    @GetMapping("/drivers/{id}/transport-history")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<TransportHistoryService.History> driver(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "") String q) {
        return ApiResponse.success(history.driver(id, page, q));
    }

    @GetMapping("/staff-drivers/{id}/transport-history")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<TransportHistoryService.History> staffDriver(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "") String q) {
        return ApiResponse.success(history.staffDriver(id, page, q));
    }
}
