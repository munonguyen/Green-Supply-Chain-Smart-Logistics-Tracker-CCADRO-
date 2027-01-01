package com.ccadro.identity.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AdminDataService {

    private final JdbcTemplate jdbc;

    private record Dataset(String key, String countSql) {}

    private static final List<Dataset> DATASETS = List.of(
            new Dataset("users", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM users"),
            new Dataset("staff", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM staff_profiles"),
            new Dataset("branches", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM branches"),
            new Dataset("companies", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM companies"),
            new Dataset("drivers", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM driver"),
            new Dataset("vehicles", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM vehicle"),
            new Dataset("containers", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM container"),
            new Dataset("manifest", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM container_cargo_manifest_item"),
            new Dataset("shipments", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM shipment"),
            new Dataset("trips", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM trip"),
            new Dataset("incidents", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM field_incident"),
            new Dataset("contracts", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM b2b_contracts"),
            new Dataset("payments", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM payment_transactions"),
            new Dataset("notifications", "SELECT count(*) AS total, count(*) AS active FROM emergency_notification"),
            new Dataset("routes", "SELECT count(*) AS total, count(*) AS active FROM route_version"),
            new Dataset("carbon", "SELECT count(*) AS total, count(*) AS active FROM emission_calculation"),
            new Dataset("inspections", "SELECT count(*) AS total, count(*) AS active FROM pre_trip_inspection"),
            new Dataset("applications", "SELECT count(*) AS total, count(*) AS active FROM job_applications"),
            new Dataset("hubs", "SELECT count(*) AS total, count(*) AS active FROM local_distribution_hub"),
            new Dataset("outbox", "SELECT count(*) AS total, count(*) AS active FROM outbox_event"),
            new Dataset("sagas", "SELECT count(*) AS total, count(*) AS active FROM saga_state_log"),
            new Dataset("hubAccounts", "SELECT count(*) AS total, COUNT(CASE WHEN NOT is_deleted THEN 1 END) AS active FROM hub_accounts"));

    public Map<String, Object> inventory() {
        Map<String, Object> datasets = new LinkedHashMap<>();
        for (Dataset dataset : DATASETS) {
            try {
                // SQL queries come exclusively from the static allowlist above.
                Map<String, Object> row = jdbc.queryForMap(dataset.countSql());
                datasets.put(
                        dataset.key(),
                        Map.of(
                                "state", "available",
                                "count", row.get("active"),
                                "total", row.get("total"),
                                "source", "MySQL shared deployment"));
            } catch (DataAccessException ignored) {
                datasets.put(
                        dataset.key(),
                        Map.of("state", "unavailable", "error", "Không đọc được nguồn dữ liệu"));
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
        return Map.of(
                "datasets", datasets,
                "checks", checks,
                "checkedAt", Instant.now().toString(),
                "scope",
                        "Read-only counts from shared MySQL. Runtime checks are separate. MongoDB, Redis, Kafka lag, backups and object storage are not verified.");
    }

    private void metric(Map<String, Object> metrics, String name, String sql) {
        try {
            metrics.put(name, jdbc.queryForObject(sql, Long.class));
        } catch (DataAccessException ignored) {
            metrics.put(name, "Chưa xác minh");
        }
    }
}
