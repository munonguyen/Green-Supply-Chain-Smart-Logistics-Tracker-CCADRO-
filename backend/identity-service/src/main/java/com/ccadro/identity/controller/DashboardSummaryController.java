package com.ccadro.identity.controller;

import com.ccadro.identity.util.CallerAuthUtils;
import com.ccadro.pagination.PageEnvelope;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/**
 * Shared-deployment read model: aggregate scalars only, never domain mutations or full entity
 * lists.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class DashboardSummaryController {
  private final JdbcTemplate jdbc;

  @GetMapping("/admin/system/dashboard")
  @Transactional(
      readOnly = true,
      isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
  public PageEnvelope<Map<String, Object>> summary(@RequestHeader("X-Auth-Scope") String scope) {
    CallerAuthUtils.requireAdmin(scope, "Chỉ quản trị viên được xem thống kê toàn hệ thống");
    var counts =
        jdbc.queryForMap(
            """
SELECT
 (SELECT count(*) FROM users WHERE NOT is_deleted) AS users,
 (SELECT count(*) FROM companies WHERE NOT is_deleted) AS companies,
 (SELECT count(*) FROM vehicle WHERE NOT is_deleted) AS vehicles,
 (SELECT count(*) FROM container WHERE NOT is_deleted) AS containers,
 (SELECT count(*) FROM shipment WHERE NOT is_deleted) AS shipments,
 (SELECT count(*) FROM shipment WHERE NOT is_deleted AND status='COMPLETED') AS completed_shipments,
 (SELECT count(*) FROM trip WHERE NOT is_deleted) AS trips,
 (SELECT count(*) FROM field_incident WHERE NOT is_deleted AND status<>'RESOLVED') AS open_incidents,
 (SELECT count(*) FROM emergency_notification WHERE status<>'ACKNOWLEDGED') AS unacked_notifications,
 (SELECT count(*) FROM b2b_contracts WHERE NOT is_deleted) AS contracts,
 (SELECT count(*) FROM branches WHERE NOT is_deleted) AS branches,
 (SELECT count(*) FROM staff_profiles WHERE NOT is_deleted) AS staff
""");
    var finance =
        jdbc.queryForMap(
            """
SELECT count(*) AS transactions,
 coalesce(sum(total_amount_vnd) FILTER(WHERE payment_status='PAID'),0) AS paid_vnd,
 coalesce(sum(total_amount_vnd) FILTER(WHERE payment_status='PENDING'),0) AS pending_vnd,
 coalesce(sum(total_amount_vnd) FILTER(WHERE payment_status='NET30_CREDIT'),0) AS net30_vnd,
 coalesce(sum(green_esg_discount_vnd) FILTER(WHERE payment_status<>'REFUNDED'),0) AS discount_vnd
FROM payment_transactions WHERE NOT is_deleted
""");
    var statuses =
        jdbc.queryForList(
            "SELECT status,count(*) AS count FROM vehicle WHERE NOT is_deleted GROUP BY status");
    var monthly =
        jdbc.queryForList(
            """
SELECT to_char(date_trunc('month',coalesce(paid_at,created_at) AT TIME ZONE 'Asia/Ho_Chi_Minh'),'YYYY-MM') AS month,
 sum(total_amount_vnd) AS paid_vnd
FROM payment_transactions WHERE NOT is_deleted AND payment_status='PAID'
 AND coalesce(paid_at,created_at)>now()-interval '6 months'
GROUP BY 1 ORDER BY 1
""");
    return PageEnvelope.of(
        Map.of(
            "counts",
            counts,
            "finance",
            finance,
            "vehicleStatuses",
            statuses,
            "monthlyRevenue",
            monthly,
            "checkedAt",
            Instant.now()));
  }

  @GetMapping("/operations/dashboard")
  @Transactional(
      readOnly = true,
      isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
  public PageEnvelope<Map<String, Object>> operations(@RequestHeader("X-Auth-Scope") String scope) {
    CallerAuthUtils.requireAnyRole(
        scope,
        "Không đủ quyền xem tổng quan điều phối",
        "ROLE_ADMIN",
        "ROLE_OPERATOR",
        "ROLE_DISPATCHER");
    var counts =
        jdbc.queryForMap(
            """
SELECT (SELECT count(*) FROM shipment WHERE NOT is_deleted) AS shipments,
 (SELECT count(*) FROM shipment WHERE NOT is_deleted AND status='COMPLETED') AS completed_shipments,
 (SELECT count(*) FROM vehicle WHERE NOT is_deleted) AS vehicles,
 (SELECT count(*) FROM container WHERE NOT is_deleted) AS containers,
 (SELECT count(*) FROM trip WHERE NOT is_deleted) AS trips,
 (SELECT count(*) FROM field_incident WHERE NOT is_deleted AND status<>'RESOLVED') AS open_incidents,
 (SELECT count(*) FROM emergency_notification WHERE status<>'ACKNOWLEDGED') AS unacked_notifications
""");
    return PageEnvelope.of(Map.of("counts", counts, "checkedAt", Instant.now()));
  }
}
