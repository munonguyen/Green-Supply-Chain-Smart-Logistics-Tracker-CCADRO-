package com.ccadro.asset.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface MaintenanceRepositoryCustom {
    List<String> findVehicleMaintenance(UUID maintenanceId);

    Integer countVehicleMaintenance(UUID id);

    List<Map<String, Object>> findTrip(UUID id);
}
