package com.ccadro.asset.repository.custom;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ContainerDeviceForwarderRepositoryCustomImpl implements ContainerDeviceForwarderRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<Map<String, Object>> findContainerDevicePacket() {
        return jdbc.queryForList(
                """
            SELECT p.*
            FROM container_device_packet AS p
            WHERE p.forward_status IN ('PENDING', 'RETRYING')
              AND (p.last_attempt_at IS NULL
                   OR p.last_attempt_at < CURRENT_TIMESTAMP() - INTERVAL '10' SECOND)
              AND NOT EXISTS
                (SELECT 1
                 FROM container_device_packet AS previous
                 WHERE previous.container_code = p.container_code
                   AND previous.trip_id = p.trip_id
                   AND previous.forward_status IN ('PENDING', 'RETRYING')
                   AND (previous.received_at, previous.event_id) < (p.received_at,
                                                               p.event_id))
            ORDER BY CASE WHEN p.received_at IS NULL THEN 1 ELSE 0
                     END, p.received_at, CASE WHEN p.event_id IS NULL THEN 1 ELSE 0
                                         END, p.event_id
            LIMIT 1
            FOR
            UPDATE OF p SKIP LOCKED
            """);
    }

    @Override
    public Boolean existsTrip(
            Object id,
            Object vehicleId,
            Object id2,
            Object containerCode,
            Object deviceId,
            Object receivedAt,
            Object observedAt) {
        return jdbc.queryForObject(
                """
            SELECT EXISTS
              (SELECT 1
               FROM trip AS t
               JOIN container AS c ON c.assigned_shipment_id = t.shipment_id
               AND c.assigned_vehicle_id = t.vehicle_id
               AND c.assigned_driver_id = t.driver_id
               JOIN route_version AS r ON r.id = t.active_route_version_id
               AND r.shipment_id = t.shipment_id
               AND r.is_active
               AND r.route_geometry IS NOT NULL
               JOIN container_device_connection AS d ON d.container_code = c.container_code
               WHERE t.id = ?
                 AND t.vehicle_id = ?
                 AND NOT t.is_deleted
                 AND t.status IN ('EN_ROUTE', 'DELAYED')
                 AND r.id = ?
                 AND c.container_code = ?
                 AND NOT c.is_deleted
                 AND d.device_id = ?
                 AND d.enabled
                 AND d.configured_at <= TIMESTAMP(?)
                 AND TIMESTAMP(?) >= CURRENT_TIMESTAMP() - INTERVAL '10' MINUTE)
            """,
                Boolean.class,
                id,
                vehicleId,
                id2,
                containerCode,
                deviceId,
                receivedAt,
                observedAt);
    }

    @Override
    public int updateContainerDevicePacket(Object id) {
        return jdbc.update(
                "UPDATE container_device_packet SET forward_status='OUTDATED',last_attempt_at=now() WHERE event_id=?",
                id);
    }

    @Override
    public int updateContainerDevicePacketForNext(int attempts, Object id) {
        return jdbc.update(
                """
                UPDATE container_device_packet SET forward_status='SENT',attempts=?,last_attempt_at=CURRENT_TIMESTAMP(6) WHERE event_id=?
                """,
                attempts,
                id);
    }

    @Override
    public int schedulePacketRetry(Object forwardStatus, int attempts, Object id) {
        return jdbc.update(
                """
                UPDATE container_device_packet SET forward_status=?,attempts=?,last_attempt_at=now() WHERE event_id=?
                """,
                forwardStatus,
                attempts,
                id);
    }
}
