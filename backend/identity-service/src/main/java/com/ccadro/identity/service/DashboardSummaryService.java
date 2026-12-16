package com.ccadro.identity.service;

import java.time.Instant;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import lombok.RequiredArgsConstructor;

/**
 * Shared-deployment read model: aggregate scalars only, never domain mutations or full entity
 * lists.
 */
@Service
@RequiredArgsConstructor
public class DashboardSummaryService {
    private final JdbcTemplate jdbc;

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Map<String, Object> summary() {
        var counts = jdbc.queryForMap(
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
        var finance = jdbc.queryForMap(
                """
            SELECT COUNT(*) AS transactions, COALESCE(SUM(CASE WHEN payment_status = 'PAID' THEN total_amount_vnd
                                                          END), 0) AS paid_vnd,
                   COALESCE(SUM(CASE WHEN payment_status = 'PENDING' THEN total_amount_vnd
                                END), 0) AS pending_vnd, COALESCE(SUM(CASE
                                                                          WHEN payment_status = 'NET30_CREDIT' THEN total_amount_vnd
                                                                      END), 0) AS net30_vnd,
                   COALESCE(SUM(CASE WHEN payment_status <> 'REFUNDED' THEN green_esg_discount_vnd
                                END), 0) AS discount_vnd
            FROM payment_transactions
            WHERE NOT is_deleted
            """);
        var statuses =
                jdbc.queryForList("SELECT status,count(*) AS count FROM vehicle WHERE NOT is_deleted GROUP BY status");
        var monthly = jdbc.queryForList(
                """
            SELECT DATE_FORMAT(COALESCE(paid_at, created_at)+INTERVAL 7 HOUR, '%Y-%m') AS MONTH, SUM(total_amount_vnd) AS paid_vnd
            FROM payment_transactions
            WHERE NOT is_deleted
              AND payment_status = 'PAID'
              AND COALESCE(paid_at, created_at) > CURRENT_TIMESTAMP() - INTERVAL '6' MONTH
            GROUP BY 1
            ORDER BY 1
            """);
        return (Map.of(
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

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Map<String, Object> operations() {
        var counts = jdbc.queryForMap(
                """
SELECT (SELECT count(*) FROM shipment WHERE NOT is_deleted) AS shipments,
 (SELECT count(*) FROM shipment WHERE NOT is_deleted AND status='COMPLETED') AS completed_shipments,
 (SELECT count(*) FROM vehicle WHERE NOT is_deleted) AS vehicles,
 (SELECT count(*) FROM container WHERE NOT is_deleted) AS containers,
 (SELECT count(*) FROM trip WHERE NOT is_deleted) AS trips,
 (SELECT count(*) FROM field_incident WHERE NOT is_deleted AND status<>'RESOLVED') AS open_incidents,
 (SELECT count(*) FROM emergency_notification WHERE status<>'ACKNOWLEDGED') AS unacked_notifications
""");
        return (Map.of("counts", counts, "checkedAt", Instant.now()));
    }
}
