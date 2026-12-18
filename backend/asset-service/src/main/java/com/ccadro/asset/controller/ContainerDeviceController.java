package com.ccadro.asset.controller;

import java.util.*;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.asset.dto.ApiResponse;
import com.ccadro.asset.service.ContainerDeviceService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ContainerDeviceController {
    ContainerDeviceService devices;

    @GetMapping("/api/v1/assets/containers/{code}/device-connection")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerDeviceService.State> get(@PathVariable String code) {
        return ApiResponse.success(devices.state(code));
    }

    @PutMapping("/api/v1/assets/containers/{code}/device-connection")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerDeviceService.Configured> configure(
            @PathVariable String code,
            @Valid @RequestBody ContainerDeviceService.Configure request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Đã cấu hình cổng nhận GPS. Thiết bị cần gửi gói tin để xác nhận kết nối.",
                devices.configure(code, request, caller.username()));
    }

    @PostMapping("/api/v1/assets/containers/{code}/device-connection/link-trip")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerDeviceService.State> link(
            @PathVariable String code,
            @Valid @RequestBody ContainerDeviceService.LinkTrip request,
            @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success(
                "Đã đối soát liên kết container với chuyến và tuyến",
                devices.linkTrip(code, request, caller.username()));
    }

    @DeleteMapping("/api/v1/assets/containers/{code}/device-connection")
    @PreAuthorize(ServicePermissions.FLEET_OPERATIONS)
    public ApiResponse<ContainerDeviceService.State> disable(
            @PathVariable String code, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.success("Đã thu hồi khóa thiết bị", devices.disable(code, caller.username()));
    }

    @PostMapping("/api/v1/assets/device-ingest/{deviceId}")
    @PreAuthorize(ServicePermissions.PUBLIC)
    public ApiResponse<ContainerDeviceService.Receipt> ingest(
            @PathVariable String deviceId,
            @RequestHeader(value = "X-Device-Key", required = false) String key,
            @Valid @RequestBody ContainerDeviceService.Packet packet) {
        return ApiResponse.success(devices.receive(deviceId, key, packet));
    }
}
