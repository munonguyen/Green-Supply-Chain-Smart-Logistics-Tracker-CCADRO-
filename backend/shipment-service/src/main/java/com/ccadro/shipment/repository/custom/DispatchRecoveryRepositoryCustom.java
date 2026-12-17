package com.ccadro.shipment.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface DispatchRecoveryRepositoryCustom {
    List<String> findDispatchOrder(String code);

    Integer countTrip(UUID shipmentId);

    List<Map<String, Object>> findTrip(UUID shipmentId);

    int insertDispatchRecoveryAudit(
            String id, String sagaId, String code, String actor, String reason, Object observedTripId);
}
