package com.ccadro.notification.controller;

import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.notification.dto.ApiResponse;
import com.ccadro.notification.service.WorkflowMonitorService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RestController
@RequestMapping("/api/v1/notifications/workflow-monitor")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class WorkflowMonitorController {
    WorkflowMonitorService service;

    @GetMapping
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public ApiResponse<Map<String, Object>> snapshot(
            @RequestParam(defaultValue = "false") boolean summaryOnly, @AuthenticationPrincipal ServiceActor caller) {
        return ApiResponse.<Map<String, Object>>builder()
                .result(service.snapshot(caller.scope(), !summaryOnly))
                .build();
    }

    @GetMapping("/findings/page")
    @PreAuthorize(ServicePermissions.FLEET_READ)
    public com.ccadro.pagination.PageEnvelope<com.ccadro.pagination.PageResult<Map<String, Object>>> findings(
            @ModelAttribute com.ccadro.pagination.PageInput input,
            @RequestParam(required = false) String severity,
            @AuthenticationPrincipal ServiceActor caller) {
        return com.ccadro.pagination.PageEnvelope.of(service.findings(caller.scope(), input, severity));
    }
}
