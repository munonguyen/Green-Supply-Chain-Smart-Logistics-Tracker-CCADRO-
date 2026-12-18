package com.ccadro.asset.repository.custom;

import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface AssetRepositoryCustom {
    Boolean existsContainer(String containerCode, UUID driverId);

    Boolean existsDispatchOrder(UUID driverId, UUID shipmentId, UUID vehicleId);
}
