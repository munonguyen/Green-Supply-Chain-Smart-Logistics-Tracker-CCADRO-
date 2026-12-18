package com.ccadro.incident.service;

import java.util.Arrays;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.incident.repository.custom.IncidentActorAccessRepositoryCustom;

import lombok.RequiredArgsConstructor;

/** Actor comes from the verified principal, never from a report's driverId/reviewedBy. */
@Service
@RequiredArgsConstructor
public class IncidentActorAccess {
    private final IncidentActorAccessRepositoryCustom queries;

    public UUID driverFilter(String actor, String scope) {
        if (has(scope, "ADMIN") || has(scope, "OPERATOR") || has(scope, "SAFETY_MANAGER")) return null;
        if (actor == null || !has(scope, "DRIVER")) throw denied();
        var rows = queries.findDriver(actor);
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
        Integer count = queries.countTrip(trip, own.toString());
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
