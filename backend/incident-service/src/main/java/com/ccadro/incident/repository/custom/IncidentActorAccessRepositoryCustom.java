package com.ccadro.incident.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface IncidentActorAccessRepositoryCustom {
    List<Map<String, Object>> findDriver(String actor);

    Integer countTrip(UUID trip, String driverId);
}
