package com.ccadro.carbon.repository.custom;

import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface PodRepositoryCustom {
    Integer countContainer(UUID shipmentId);

    int updateTrip(UUID tripId);

    int updateShipment(UUID shipmentId);
}
