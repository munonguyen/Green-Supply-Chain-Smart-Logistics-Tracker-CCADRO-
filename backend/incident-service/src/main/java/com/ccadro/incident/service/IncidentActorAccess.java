package com.ccadro.incident.service;

import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Actor comes from the verified principal, never from a report's driverId/reviewedBy. */
@Service
@RequiredArgsConstructor
public class IncidentActorAccess {
    private final JdbcTemplate jdbc;

    public UUID driverFilter(String actor, String scope) {
        if (has(scope, "ADMIN") || has(scope, "OPERATOR") || has(scope, "SAFETY_MANAGER")) return null;
        if (actor == null || !has(scope, "DRIVER")) throw denied();
        var rows = jdbc.queryForList(
                "SELECT id FROM driver WHERE lower(account_username)=lower(?) AND NOT is_deleted", actor);
        if (rows.size() != 1) throw denied();
        return UUID.fromString(rows.get(0).get("id").toString());
    }

    public void requireOwner(UUID driver, UUID trip, String actor, String scope) {
        UUID own = driverFilter(actor, scope);
        if (own == null) return;
        if (!own.equals(driver)) throw denied();
        requireTrip(trip, actor, scope);
    }

    public void requireTrip(UUID trip, String actor, String scope) {
        UUID own = driverFilter(actor, scope);
        if (own == null || trip == null) return;
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM trip WHERE id=? AND driver_id=? AND NOT is_deleted",
                Integer.class,
                trip,
                own.toString());
        if (count == null || count != 1) throw denied();
    }

    public void staff(String actor, String scope) {
        if (actor == null || !(has(scope, "ADMIN") || has(scope, "OPERATOR") || has(scope, "SAFETY_MANAGER")))
            throw denied();
    }

    private static boolean has(String scope, String role) {
        return scope != null && Arrays.asList(scope.split("\\s+")).contains("ROLE_" + role);
    }

    private static ResponseStatusException denied() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ thao tác báo cáo của tài xế/chuyến được giao");
    }
}
