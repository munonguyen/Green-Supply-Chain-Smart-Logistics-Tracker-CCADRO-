package com.ccadro.shipment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface TripDispatchSagaOrchestratorRepositoryCustom {
    List<Map<String, Object>> findTrip(UUID trip);
}
