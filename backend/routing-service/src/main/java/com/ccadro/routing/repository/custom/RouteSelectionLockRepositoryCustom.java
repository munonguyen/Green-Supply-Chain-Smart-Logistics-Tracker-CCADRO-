package com.ccadro.routing.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface RouteSelectionLockRepositoryCustom {
    List<Map<String, Object>> lockShipment(UUID id);

    Integer countDispatchOrder(UUID id);
}
