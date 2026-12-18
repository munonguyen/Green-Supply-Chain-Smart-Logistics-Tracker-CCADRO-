package com.ccadro.carbon.repository.custom;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface TripCarbonAccessRepositoryCustom {
    List<Map<String, Object>> findTrip(UUID id);

    Integer countUsers(String actor, Object customerId);

    List<Map<String, Object>> findTripForCustomerTrips(String actor);

    List<Map<String, Object>> lockTrip(UUID id);
}
