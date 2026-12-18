package com.ccadro.asset.repository.custom;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.ccadro.asset.dto.response.ReviewableTripResponse;

public interface DriverFeedbackRepositoryCustom {
    Optional<ReviewableTripResponse> eligibleTrip(UUID driverId, UUID tripId, String username);

    List<ReviewableTripResponse> reviewableTrips(UUID driverId, String username);
}
