package com.ccadro.identity.controller;

import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.service.DashboardSummaryService;
import com.ccadro.pagination.PageEnvelope;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
@PreAuthorize(IdentityAccess.ADMIN)
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DashboardSummaryController {
    DashboardSummaryService service;

    @GetMapping("/admin/system/dashboard")
    public PageEnvelope<Map<String, Object>> summary() {
        return PageEnvelope.of(service.summary());
    }

    @GetMapping("/operations/dashboard")
    @PreAuthorize(IdentityAccess.OPERATIONS)
    public PageEnvelope<Map<String, Object>> operations() {
        return PageEnvelope.of(service.operations());
    }
}
