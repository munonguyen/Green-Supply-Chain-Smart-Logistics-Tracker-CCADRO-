package com.ccadro.shipment.repository.custom;

import java.util.List;
import java.util.UUID;

import com.ccadro.shipment.repository.projection.PinnedContainer;
import com.ccadro.shipment.repository.projection.VehicleCapacity;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface DispatchReservationRepositoryCustom {
    UUID findShipment(UUID shipmentId);

    List<PinnedContainer> lockContainer(UUID shipmentId, UUID containerId, UUID vehicleId, UUID driverId);

    List<VehicleCapacity> lockVehicle(UUID vehicleId);

    List<String> lockDriver(UUID driverId);

    List<String> findDriverDispatchQualification(UUID driverId);

    int updateVehicle(UUID vehicleId);

    int updateDriver(UUID driverId);
}
