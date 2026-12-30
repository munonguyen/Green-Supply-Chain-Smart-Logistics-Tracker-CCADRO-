package com.ccadro.identity.controller;

import com.ccadro.identity.service.DashboardSummaryService;
import com.ccadro.identity.util.CallerAuthUtils;
import com.ccadro.pagination.PageEnvelope;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes read-only system and operations dashboard summaries backed by
 * {@link DashboardSummaryService}.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class DashboardSummaryController {

    private final DashboardSummaryService dashboardSummaryService;

    @GetMapping("/admin/system/dashboard")
    public PageEnvelope<Map<String, Object>> summary(@RequestHeader("X-Auth-Scope") String scope) {
        CallerAuthUtils.requireAdmin(scope, "Chỉ quản trị viên được xem thống kê toàn hệ thống");
        return PageEnvelope.of(dashboardSummaryService.summary());
    }

    @GetMapping("/operations/dashboard")
    public PageEnvelope<Map<String, Object>> operations(@RequestHeader("X-Auth-Scope") String scope) {
        CallerAuthUtils.requireAnyRole(
                scope,
                "Không đủ quyền xem tổng quan điều phối",
                "ROLE_ADMIN",
                "ROLE_OPERATOR",
                "ROLE_DISPATCHER");
        return PageEnvelope.of(dashboardSummaryService.operations());
    }
}
