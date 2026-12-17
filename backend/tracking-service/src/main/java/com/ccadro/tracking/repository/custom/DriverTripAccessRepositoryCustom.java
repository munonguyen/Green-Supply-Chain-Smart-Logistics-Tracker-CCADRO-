package com.ccadro.tracking.repository.custom;

import java.util.List;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface DriverTripAccessRepositoryCustom {
    List<UUID> findDriver(String username);

    Boolean existsTrip(UUID tripId, UUID driverId);

    List<String> lockTrip(UUID tripId, UUID driverId);

    Boolean existsDispatchOrder(UUID tripId, UUID shipmentId, UUID vehicleId, UUID driverId);

    Boolean existsDriverDispatchQualification(UUID driverId);

    Boolean findPreTripInspection(UUID shipmentId, UUID vehicleId, UUID driverId);

    Boolean existsContainer(UUID shipmentId, UUID vehicleId, UUID driverId);

    List<UUID> lockContainer(UUID shipmentId);

    Boolean existsContainerForStart(UUID shipmentId);

    int updateVehicle(UUID vehicleId);

    int updateDriver(UUID driverId);

    int updateContainer(UUID shipmentId, UUID vehicleId, UUID driverId);
}
