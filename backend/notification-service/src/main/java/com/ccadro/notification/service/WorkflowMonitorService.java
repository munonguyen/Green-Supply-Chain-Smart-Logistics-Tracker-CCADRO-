package com.ccadro.notification.service;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.notification.repository.custom.WorkflowMonitorRepositoryCustom;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

/** Read-only operational checks. Provider configuration and manual review are not certification. */
@Service
@RequiredArgsConstructor
public class WorkflowMonitorService {
    private final WorkflowMonitorRepositoryCustom queries;

    private final BusinessEmailService emails;

    @Value("${ccadro.workflow.review-alert-hours:24}")
    private int reviewHours;

    @Value("${ccadro.workflow.delivery-alert-seconds:300}")
    private int deliverySeconds;

    // Preserve counts for the whole dataset even when only the first 100 findings are displayed.

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> snapshot(String scope) {
        return snapshot(scope, true);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> snapshot(String scope, boolean includeFindings) {
        if (scope == null || Arrays.stream(scope.split("\\s+")).noneMatch("ROLE_ADMIN"::equals))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ quản trị viên được xem giám sát nghiệp vụ");
        var findings = includeFindings ? queries.findFindings(reviewHours, deliverySeconds) : List.of();
        var counts = queries.countFindings(reviewHours, deliverySeconds);
        var stages = queries.countCompanyApplications();
        return Map.of(
                "observedAt",
                Instant.now(),
                "findings",
                findings,
                "counts",
                counts,
                "stages",
                stages,
                "detailLimit",
                100,
                "reviewAlertHours",
                reviewHours,
                "deliveryAlertSeconds",
                deliverySeconds,
                "emailConfigured",
                emails.deliveryConfigured(),
                "signatureVerification",
                "MANUAL_INDEPENDENT_REVIEW");
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<Map<String, Object>> findings(String scope, PageInput input, String severity) {
        if (scope == null || Arrays.stream(scope.split("\\s+")).noneMatch("ROLE_ADMIN"::equals))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return queries.findings(input, severity, reviewHours, deliverySeconds);
    }
}
