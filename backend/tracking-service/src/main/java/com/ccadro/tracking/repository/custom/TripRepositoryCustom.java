package com.ccadro.tracking.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface TripRepositoryCustom {
    List<Map<String, Object>> lockTrip(UUID tripId);

    List<Map<String, Object>> findProofOfDelivery(UUID tripId, UUID shipmentId);

    int updateShipment(UUID shipmentId);

    int updateDispatchOrder(UUID tripId);

    int updateVehicle(UUID vehicleId, UUID vehicleId2, UUID tripId);

    int updateDriver(UUID driverId, UUID driverId2, UUID tripId);
}
