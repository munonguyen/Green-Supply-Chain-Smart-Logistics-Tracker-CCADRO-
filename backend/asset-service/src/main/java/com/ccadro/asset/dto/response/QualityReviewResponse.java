package com.ccadro.asset.dto.response;

import java.time.Instant;
import java.util.UUID;

public record QualityReviewResponse(
        UUID id,
        UUID driverId,
        String driverCode,
        String driverName,
        String authorName,
        String shipmentCode,
        int rating,
        String comment,
        Instant createdAt,
        String handlingStatus,
        String correctiveAction,
        String resolution,
        String handledBy,
        Instant handledAt,
        long version) {}
