package com.ccadro.identity.repository.custom;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.web.bind.annotation.*;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class SystemDataInventoryRepositoryCustomImpl implements SystemDataInventoryRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public Map<String, Object> inventory() {
        Map<String, Object> datasets = new LinkedHashMap<>();
        for (Dataset dataset : DATASETS) {
            try {
                // Table identifiers come only from the static allowlist above.
                String sql = "SELECT count(*) AS total, "
                        + (dataset.softDelete() ? "COUNT(CASE WHEN NOT is_deleted THEN 1 END)" : "count(*)")
                        + " AS active FROM " + dataset.table();
                Map<String, Object> row = jdbc.queryForMap(sql);
                datasets.put(
                        dataset.key(),
                        Map.of(
                                "state",
                                "available",
                                "count",
                                row.get("active"),
                                "total",
                                row.get("total"),
                                "source",
                                "MySQL shared deployment"));
            } catch (DataAccessException ignored) {
                datasets.put(dataset.key(), Map.of("state", "unavailable", "error", "Không đọc được nguồn dữ liệu"));
            }
        }
        Map<String, Object> checks = new LinkedHashMap<>();
        metric(
                checks,
                "pendingDrivers",
                "SELECT count(*) FROM staff_profiles WHERE NOT is_deleted AND role_code = 'DRIVER' AND verification_status <> 'APPROVED'");
        metric(
                checks,
                "expiredLicenses",
                "SELECT COUNT(*) FROM staff_profiles WHERE NOT is_deleted AND role_code = 'DRIVER' AND license_expiry_date < DATE(UTC_TIMESTAMP()+INTERVAL 7 HOUR)");
        metric(
                checks,
                "unlinkedDrivers",
                "SELECT count(*) FROM driver_dispatch_qualification WHERE qualification_issue IS NOT NULL");
        metric(checks, "deletedUsers", "SELECT count(*) FROM users WHERE is_deleted");
        metric(checks, "pendingEvents", "SELECT count(*) FROM outbox_event WHERE status = 'PENDING'");
        metric(
                checks,
                "failedDispatch",
                "SELECT count(*) FROM saga_state_log WHERE saga_status NOT IN ('SUCCEEDED','ROLLED_BACK')");
        return (Map.of(
                "datasets",
                datasets,
                "checks",
                checks,
                "checkedAt",
                Instant.now().toString(),
                "scope",
                "Read-only counts from shared MySQL. Runtime checks are separate. MongoDB, Redis, Kafka lag, backups and object storage are not verified."));
    }

    private void metric(Map<String, Object> metrics, String name, String sql) {
        try {
            metrics.put(name, jdbc.queryForObject(sql, Long.class));
        } catch (DataAccessException ignored) {
            metrics.put(name, "Chưa xác minh");
        }
    }

    private record Dataset(String key, String table, boolean softDelete) {}

    private static final List<Dataset> DATASETS = List.of(
            new Dataset("users", "users", true), new Dataset("staff", "staff_profiles", true),
            new Dataset("branches", "branches", true), new Dataset("companies", "companies", true),
            new Dataset("drivers", "driver", true), new Dataset("vehicles", "vehicle", true),
            new Dataset("containers", "container", true),
                    new Dataset("manifest", "container_cargo_manifest_item", true),
            new Dataset("shipments", "shipment", true), new Dataset("trips", "trip", true),
            new Dataset("incidents", "field_incident", true), new Dataset("contracts", "b2b_contracts", true),
            new Dataset("payments", "payment_transactions", true),
                    new Dataset("notifications", "emergency_notification", false),
            new Dataset("routes", "route_version", false), new Dataset("carbon", "emission_calculation", false),
            new Dataset("inspections", "pre_trip_inspection", false),
                    new Dataset("applications", "job_applications", false),
            new Dataset("hubs", "local_distribution_hub", false), new Dataset("outbox", "outbox_event", false),
            new Dataset("sagas", "saga_state_log", false), new Dataset("hubAccounts", "hub_accounts", true));
}
