package com.ccadro.notification.controller;

import java.util.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.notification.service.RelayRecoveryApplicationService;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

/** Publication replay only. This API never resets provider delivery/finance state. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/notifications/relay")
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RelayRecoveryController {
    RelayRecoveryApplicationService application;

    @GetMapping("/failed")
    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> failed(@AuthenticationPrincipal ServiceActor caller) {
        return application.failed(caller);
    }

    @PostMapping("/{kind}/{id}/retry")
    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> retry(
            @PathVariable String kind,
            @PathVariable UUID id,
            @Valid @RequestBody com.ccadro.notification.dto.request.RelayRetryRequest request,
            @AuthenticationPrincipal ServiceActor caller) {
        return application.retry(kind, id, request, caller);
    }
}
