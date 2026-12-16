package com.ccadro.carbon.service;

import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Uses the existing shared MySQL schema. Actor values come from the filter-verified principal. */
@Service
@RequiredArgsConstructor
public class TripCarbonAccess {
    private final JdbcTemplate jdbc;

    public Map<String, Object> context(UUID id, String actor, String scope, boolean write) {
        var rows = jdbc.queryForList(
                """
SELECT t.*,s.customer_id,s.cargo_weight_tons,v.fuel_type,v.euro_standard,d.account_username
FROM trip t JOIN shipment s ON s.id=t.shipment_id
JOIN vehicle v ON v.id=t.vehicle_id JOIN driver d ON d.id=t.driver_id
WHERE t.id=? AND NOT t.is_deleted AND NOT s.is_deleted
""",
                id);
        if (rows.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Không tìm thấy chuyến");
        var row = rows.get(0);
        if (has(scope, "ADMIN") || has(scope, "OPERATOR") || has(scope, "DISPATCHER")) return row;
        if (!write && has(scope, "ESG_AUDITOR")) return row;
        if (has(scope, "DRIVER")
                && actor != null
                && actor.equalsIgnoreCase(Objects.toString(row.get("account_username"), ""))) return row;
        if (!write && has(scope, "CUSTOMER") && actor != null) {
            Integer own = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM users WHERE username=? AND customer_id=? AND NOT is_deleted",
                    Integer.class,
                    actor,
                    row.get("customer_id"));
            if (own != null && own == 1) return row;
        }
        throw error(HttpStatus.FORBIDDEN, "Chỉ truy cập dữ liệu thuộc đơn/chuyến được giao");
    }

    public Set<UUID> customerTrips(String actor, String scope) {
        if (!has(scope, "CUSTOMER") || actor == null)
            throw error(HttpStatus.FORBIDDEN, "Chỉ khách hàng được xem báo cáo riêng");
        var ids = new HashSet<UUID>();
        for (var row : jdbc.queryForList(
                "SELECT t.id FROM trip t JOIN shipment s ON s.id=t.shipment_id JOIN users u ON"
                        + " u.customer_id=s.customer_id WHERE u.username=? AND NOT u.is_deleted AND NOT"
                        + " t.is_deleted AND NOT s.is_deleted",
                actor)) ids.add(UUID.fromString(row.get("id").toString()));
        return ids;
    }

    public void staff(String scope) {
        if (!has(scope, "ADMIN") && !has(scope, "OPERATOR") && !has(scope, "DISPATCHER") && !has(scope, "ESG_AUDITOR"))
            throw error(HttpStatus.FORBIDDEN, "Chỉ nhân viên được xem báo cáo tổng hợp");
    }

    public void lock(UUID id) {
        if (jdbc.queryForList("SELECT id FROM trip WHERE id=? AND NOT is_deleted FOR UPDATE", id)
                .isEmpty()) throw error(HttpStatus.NOT_FOUND, "Không tìm thấy chuyến");
    }

    public static boolean has(String scope, String role) {
        return scope != null && Arrays.asList(scope.split("\\s+")).contains("ROLE_" + role);
    }

    public static ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
