package com.ccadro.tracking.repository.custom;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.database.utils.SqlValues;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class DriverTripAccessRepositoryCustomImpl implements DriverTripAccessRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<UUID> findDriver(String username) {
        return jdbc.query(
                """
                SELECT id FROM driver WHERE lower(account_username) = lower(?) AND NOT is_deleted
                """,
                (row, index) -> SqlValues.uuid(row, 1),
                username);
    }

    @Override
    public Boolean existsTrip(UUID tripId, UUID driverId) {
        return jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM trip WHERE id = ? AND driver_id = ? AND NOT is_deleted)",
                Boolean.class,
                tripId,
                driverId);
    }

    @Override
    public List<String> lockTrip(UUID tripId, UUID driverId) {
        return jdbc.query(
                """
                SELECT status FROM trip WHERE id = ? AND driver_id = ? AND NOT is_deleted FOR UPDATE
                """,
                (row, index) -> row.getString(1),
                tripId,
                driverId);
    }

    @Override
    public Boolean existsDispatchOrder(UUID tripId, UUID shipmentId, UUID vehicleId, UUID driverId) {
        return jdbc.queryForObject(
                """
                    SELECT EXISTS (SELECT 1 FROM dispatch_order
                         WHERE trip_id = ? AND shipment_id = ? AND vehicle_id = ? AND driver_id = ?
                           AND status = 'ASSIGNED')
                    """,
                Boolean.class,
                tripId,
                shipmentId,
                vehicleId,
                driverId);
    }

    @Override
    public Boolean existsDriverDispatchQualification(UUID driverId) {
        return jdbc.queryForObject(
                """
                SELECT EXISTS (SELECT 1 FROM driver_dispatch_qualification
                     WHERE driver_id = ? AND driver_status = 'ASSIGNED' AND qualification_issue IS NULL)
                """,
                Boolean.class,
                driverId);
    }

    @Override
    public Boolean findPreTripInspection(UUID shipmentId, UUID vehicleId, UUID driverId) {
        return jdbc.queryForObject(
                """
            SELECT COALESCE(
                              (SELECT status = 'PASSED'
                               AND inspection_time >= CURRENT_TIMESTAMP() - INTERVAL '24' HOUR
                               FROM pre_trip_inspection
                               WHERE shipment_id = ?
                                 AND vehicle_id = ?
                                 AND driver_id = ?
                               ORDER BY CASE WHEN inspection_time IS NULL THEN 1 ELSE 0
                                        END DESC, inspection_time DESC, CASE WHEN created_at IS NULL THEN 1 ELSE 0
                                                                        END DESC, created_at DESC, CASE
                                                                                                       WHEN id IS NULL THEN 1 ELSE 0
                                                                                                   END DESC, id DESC
                               LIMIT 1), FALSE)
            """,
                Boolean.class,
                shipmentId,
                vehicleId,
                driverId);
    }

    @Override
    public Boolean existsContainer(UUID shipmentId, UUID vehicleId, UUID driverId) {
        return jdbc.queryForObject(
                """
                SELECT EXISTS (SELECT 1 FROM container c WHERE c.assigned_shipment_id = ? AND NOT c.is_deleted
                  AND (NOT (c.assigned_vehicle_id <=> ?) OR NOT (c.assigned_driver_id <=> ?)
                    OR NOT EXISTS (SELECT 1 FROM container_control_round r JOIN container_control_stage s ON s.round_id = r.id
                      WHERE r.container_code = c.container_code AND r.completed_at IS NULL AND s.stage = 'DEPARTURE')))
                """,
                Boolean.class,
                shipmentId,
                vehicleId,
                driverId);
    }

    @Override
    public List<UUID> lockContainer(UUID shipmentId) {
        return jdbc.query(
                "SELECT id FROM container WHERE assigned_shipment_id = ? AND NOT is_deleted ORDER BY id FOR UPDATE",
                (row, index) -> SqlValues.uuid(row, 1),
                shipmentId);
    }

    @Override
    public Boolean existsContainerForStart(UUID shipmentId) {
        return jdbc.queryForObject(
                """
            SELECT EXISTS
              (SELECT 1
               FROM container AS c
               WHERE c.assigned_shipment_id = ?
                 AND NOT c.is_deleted
                 AND NOT EXISTS
                   (SELECT 1
                    FROM container_control_round AS r
                    WHERE r.container_code = c.container_code
                      AND r.completed_at IS NULL
                      AND COALESCE(
                                     (SELECT i.status = 'PASSED'
                                      AND i.container_type = c.container_type
                                      AND i.template_version = '1.0'
                                      AND i.inspected_at >= CURRENT_TIMESTAMP() - INTERVAL '24' HOUR
                                      FROM container_safety_inspection AS i
                                      WHERE i.container_id = c.id
                                      ORDER BY CASE WHEN i.inspection_number IS NULL THEN 1 ELSE 0
                                               END DESC, i.inspection_number DESC
                                      LIMIT 1), FALSE)))
            """,
                Boolean.class,
                shipmentId);
    }

    @Override
    public int updateVehicle(UUID vehicleId) {
        return jdbc.update(
                "UPDATE vehicle SET status = 'IN_TRANSIT', updated_at = now() WHERE id = ? AND status = 'ASSIGNED' AND NOT is_deleted",
                vehicleId);
    }

    @Override
    public int updateDriver(UUID driverId) {
        return jdbc.update(
                """
                   UPDATE driver SET status = 'ON_TRIP', total_trips = coalesce(total_trips, 0) + 1, updated_at = now()
                    WHERE id = ? AND status = 'ASSIGNED' AND NOT is_deleted
                   """,
                driverId);
    }

    @Override
    public int updateContainer(UUID shipmentId, UUID vehicleId, UUID driverId) {
        return jdbc.update(
                """
                UPDATE container SET status = 'IN_TRANSIT', updated_at = now() WHERE assigned_shipment_id = ?
                    AND assigned_vehicle_id = ? AND assigned_driver_id = ? AND NOT is_deleted AND status = 'ASSIGNED'
                """,
                shipmentId,
                vehicleId,
                driverId);
    }
}
