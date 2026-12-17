package com.ccadro.carbon.service;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.carbon.repository.custom.TripCarbonAccessRepositoryCustom;

import lombok.RequiredArgsConstructor;

/** Uses the existing shared MySQL schema. Actor values come from the filter-verified principal. */
@Service
@RequiredArgsConstructor
public class TripCarbonAccess {
    private final TripCarbonAccessRepositoryCustom queries;

    public Map<String, Object> context(UUID id, String actor, String scope, boolean write) {
        var rows = queries.findTrip(id);
        if (rows.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Không tìm thấy chuyến");
        var row = rows.get(0);
        if (has(scope, "ADMIN") || has(scope, "OPERATOR") || has(scope, "DISPATCHER")) return row;
        if (!write && has(scope, "ESG_AUDITOR")) return row;
        if (has(scope, "DRIVER")
                && actor != null
                && actor.equalsIgnoreCase(Objects.toString(row.get("account_username"), ""))) return row;
        if (!write && has(scope, "CUSTOMER") && actor != null) {
            Integer own = queries.countUsers(actor, row.get("customer_id"));
            if (own != null && own == 1) return row;
        }
        throw error(HttpStatus.FORBIDDEN, "Chỉ truy cập dữ liệu thuộc đơn/chuyến được giao");
    }

    public Set<UUID> customerTrips(String actor, String scope) {
        if (!has(scope, "CUSTOMER") || actor == null)
            throw error(HttpStatus.FORBIDDEN, "Chỉ khách hàng được xem báo cáo riêng");
        var ids = new HashSet<UUID>();
        for (var row : queries.findTripForCustomerTrips(actor))
            ids.add(UUID.fromString(row.get("id").toString()));
        return ids;
    }

    public void staff(String scope) {
        if (!has(scope, "ADMIN") && !has(scope, "OPERATOR") && !has(scope, "DISPATCHER") && !has(scope, "ESG_AUDITOR"))
            throw error(HttpStatus.FORBIDDEN, "Chỉ nhân viên được xem báo cáo tổng hợp");
    }

    public void lock(UUID id) {
        if (queries.lockTrip(id).isEmpty()) throw error(HttpStatus.NOT_FOUND, "Không tìm thấy chuyến");
    }

    public static boolean has(String scope, String role) {
        return scope != null && Arrays.asList(scope.split("\\s+")).contains("ROLE_" + role);
    }

    public static ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
