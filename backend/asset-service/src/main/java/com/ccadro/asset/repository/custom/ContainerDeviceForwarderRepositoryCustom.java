package com.ccadro.asset.repository.custom;

import java.util.List;
import java.util.Map;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface ContainerDeviceForwarderRepositoryCustom {
    List<Map<String, Object>> findContainerDevicePacket();

    Boolean existsTrip(
            Object id,
            Object vehicleId,
            Object id2,
            Object containerCode,
            Object deviceId,
            Object receivedAt,
            Object observedAt);

    int updateContainerDevicePacket(Object id);

    int updateContainerDevicePacketForNext(int attempts, Object id);

    int schedulePacketRetry(Object forwardStatus, int attempts, Object id);
}
