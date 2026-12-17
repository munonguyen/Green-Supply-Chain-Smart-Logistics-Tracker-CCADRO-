package com.ccadro.asset.repository.custom;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import jakarta.validation.constraints.*;

import com.ccadro.asset.dto.response.DeviceConnection;
import com.ccadro.asset.dto.response.DeviceForward;
import com.ccadro.asset.dto.response.DeviceRouteLink;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface ContainerDeviceRepositoryCustom {
    List<DeviceConnection> findContainerDeviceConnection(String code);

    List<DeviceForward> findContainerDevicePacket(String code);

    Boolean existsContainerDeviceConnection(String deviceId, String code);

    int insertContainerDeviceConnection(String code, String deviceId, String label, String keyHash, String actor);

    int insertContainerDispatchNote(String code, String content, String actor);

    List<Map<String, Object>> lockTrip(UUID tripId);

    Boolean existsContainer(String code, Object assignedShipmentId, Object assignedVehicleId, Object assignedDriverId);

    int insertContainerDispatchNoteForLinkTrip(String code, String content, String actor);

    int updateContainerDeviceConnection(String code);

    int insertContainerDispatchNoteForDisable(String code, String actor);

    List<String> findContainerDeviceConnectionForReceive(String deviceId);

    List<String> lockContainerDeviceConnection(String deviceId, String containerCode);

    List<Map<String, String>> findContainerDevicePacketForReceive(UUID eventId);

    List<Optional<Instant>> findLatestRecordedTimestamp(String code);

    int insertContainerDevicePacket(
            UUID eventId,
            String code,
            String deviceId,
            Timestamp observedAt,
            Object tripId,
            Object assignedVehicleId,
            Object routeVersionId,
            String payload,
            String status);

    int updateContainerDeviceConnectionForReceive(Timestamp lastObservedAt, String code);

    List<DeviceRouteLink> findTrip(String code);
}
