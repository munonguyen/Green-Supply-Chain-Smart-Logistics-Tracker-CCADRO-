package com.ccadro.payment.observability;

import java.util.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.ccadro.pagination.*;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequestMapping("/api/v1/payments/observability")
@RequiredArgsConstructor
@PreAuthorize(ServicePermissions.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class FinancialObservabilityController {
    FinancialObservabilityQueryService application;

    @GetMapping("/overview")
    @PreAuthorize(ServicePermissions.ADMIN)
    public PageEnvelope<Map<String, Object>> overview(
            @RequestParam(defaultValue = "24") int hours, @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.overview(hours, caller));
    }

    @GetMapping("/attempts/page")
    @PreAuthorize(ServicePermissions.ADMIN)
    public PageEnvelope<PageResult<Map<String, Object>>> attempts(
            @ModelAttribute PageInput input,
            @RequestParam(required = false) String outcome,
            @RequestParam(defaultValue = "24") int hours,
            @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.attempts(input, outcome, hours, caller));
    }

    @GetMapping("/health")
    @PreAuthorize(ServicePermissions.ADMIN)
    public PageEnvelope<Map<String, Object>> health(@AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.health(caller));
    }

    @GetMapping("/kafka")
    @PreAuthorize(ServicePermissions.ADMIN)
    public PageEnvelope<Map<String, Object>> kafka(@AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.kafka(caller));
    }

    @GetMapping("/latency")
    @PreAuthorize(ServicePermissions.ADMIN)
    public PageEnvelope<Map<String, Object>> latency(@AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.latency(caller));
    }

    @GetMapping("/traces/{traceId}")
    @PreAuthorize(ServicePermissions.ADMIN)
    public PageEnvelope<Map<String, Object>> trace(
            @PathVariable String traceId, @AuthenticationPrincipal ServiceActor caller) {
        return PageEnvelope.of(application.trace(traceId, caller));
    }
}
