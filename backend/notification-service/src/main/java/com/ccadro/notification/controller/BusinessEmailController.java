package com.ccadro.notification.controller;

import java.util.*;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.notification.dto.ApiResponse;
import com.ccadro.notification.service.BusinessEmailService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RequestMapping("/api/v1/notifications/email-jobs")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class BusinessEmailController {
    BusinessEmailService service;

    @GetMapping
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<Map<String, Object>> jobs(@AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.<Map<String, Object>>builder()
                .result(service.jobs(caller.scope()))
                .build();
    }

    @PostMapping("/{id}/retry")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<String> retry(
            @PathVariable UUID id,
            @Valid @RequestBody BusinessEmailService.Retry request,
            @AuthenticationPrincipal ServiceActor caller) {
        service.retry(id, caller.username(), caller.scope(), request);
        return ApiResponse.<String>builder()
                .result("Đã xếp hàng gửi lại sau đối soát")
                .build();
    }

    @GetMapping("/page")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public com.ccadro.pagination.PageEnvelope<com.ccadro.pagination.PageResult<Map<String, Object>>> page(
            @ModelAttribute com.ccadro.pagination.PageInput input,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String kind,
            @AuthenticationPrincipal ServiceActor caller) {
        return com.ccadro.pagination.PageEnvelope.of(service.page(caller.scope(), input, status, kind));
    }

    @GetMapping("/summary")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<Map<String, Object>> configuration(@AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.<Map<String, Object>>builder()
                .result(service.configuration(caller.scope()))
                .build();
    }
}
