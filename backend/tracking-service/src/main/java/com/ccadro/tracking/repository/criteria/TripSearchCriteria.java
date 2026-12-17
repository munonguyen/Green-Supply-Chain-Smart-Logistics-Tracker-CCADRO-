package com.ccadro.tracking.repository.criteria;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Null batch means no batch filter; an empty batch matches no trips. A single shipment takes precedence. */
public record TripSearchCriteria(UUID driverId, UUID shipmentId, List<UUID> shipmentIds, String status) {
    public TripSearchCriteria {
        shipmentIds = shipmentIds == null ? null : Collections.unmodifiableList(new ArrayList<>(shipmentIds));
    }
}
