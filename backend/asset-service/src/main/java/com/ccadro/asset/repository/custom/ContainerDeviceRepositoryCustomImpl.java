package com.ccadro.asset.repository.custom;

import static com.ccadro.database.utils.SqlValues.instant;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import jakarta.validation.constraints.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.dto.response.DeviceConnection;
import com.ccadro.asset.dto.response.DeviceForward;
import com.ccadro.asset.dto.response.DeviceRouteLink;
import com.ccadro.database.utils.SqlValues;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ContainerDeviceRepositoryCustomImpl implements ContainerDeviceRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<DeviceConnection> findContainerDeviceConnection(String code) {
        return jdbc.query(
                """
            SELECT * FROM container_device_connection WHERE container_code = ?
            """,
                (row, index) -> new DeviceConnection(
                        row.getString("device_id"),
                        row.getString("label"),
                        row.getBoolean("enabled"),
                        row.getString("configured_by"),
                        instant(row.getTimestamp("configured_at")),
                        instant(row.getTimestamp("last_received_at")),
                        instant(row.getTimestamp("last_observed_at"))),
                code);
    }

    @Override
    public List<DeviceForward> findContainerDevicePacket(String code) {
        return jdbc.query(
                """
            SELECT forward_status, received_at, attempts, observed_at,
                   CASE WHEN forward_status = 'SENT' THEN last_attempt_at END, trip_id, route_version_id
            FROM container_device_packet
            WHERE container_code = ? AND received_at >=
                (SELECT configured_at FROM container_device_connection WHERE container_code = ?)
                ORDER BY received_at DESC, event_id DESC LIMIT 1
            """,
                (row, index) -> new DeviceForward(
                        row.getString(1),
                        instant(row.getTimestamp(2)),
                        row.getInt(3),
                        instant(row.getTimestamp(4)),
                        instant(row.getTimestamp(5)),
                        SqlValues.uuid(row, 6),
                        SqlValues.uuid(row, 7)),
                code,
                code);
    }

    @Override
    public Boolean existsContainerDeviceConnection(String deviceId, String code) {
        return jdbc.queryForObject(
                """
            SELECT EXISTS(SELECT 1 FROM container_device_connection WHERE device_id = ? AND container_code <> ?)
            """,
                Boolean.class,
                deviceId,
                code);
    }

    @Override
    public int insertContainerDeviceConnection(
            String code, String deviceId, String label, String keyHash, String actor) {
        return jdbc.update(
                "INSERT INTO container_device_connection (container_code, device_id, label, key_hash, configured_by) VALUES (?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE  device_id=VALUES(device_id),label=VALUES(label),\n  key_hash=VALUES(key_hash),enabled=true,configured_by=VALUES(configured_by),\n  configured_at=now(),last_received_at=null,last_observed_at=null\n",
                code,
                deviceId,
                label,
                keyHash,
                actor);
    }

    @Override
    public int insertContainerDispatchNote(String code, String content, String actor) {
        return jdbc.update(
                """
            INSERT INTO container_dispatch_note(container_code,category,content,created_by)
            VALUES (?,'DEVICE',?,?)
            """,
                code,
                content,
                actor);
    }

    @Override
    public List<Map<String, Object>> lockTrip(UUID tripId) {
        return jdbc.queryForList(
                """
            SELECT t.shipment_id,t.vehicle_id,t.driver_id,s.container_id,s.shipment_code,s.origin_name,s.destination_name,
                   v.plate_number,d.full_name,d.phone
            FROM trip t JOIN shipment s ON s.id=t.shipment_id JOIN vehicle v ON v.id=t.vehicle_id
              JOIN driver d ON d.id=t.driver_id
              JOIN route_version r ON r.id=t.active_route_version_id AND r.shipment_id=t.shipment_id AND r.is_active
            WHERE t.id=? AND NOT t.is_deleted AND NOT s.is_deleted AND NOT v.is_deleted AND NOT d.is_deleted
              AND t.status IN ('EN_ROUTE','DELAYED') AND v.status='IN_TRANSIT' AND d.status='ON_TRIP'
              AND r.route_geometry IS NOT NULL
            FOR UPDATE OF t
            """,
                tripId);
    }

    @Override
    public Boolean existsContainer(
            String code, Object assignedShipmentId, Object assignedVehicleId, Object assignedDriverId) {
        return jdbc.queryForObject(
                """
            SELECT EXISTS(SELECT 1 FROM container WHERE container_code<>? AND NOT is_deleted
                AND status IN ('ASSIGNED','IN_TRANSIT') AND assigned_shipment_id=?
                AND assigned_vehicle_id=? AND assigned_driver_id=?)
            """,
                Boolean.class,
                code,
                assignedShipmentId,
                assignedVehicleId,
                assignedDriverId);
    }

    @Override
    public int insertContainerDispatchNoteForLinkTrip(String code, String content, String actor) {
        return jdbc.update(
                """
            INSERT INTO container_dispatch_note(container_code,category,content,created_by)
            VALUES (?,'OPERATIONS',?,?)
            """,
                code,
                content,
                actor);
    }

    @Override
    public int updateContainerDeviceConnection(String code) {
        return jdbc.update("UPDATE container_device_connection SET enabled=false WHERE container_code=?", code);
    }

    @Override
    public int insertContainerDispatchNoteForDisable(String code, String actor) {
        return jdbc.update(
                """
            INSERT INTO container_dispatch_note(container_code,category,content,created_by)
            VALUES (?,'DEVICE','Đã thu hồi khóa nhận dữ liệu thiết bị',?)
            """,
                code,
                actor);
    }

    @Override
    public List<String> findContainerDeviceConnectionForReceive(String deviceId) {
        return jdbc.query(
                "SELECT container_code FROM container_device_connection WHERE device_id=?",
                (row, index) -> row.getString(1),
                deviceId);
    }

    @Override
    public List<String> lockContainerDeviceConnection(String deviceId, String containerCode) {
        return jdbc.query(
                """
            SELECT key_hash FROM container_device_connection WHERE device_id=? AND container_code=? AND enabled FOR UPDATE
            """,
                (row, index) -> row.getString(1),
                deviceId,
                containerCode);
    }

    @Override
    public List<Map<String, String>> findContainerDevicePacketForReceive(UUID eventId) {
        return jdbc.query(
                "SELECT container_code, device_id, CAST(payload AS CHAR), forward_status FROM container_device_packet WHERE event_id = ?",
                (row, index) -> Map.of(
                        "code",
                        row.getString(1),
                        "device",
                        row.getString(2),
                        "payload",
                        row.getString(3),
                        "status",
                        row.getString(4)),
                eventId);
    }

    @Override
    public List<Optional<Instant>> findLatestRecordedTimestamp(String code) {
        return jdbc.query(
                "SELECT last_observed_at FROM container_device_connection WHERE container_code=?",
                (row, index) -> Optional.ofNullable(instant(row.getTimestamp(1))),
                code);
    }

    @Override
    public int insertContainerDevicePacket(
            UUID eventId,
            String code,
            String deviceId,
            Timestamp observedAt,
            Object tripId,
            Object assignedVehicleId,
            Object routeVersionId,
            String payload,
            String status) {
        return jdbc.update(
                """
            INSERT INTO container_device_packet (event_id,
                           container_code, device_id, observed_at, trip_id, vehicle_id, route_version_id, payload, forward_status)
            VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS JSON), ?)
            """,
                eventId,
                code,
                deviceId,
                observedAt,
                tripId,
                assignedVehicleId,
                routeVersionId,
                payload,
                status);
    }

    @Override
    public int updateContainerDeviceConnectionForReceive(Timestamp lastObservedAt, String code) {
        return jdbc.update(
                """
            UPDATE container_device_connection SET last_received_at=now(),last_observed_at=? WHERE container_code=?
            """,
                lastObservedAt,
                code);
    }

    @Override
    public List<DeviceRouteLink> findTrip(String code) {
        return jdbc.query(
                """
            SELECT t.id,t.active_route_version_id,t.status,t.trip_code,r.version_number FROM trip t
            JOIN container c ON c.assigned_shipment_id=t.shipment_id AND c.assigned_vehicle_id=t.vehicle_id
                AND c.assigned_driver_id=t.driver_id
            JOIN route_version r ON r.id=t.active_route_version_id AND r.shipment_id=t.shipment_id AND r.is_active
            WHERE c.container_code=? AND NOT t.is_deleted AND t.status IN ('EN_ROUTE','DELAYED')
                AND r.route_geometry IS NOT NULL
            ORDER BY t.created_at DESC LIMIT 2
            """,
                (row, index) -> new DeviceRouteLink(
                        SqlValues.uuid(row, 1),
                        SqlValues.uuid(row, 2),
                        row.getString(3),
                        row.getString(4),
                        row.getObject(5, Integer.class)),
                code);
    }
}
