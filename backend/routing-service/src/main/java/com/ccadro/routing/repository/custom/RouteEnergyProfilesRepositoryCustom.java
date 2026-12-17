package com.ccadro.routing.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.*;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface RouteEnergyProfilesRepositoryCustom {
    List<Map<String, Object>> findVehicleEnergyProfile(UUID vehicleId);

    List<Map<String, Object>> findTripEnergyObservation(Object profileId);
}
