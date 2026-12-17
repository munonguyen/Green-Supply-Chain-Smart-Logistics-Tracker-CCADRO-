package com.ccadro.asset.dto.response;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.*;

public record DeviceForward(
        String status,
        Instant receivedAt,
        int attempts,
        Instant observedAt,
        Instant forwardedAt,
        UUID tripId,
        UUID routeVersionId) {}
