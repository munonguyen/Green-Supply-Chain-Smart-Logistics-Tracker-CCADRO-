package com.ccadro.asset.dto.response;

import java.time.Instant;

import jakarta.validation.constraints.*;

public record DeviceConnection(
        String deviceId,
        String label,
        boolean enabled,
        String configuredBy,
        Instant configuredAt,
        Instant lastReceivedAt,
        Instant lastObservedAt) {}
